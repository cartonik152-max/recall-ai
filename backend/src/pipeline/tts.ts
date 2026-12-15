import { ApiError } from "../http.ts";
import { QUOTAS } from "../entitlements.ts";
import type { TtsRequest } from "../schemas.ts";
import type { Ctx } from "./context.ts";
import { videoTrialActive } from "./video.ts";

/** Natural, warm female voices for the two teachers (Gemini prebuilt voices). */
const VOICES: Record<string, string> = { anna: "Sulafat", sarah: "Aoede" };

/**
 * Turns a teacher reply into natural speech with Gemini TTS. Returns 16-bit little-endian mono PCM
 * (base64) and its sample rate; the app resamples it for the video avatar or plays it in voice mode.
 * Only the teacher's own reply text is sent, never the student's words.
 */
export async function synthesize(ctx: Ctx, req: TtsRequest) {
  const q = QUOTAS[ctx.plan];
  if (!q.voice && !q.video && !(await videoTrialActive(ctx))) throw new ApiError(403, "plan_required", "Spoken lessons are part of Recall Pro.");
  if (!ctx.cfg.geminiKey) throw new ApiError(503, "not_configured", "Natural voices are not configured on this server.");
  await ctx.quotas.consume(ctx.caller, "tts", q.teacher * 2);

  const style = req.lang === "pl"
    ? "Przeczytaj to naturalnie, ciepło i wyraźnie, jak życzliwa nauczycielka, w spokojnym tempie:"
    : "Read this naturally, warmly and clearly, like a kind teacher, at a calm pace:";
  let res: Response;
  try {
    res = await ctx.fetchImpl(`${ctx.cfg.geminiBaseUrl}/models/${ctx.cfg.ttsModel}:generateContent`, {
      method: "POST",
      headers: { "content-type": "application/json", "x-goog-api-key": ctx.cfg.geminiKey },
      body: JSON.stringify({
        contents: [{ parts: [{ text: `${style}\n\n${req.text}` }] }],
        generationConfig: {
          responseModalities: ["AUDIO"],
          speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: VOICES[req.persona] ?? "Sulafat" } } },
        },
      }),
      signal: AbortSignal.timeout(25_000),
    });
  } catch {
    await ctx.quotas.refund(ctx.caller, "tts");
    throw new ApiError(504, "ai_timeout", "The voice took too long. Please try again.");
  }
  if (!res.ok) {
    console.warn(`gemini tts failed: HTTP ${res.status} ${(await res.text().catch(() => "")).slice(0, 300)}`);
    await ctx.quotas.refund(ctx.caller, "tts");
    throw new ApiError(502, "ai_unavailable", `The voice service is unavailable (${res.status}).`);
  }
  const out = (await res.json()) as { candidates?: { content?: { parts?: { inlineData?: { mimeType?: string; data?: string } }[] } }[] };
  const part = out.candidates?.[0]?.content?.parts?.find((p) => p.inlineData?.data)?.inlineData;
  if (!part?.data) {
    await ctx.quotas.refund(ctx.caller, "tts");
    throw new ApiError(502, "ai_unavailable", "The voice service returned no audio.");
  }
  const rate = Number(/rate=(\d+)/.exec(part.mimeType ?? "")?.[1] ?? "24000") || 24000;
  return { audio: part.data, sampleRate: rate, encoding: "pcm16le" };
}
