import { z } from "zod";
import { type Env, loadConfig } from "./env.ts";
import { ApiError, errorResponse, json, readJson } from "./http.ts";
import { Budget, KvStore, MemoryStore, Quotas, RateLimiter, type Store } from "./limits.ts";
import { Llm, type FetchLike } from "./llm.ts";
import { GenericCache } from "./cache.ts";
import { EntitlementService, QUOTAS } from "./entitlements.ts";
import { TtsRequest, FlashcardRequest, GradeRequest, PanicRequest, QuizRequest, ReportRequest, TeacherRequest, VideoSessionRequest } from "./schemas.ts";
import type { Ctx } from "./pipeline/context.ts";
import { generateQuiz } from "./pipeline/quiz.ts";
import { generateFlashcards } from "./pipeline/flashcards.ts";
import { generatePanic } from "./pipeline/panic.ts";
import { gradeAnswer, reportItem, teacherChat } from "./pipeline/tutor.ts";
import { createVideoSession, videoTrialSecondsLeft } from "./pipeline/video.ts";
import { synthesize } from "./pipeline/tts.ts";

export const API_VERSION = "1";
const INSTALL_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export interface Deps {
  store?: Store;
  fetchImpl?: FetchLike;
  now?: () => number;
}

// One in-memory store per isolate when no KV binding exists (dev / single-instance hosting).
const fallbackStore = new MemoryStore();

function parse<T>(schema: z.ZodType<T>, body: unknown): T {
  const r = schema.safeParse(body);
  if (!r.success) {
    const msg = r.error.issues.slice(0, 3).map((i) => `${i.path.join(".") || "body"}: ${i.message}`).join("; ");
    throw new ApiError(400, "bad_request", `Invalid request (${msg}).`);
  }
  return r.data;
}

export async function handle(req: Request, env: Env, deps: Deps = {}): Promise<Response> {
  try {
    const cfg = loadConfig(env);
    const now = deps.now ?? Date.now;
    const store: Store = deps.store ?? (env.RECALL_KV ? new KvStore(env.RECALL_KV) : fallbackStore);
    const fetchImpl: FetchLike = deps.fetchImpl ?? ((i, init) => fetch(i, init));
    const url = new URL(req.url);

    if (req.method === "GET" && url.pathname === "/v1/health") {
      return json({ ok: true, version: API_VERSION, ai: cfg.groqKey !== null, video: cfg.simliKey !== null });
    }

    const installId = req.headers.get("x-install-id") ?? "";
    if (!INSTALL_ID.test(installId)) throw new ApiError(400, "bad_request", "Missing app identifier.");
    const ip = req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ?? "unknown";

    // Burst limits stay in memory: they would use most of KV's free daily writes and need no durability.
    const limiter = new RateLimiter(deps.store ?? fallbackStore, now);
    await limiter.hit(`ip:${ip}`, 120, 60);
    await limiter.hit(`id:${installId}`, 30, 60);

    const entitlements = new EntitlementService(cfg, store, fetchImpl, now);
    // Testers listed in the TESTER_IDS secret get Ultra without paying; the daily AI budget still applies.
    const plan = cfg.testerIds.has(installId.toLowerCase()) ? "ULTRA" : await entitlements.planFor(req.headers.get("x-purchase-token"));
    const budget = new Budget(cfg, store, now);
    const ctx: Ctx = {
      cfg, store, fetchImpl, plan,
      llm: new Llm(cfg, budget, fetchImpl),
      quotas: new Quotas(store, now),
      cache: new GenericCache(store),
      caller: installId,
      ip,
      now,
      durableStore: Boolean(deps.store || env.RECALL_KV),
    };

    if (req.method === "GET" && url.pathname === "/v1/account") {
      const q = QUOTAS[plan];
      const used = async (f: string, p: "day" | "month" = "day") => ctx.quotas.used(installId, f, p);
      return json({
        plan,
        services: { ai: cfg.groqKey !== null, video: cfg.simliKey !== null && Object.keys(cfg.simliFaces).length > 0 },
        limits: { quiz: q.quiz, flashcards: q.flashcards, teacher: q.teacher, panic: q.panic, videoMinutesPerMonth: q.videoMinutesPerMonth },
        videoTrialSecondsLeft: q.video ? 0 : await videoTrialSecondsLeft(ctx),
        used: { quiz: await used("quiz"), flashcards: await used("flashcards"), teacher: await used("teacher"), panic: await used("panic"), videoMinutes: await used("video_minutes", "month") },
      });
    }

    if (req.method !== "POST") throw new ApiError(404, "not_found", "Not found.");
    const body = await readJson(req);
    switch (url.pathname) {
      case "/v1/quiz": return json(await generateQuiz(ctx, parse(QuizRequest, body)));
      case "/v1/flashcards": return json(await generateFlashcards(ctx, parse(FlashcardRequest, body)));
      case "/v1/panic": return json(await generatePanic(ctx, parse(PanicRequest, body)));
      case "/v1/grade": return json(await gradeAnswer(ctx, parse(GradeRequest, body)));
      case "/v1/teacher": return json(await teacherChat(ctx, parse(TeacherRequest, body)));
      case "/v1/report": return json(await reportItem(ctx, parse(ReportRequest, body)));
      case "/v1/tts": return json(await synthesize(ctx, parse(TtsRequest, body)));
      case "/v1/video/session": return json(await createVideoSession(ctx, parse(VideoSessionRequest, body)));
      default: throw new ApiError(404, "not_found", "Not found.");
    }
  } catch (e) {
    return errorResponse(e);
  }
}

/** Cloudflare Workers entry point. */
export default {
  fetch(req: Request, env: Env): Promise<Response> {
    return handle(req, env);
  },
};
