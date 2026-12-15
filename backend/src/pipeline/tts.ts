import { ApiError } from "../http.ts";
import { QUOTAS, type Plan } from "../entitlements.ts";
import { dayKey } from "../limits.ts";
import type { TtsRequest } from "../schemas.ts";
import type { Ctx } from "./context.ts";
import { videoTrialActive } from "./video.ts";

/** Natural Azure neural voices for the two teachers. */
const VOICES: Record<string, Record<string, string>> = {
  pl: { anna: "pl-PL-ZofiaNeural", sarah: "pl-PL-AgnieszkaNeural" },
  en: { anna: "en-US-AvaNeural", sarah: "en-US-JennyNeural" },
};

/** Characters of natural voice per user per month; past this the app uses the phone's voice. */
export const TTS_MONTHLY_CHARS: Record<Plan, number> = { FREE: 0, PRO: 60_000, ULTRA: 150_000 };
/** Allowance during the one free video lesson (plans without their own allowance). */
const TRIAL_CHARS = 5_000;

const escapeXml = (s: string) =>
  s.replace(/[<>&'"]/g, (c) => ({ "<": "&lt;", ">": "&gt;", "&": "&amp;", "'": "&apos;", '"': "&quot;" })[c]!);

/**
 * Turns a teacher reply into natural speech with Azure Speech (prebuilt neural voices).
 * Returns 24 kHz 16-bit mono PCM (base64). Only the teacher's own reply text is sent.
 * Costs are capped per user per month and across all users per day; when a cap is reached
 * the app quietly falls back to the phone's own voice.
 */
export async function synthesize(ctx: Ctx, req: TtsRequest) {
  const q = QUOTAS[ctx.plan];
  const trial = !q.voice && !q.video && (await videoTrialActive(ctx));
  if (!q.voice && !q.video && !trial) throw new ApiError(403, "plan_required", "Natural voices are part of Recall Pro.");
  if (!ctx.cfg.azureSpeechKey) throw new ApiError(503, "not_configured", "Natural voices are not configured on this server.");

  const text = req.text.trim();
  const chars = text.length;
  const monthly = trial ? TRIAL_CHARS : TTS_MONTHLY_CHARS[ctx.plan];
  await ctx.quotas.consume(ctx.caller, "tts_chars", monthly, chars, "month");

  const globalKey = `tts:chars:${dayKey(ctx.now())}`;
  const usedToday = Number((await ctx.store.get(globalKey)) ?? "0") || 0;
  if (usedToday + chars > ctx.cfg.ttsDailyCharBudget) {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(503, "budget_exhausted", "Natural voices are paused for today.", 3600);
  }

  const voice = (VOICES[req.lang] ?? VOICES.pl!)[req.persona] ?? "pl-PL-ZofiaNeural";
  const locale = voice.slice(0, 5);
  const ssml = `<speak version="1.0" xml:lang="${locale}"><voice name="${voice}">${escapeXml(text)}</voice></speak>`;
  let res: Response;
  try {
    res = await ctx.fetchImpl(`https://${ctx.cfg.azureSpeechRegion}.tts.speech.microsoft.com/cognitiveservices/v1`, {
      method: "POST",
      headers: {
        "Ocp-Apim-Subscription-Key": ctx.cfg.azureSpeechKey,
        "Content-Type": "application/ssml+xml",
        "X-Microsoft-OutputFormat": "raw-24khz-16bit-mono-pcm",
        "User-Agent": "recall-ai-backend",
      },
      body: ssml,
      signal: AbortSignal.timeout(20_000),
    });
  } catch {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(504, "ai_timeout", "The voice took too long. Please try again.");
  }
  if (!res.ok) {
    console.warn(`azure tts failed: HTTP ${res.status} ${(await res.text().catch(() => "")).slice(0, 300)}`);
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(502, "ai_unavailable", `The voice service is unavailable (${res.status}).`);
  }
  const bytes = new Uint8Array(await res.arrayBuffer());
  if (bytes.length === 0) {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(502, "ai_unavailable", "The voice service returned no audio.");
  }
  await ctx.store.put(globalKey, String(usedToday + chars), 2 * 86400);
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return { audio: btoa(bin), sampleRate: 24000, encoding: "pcm16le" };
}
