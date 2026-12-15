import { ApiError } from "../http.ts";
import { QUOTAS } from "../entitlements.ts";
import type { Ctx } from "./context.ts";

/** Minutes reserved per session; Simli's maxSessionLength is set to match. */
export const VIDEO_SESSION_MINUTES = 10;

/** One free video lesson per install for plans without video: a 5-minute window from the first connection. */
export const VIDEO_TRIAL_SECONDS = 5 * 60;
/** New trials allowed per IP address per 30 days (stops farming trials by reinstalling). */
export const VIDEO_TRIALS_PER_IP = 3;
const TRIAL_GRACE_SECONDS = 90; // tutor replies may finish shortly after the call ends
const MIN_TRIAL_SECONDS = 20; // not worth starting a call for less

const trialKey = (caller: string) => `trial:video:${caller}`;

/** The IP is only kept as a salted hash inside a counter that expires after 30 days. */
async function ipTag(ip: string): Promise<string> {
  const data = new TextEncoder().encode(`recall-video-trial:${ip}`);
  const hash = new Uint8Array(await crypto.subtle.digest("SHA-256", data));
  return Array.from(hash.slice(0, 12), (b) => b.toString(16).padStart(2, "0")).join("");
}

async function trialStartedAt(ctx: Ctx): Promise<number | null> {
  const v = await ctx.store.get(trialKey(ctx.caller));
  const n = v ? Number(v) : NaN;
  return Number.isFinite(n) && n > 0 ? n : null;
}

/** Seconds left in this install's free lesson (0 when used up, VIDEO_TRIAL_SECONDS when never started). */
export async function videoTrialSecondsLeft(ctx: Ctx): Promise<number> {
  if (!ctx.durableStore || ctx.cfg.videoTrialDailyCap === 0) return 0;
  const started = await trialStartedAt(ctx);
  if (started === null) return VIDEO_TRIAL_SECONDS;
  return Math.max(0, VIDEO_TRIAL_SECONDS - Math.floor((ctx.now() - started) / 1000));
}

/** True while a started free lesson is running (plus a short grace period for the last reply). */
export async function videoTrialActive(ctx: Ctx): Promise<boolean> {
  const started = await trialStartedAt(ctx);
  return started !== null && ctx.now() - started < (VIDEO_TRIAL_SECONDS + TRIAL_GRACE_SECONDS) * 1000;
}

/** Starts the free lesson (with abuse and cost guards) or continues it; returns the seconds left. */
async function startOrContinueTrial(ctx: Ctx): Promise<{ seconds: number; isNew: boolean }> {
  const started = await trialStartedAt(ctx);
  if (started !== null) {
    const left = await videoTrialSecondsLeft(ctx);
    if (left < MIN_TRIAL_SECONDS) throw new ApiError(403, "plan_required", "Your free video lesson is used up. Video tutoring is part of Recall Ultra.");
    return { seconds: left, isNew: false };
  }
  if (ctx.cfg.videoTrialDailyCap === 0) {
    throw new ApiError(403, "plan_required", "Video tutoring is part of Recall Ultra.");
  }
  if (!ctx.durableStore) {
    throw new ApiError(403, "plan_required", "Free video lessons are not available on this server yet. Video tutoring is part of Recall Ultra.");
  }
  const ipKey = `trial:video:ip:${await ipTag(ctx.ip)}`;
  const ipCount = Number((await ctx.store.get(ipKey)) ?? "0") || 0;
  if (ctx.ip !== "unknown" && ipCount >= VIDEO_TRIALS_PER_IP) {
    throw new ApiError(403, "plan_required", "The free video lesson was already used on this network. Video tutoring is part of Recall Ultra.");
  }
  const dayKey = `trial:video:day:${new Date(ctx.now()).toISOString().slice(0, 10)}`;
  const dayCount = Number((await ctx.store.get(dayKey)) ?? "0") || 0;
  if (dayCount >= ctx.cfg.videoTrialDailyCap) {
    throw new ApiError(429, "quota_exceeded", "Today's free video lessons are all taken. Please try again tomorrow.");
  }
  await ctx.store.put(trialKey(ctx.caller), String(ctx.now()), 400 * 86400);
  await ctx.store.put(ipKey, String(ipCount + 1), 30 * 86400);
  await ctx.store.put(dayKey, String(dayCount + 1), 2 * 86400);
  return { seconds: VIDEO_TRIAL_SECONDS, isNew: true };
}

