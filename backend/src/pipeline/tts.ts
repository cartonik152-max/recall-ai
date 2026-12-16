import { ApiError } from "../http.ts";
import { QUOTAS, type Plan } from "../entitlements.ts";
import { dayKey } from "../limits.ts";
import type { TtsRequest } from "../schemas.ts";
import type { Ctx } from "./context.ts";
import { videoTrialActive } from "./video.ts";
import { googleAccessToken } from "../google.ts";

/** Natural Azure neural voices for the two teachers (used when no Google key is set). */
const VOICES: Record<string, Record<string, string>> = {
  pl: { anna: "pl-PL-ZofiaNeural", sarah: "pl-PL-AgnieszkaNeural" },
  en: { anna: "en-US-AvaNeural", sarah: "en-US-JennyNeural" },
};

/** Google Chirp 3: HD voices (same persona mapping). */
const GOOGLE_VOICES: Record<string, Record<string, string>> = {
  pl: { anna: "pl-PL-Chirp3-HD-Kore", sarah: "pl-PL-Chirp3-HD-Leda" },
  en: { anna: "en-US-Chirp3-HD-Kore", sarah: "en-US-Chirp3-HD-Leda" },
};

/** Characters of natural voice per user per month; past this the app uses the phone's voice. */
export const TTS_MONTHLY_CHARS: Record<Plan, number> = { FREE: 0, PRO: 60_000, ULTRA: 150_000 };
/** Allowance during the one free video lesson (plans without their own allowance). */
const TRIAL_CHARS = 5_000;

