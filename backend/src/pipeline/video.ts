import { ApiError } from "../http.ts";
import { QUOTAS } from "../entitlements.ts";
import type { Ctx } from "./context.ts";

/** Minutes reserved per session; Simli's maxSessionLength is set to match. */
export const VIDEO_SESSION_MINUTES = 10;

/**
 * Mints a short-lived Simli session token so the app never holds the Simli API key.
 * Endpoints match the official simli-client SDK (v3): POST /compose/token, GET /compose/ice.
 * UNVERIFIED against a live account — test with real credentials before release.
 */
export async function createVideoSession(ctx: Ctx, req: { subject: string; quality: "high" | "low" }) {
  if (!QUOTAS[ctx.plan].video) throw new ApiError(403, "plan_required", "Video tutoring is part of Recall Ultra.");
  if (!ctx.cfg.simliKey) throw new ApiError(503, "not_configured", "Video tutoring is not configured on this server yet.");
  const faceId = ctx.cfg.simliFaces[req.subject.toLowerCase()] ?? ctx.cfg.simliFaces["default"];
  if (!faceId) throw new ApiError(503, "not_configured", "No video teacher is configured on this server yet.");

  await ctx.quotas.consume(ctx.caller, "video_minutes", QUOTAS[ctx.plan].videoMinutesPerMonth, VIDEO_SESSION_MINUTES, "month");
  try {
    const size = req.quality === "low" ? 512 : 768; // lower resolution instead of dropping to audio-only
    const tokenRes = await ctx.fetchImpl(`${ctx.cfg.simliBaseUrl}/compose/token`, {
      method: "POST",
      headers: { "content-type": "application/json", "x-simli-api-key": ctx.cfg.simliKey },
      body: JSON.stringify({
        faceId,
        handleSilence: true,
        maxSessionLength: VIDEO_SESSION_MINUTES * 60,
        maxIdleTime: 120,
        audioInputFormat: "pcm16",
        streaming_width: size,
        streaming_height: size,
      }),
    });
    if (!tokenRes.ok) throw new ApiError(502, "ai_unavailable", "The video teacher couldn't start. Please try again.");
    const token = (await tokenRes.json()) as { session_token?: string };
    if (!token.session_token) throw new ApiError(502, "ai_unavailable", "The video teacher couldn't start. Please try again.");

    let iceServers: unknown = [{ urls: ["stun:stun.l.google.com:19302"] }];
    try {
      const ice = await ctx.fetchImpl(`${ctx.cfg.simliBaseUrl}/compose/ice`, { headers: { "x-simli-api-key": ctx.cfg.simliKey } });
      if (ice.ok) iceServers = await ice.json();
    } catch {
      /* fall back to public STUN like the SDK does */
    }
    return { sessionToken: token.session_token, iceServers, maxMinutes: VIDEO_SESSION_MINUTES, resolution: size };
  } catch (e) {
    await ctx.quotas.refund(ctx.caller, "video_minutes", VIDEO_SESSION_MINUTES, "month");
    throw e;
  }
}