/**
 * Mints a short-lived Simli session token so the app never holds the Simli API key.
 * Endpoints match the official simli-client SDK (v3): POST /compose/token, GET /compose/ice.
 * UNVERIFIED against a live account — test with real credentials before release.
 */
export async function createVideoSession(ctx: Ctx, req: { subject: string; quality: "high" | "low" }) {
  if (!ctx.cfg.simliKey) throw new ApiError(503, "not_configured", "Video tutoring is not configured on this server yet.");
  const faceId = ctx.cfg.simliFaces[req.subject.toLowerCase()] ?? ctx.cfg.simliFaces["default"];
  if (!faceId) throw new ApiError(503, "not_configured", "No video teacher is configured on this server yet.");

  // Ultra uses its monthly minutes; everyone else gets one free 5-minute lesson.
  const paid = QUOTAS[ctx.plan].video;
  let maxSeconds = VIDEO_SESSION_MINUTES * 60;
  let newTrial = false;
  if (paid) {
    await ctx.quotas.consume(ctx.caller, "video_minutes", QUOTAS[ctx.plan].videoMinutesPerMonth, VIDEO_SESSION_MINUTES, "month");
  } else {
    const t = await startOrContinueTrial(ctx);
    maxSeconds = t.seconds;
    newTrial = t.isNew;
  }
  try {
    const size = req.quality === "low" ? 512 : 768; // lower resolution instead of dropping to audio-only
    const tokenRes = await ctx.fetchImpl(`${ctx.cfg.simliBaseUrl}/compose/token`, {
      method: "POST",
      headers: { "content-type": "application/json", "x-simli-api-key": ctx.cfg.simliKey },
      body: JSON.stringify({
        faceId,
        handleSilence: true,
        maxSessionLength: maxSeconds,
        maxIdleTime: 120,
        audioInputFormat: "pcm16",
        streaming_width: size,
        streaming_height: size,
      }),
    });
    if (!tokenRes.ok) {
      const detail = (await tokenRes.text().catch(() => "")).slice(0, 300);
      console.warn(`simli /compose/token failed: HTTP ${tokenRes.status} ${detail}`);
      throw new ApiError(502, "ai_unavailable", `The video teacher couldn't start (Simli ${tokenRes.status}). Please try again.`);
    }
    const token = (await tokenRes.json()) as { session_token?: string };
    if (!token.session_token) {
      console.warn(`simli /compose/token: no session_token in ${JSON.stringify(token).slice(0, 200)}`);
      throw new ApiError(502, "ai_unavailable", "The video teacher couldn't start (no Simli session). Please try again.");
    }

    let iceServers: unknown = [{ urls: ["stun:stun.l.google.com:19302"] }];
    try {
      const ice = await ctx.fetchImpl(`${ctx.cfg.simliBaseUrl}/compose/ice`, { headers: { "x-simli-api-key": ctx.cfg.simliKey } });
      if (ice.ok) iceServers = await ice.json();
    } catch {
      /* fall back to public STUN like the SDK does */
    }
    return {
      sessionToken: token.session_token, iceServers, resolution: size,
      maxMinutes: Math.ceil(maxSeconds / 60), maxSeconds, trial: !paid,
    };
  } catch (e) {
    if (paid) await ctx.quotas.refund(ctx.caller, "video_minutes", VIDEO_SESSION_MINUTES, "month");
    else if (newTrial) await ctx.store.put(trialKey(ctx.caller), "", 60); // the lesson never started: give it back (60 s is the KV minimum TTL)
    throw e;
  }
}