const escapeXml = (s: string) =>
  s.replace(/[<>&'"]/g, (c) => ({ "<": "&lt;", ">": "&gt;", "&": "&amp;", "'": "&apos;", '"': "&quot;" })[c]!);

/**
 * Turns a teacher reply into natural speech: Google Chirp 3: HD when GOOGLE_API_KEY is set, else Azure Speech.
 * Returns 24 kHz 16-bit mono PCM (base64). Only the teacher's own reply text is sent.
 * Costs are capped per user per month and across all users per day; when a cap is reached
 * the app quietly falls back to the phone's own voice.
 */
export async function synthesize(ctx: Ctx, req: TtsRequest) {
  const q = QUOTAS[ctx.plan];
  const trial = !q.voice && !q.video && (await videoTrialActive(ctx));
  if (!q.voice && !q.video && !trial) throw new ApiError(403, "plan_required", "Natural voices are part of Recall Pro.");
  const google = !!(ctx.cfg.googleTtsServiceAccount || ctx.cfg.googleTtsKey);
  if (!google && !ctx.cfg.azureSpeechKey) throw new ApiError(503, "not_configured", "Natural voices are not configured on this server.");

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
  // Monthly ceiling across everyone: by default it keeps Google's voices inside the free allowance.
  const monthKey = `tts:chars:m:${dayKey(ctx.now()).slice(0, 7)}`;
  const usedMonth = Number((await ctx.store.get(monthKey)) ?? "0") || 0;
  if (usedMonth + chars > ctx.cfg.ttsMonthlyCharBudget) {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(503, "budget_exhausted", "Natural voices are paused until next month.", 6 * 3600);
  }
  const account = async () => {
    await ctx.store.put(globalKey, String(usedToday + chars), 2 * 86400);
    await ctx.store.put(monthKey, String(usedMonth + chars), 40 * 86400);
  };

  if (google) {
    const pcm = await googleSpeech(ctx, text, req.lang, req.persona, chars);
    await account();
    return { audio: toBase64(pcm), sampleRate: 24000, encoding: "pcm16le" };
  }

  const voice = (VOICES[req.lang] ?? VOICES.pl!)[req.persona] ?? "pl-PL-ZofiaNeural";
  const locale = voice.slice(0, 5);
  const ssml = `<speak version="1.0" xml:lang="${locale}"><voice name="${voice}">${escapeXml(text)}</voice></speak>`;
  let res: Response;
  try {
    res = await ctx.fetchImpl(`https://${ctx.cfg.azureSpeechRegion}.tts.speech.microsoft.com/cognitiveservices/v1`, {
      method: "POST",
      headers: {
        "Ocp-Apim-Subscription-Key": ctx.cfg.azureSpeechKey ?? "",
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
  await account();
  return { audio: toBase64(bytes), sampleRate: 24000, encoding: "pcm16le" };
}

function toBase64(bytes: Uint8Array): string {
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(bin);
}

/** LINEAR16 from Google comes wrapped in a WAV header; the app plays raw PCM, so take the "data" chunk. */
export function pcmFromWav(b: Uint8Array): Uint8Array {
  const tag = (o: number) => String.fromCharCode(b[o]!, b[o + 1]!, b[o + 2]!, b[o + 3]!);
  if (b.length < 12 || tag(0) !== "RIFF" || tag(8) !== "WAVE") return b;
  let o = 12;
  while (o + 8 <= b.length) {
    const size = b[o + 4]! | (b[o + 5]! << 8) | (b[o + 6]! << 16) | (b[o + 7]! << 24);
    if (tag(o) === "data") return b.subarray(o + 8, Math.min(b.length, o + 8 + (size >>> 0)));
    o += 8 + size + (size & 1);
  }
  return b.subarray(44);
}

/** Google Cloud Text-to-Speech, Chirp 3: HD voices. Only the teacher's reply text is sent; the key stays here. */
async function googleSpeech(ctx: Ctx, text: string, lang: string, persona: string, chars: number): Promise<Uint8Array> {
  const voices = GOOGLE_VOICES[lang] ?? GOOGLE_VOICES.pl!;
  const name = voices[persona] ?? Object.values(voices)[0]!;
  const languageCode = name.slice(0, 5);
  let auth: Record<string, string>;
  try {
    auth = ctx.cfg.googleTtsServiceAccount
      ? { authorization: `Bearer ${await googleAccessToken(ctx.cfg.googleTtsServiceAccount, "https://www.googleapis.com/auth/cloud-platform", ctx.fetchImpl, ctx.now())}` }
      : { "X-Goog-Api-Key": ctx.cfg.googleTtsKey! };
  } catch (e) {
    console.warn(`google tts sign-in failed: ${(e as Error).message}`);
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(502, "ai_unavailable", "The voice service is unavailable.");
  }
  const call = (voice: Record<string, string>) =>
    ctx.fetchImpl("https://texttospeech.googleapis.com/v1/text:synthesize", {
      method: "POST",
      headers: { "Content-Type": "application/json", ...auth },
      body: JSON.stringify({ input: { text }, voice, audioConfig: { audioEncoding: "LINEAR16", sampleRateHertz: 24000 } }),
      signal: AbortSignal.timeout(20_000),
    });
  let res: Response;
  try {
    res = await call({ languageCode, name });
    // If Google ever renames a voice, fall back to its default voice for the language rather than going silent.
    if (res.status === 400) {
      const detail = await res.clone().text().catch(() => "");
      if (!/API_KEY|api key/i.test(detail)) res = await call({ languageCode });
    }
  } catch {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(504, "ai_timeout", "The voice took too long. Please try again.");
  }
  if (!res.ok) {
    const detail = (await res.text().catch(() => "")).slice(0, 300);
    const hint = res.status === 401 && !ctx.cfg.googleTtsServiceAccount ? " (this project refuses API keys for Text-to-Speech: set GOOGLE_TTS_SERVICE_ACCOUNT_JSON)" : "";
    console.warn(`google tts failed: HTTP ${res.status}${hint} ${detail}`);
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(502, "ai_unavailable", `The voice service is unavailable (${res.status}).`);
  }
  const body = (await res.json().catch(() => null)) as { audioContent?: string } | null;
  const b64 = body?.audioContent ?? "";
  const raw = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
  const pcm = pcmFromWav(raw);
  if (pcm.length === 0) {
    await ctx.quotas.refund(ctx.caller, "tts_chars", chars, "month");
    throw new ApiError(502, "ai_unavailable", "The voice service returned no audio.");
  }
  return pcm;
}
