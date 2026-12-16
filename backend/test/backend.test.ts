import { test } from "node:test";
import assert from "node:assert/strict";
import { handle } from "../src/index.ts";
import { KvStore, MemoryStore } from "../src/limits.ts";
import { evaluate, evaluateOrNull } from "../src/math.ts";
import { groundingCheck, mathCheck, quoteInMaterial, structuralCheck } from "../src/verify.ts";
import { crisisScreen } from "../src/safety.ts";
import { loadConfig } from "../src/env.ts";
import { INSTALL, baseEnv, fakeUpstream, mcq, numeric, okStatements, req, verifierMarking } from "./helpers.ts";
import type { GeneratedQuestion } from "../src/schemas.ts";

const asQ = (x: unknown) => x as GeneratedQuestion;

test("math evaluator is safe and correct", () => {
  assert.equal(evaluate("2 + 3 * 4"), 14);
  assert.equal(evaluate("-2^2"), -4);
  assert.ok(Math.abs(evaluate("6.674e-11 * 5.972e24 / (6.371e6)^2") - 9.82) < 0.01);
  assert.equal(evaluateOrNull("process.exit(1)"), null);
  assert.equal(evaluateOrNull("1/0"), null);
});

test("structural, math and grounding checks reject bad questions", () => {
  const good = asQ(mcq("Which force keeps the Moon in orbit?", ["Gravity", "Friction", "Magnetism", "Tension"], 0));
  const dupOpts = asQ(mcq("Which gas do plants absorb from air?", ["CO2", "co2", "O2"], 0));
  const contradictory = asQ({ ...mcq("Which force keeps the Moon in orbit", ["Gravity", "Friction", "Magnetism", "Tension"], 1) });
  const rej = structuralCheck([good, dupOpts, contradictory]);
  assert.deepEqual(rej.map((r) => [r.index, r.reason]), [[1, "duplicate_options"], [2, "contradictory_duplicate"]]);

  const calcOk = asQ(numeric("Weight of a 10 kg mass on Earth (g = 9.81)?", 98.1, "10 * 9.81"));
  const calcBad = asQ(numeric("Weight of a 5 kg mass on Earth (g = 9.81)?", 50, "5 * 9.81"));
  assert.deepEqual(mathCheck([calcOk, calcBad]).map((r) => r.index), [1]);

  const material = "Photosynthesis takes place in the chloroplasts of plant cells. It uses light energy.";
  assert.ok(quoteInMaterial("photosynthesis takes place in the chloroplasts", material));
  assert.ok(!quoteInMaterial("Photosynthesis happens in mitochondria", material));
  assert.deepEqual(groundingCheck([{ sourceQuote: null }], material).length, 1);
  assert.deepEqual(groundingCheck([{ sourceQuote: null }], undefined).length, 0);
});

test("health works without an install id; other routes require one", async () => {
  const h = await handle(new Request("https://api.test/v1/health"), baseEnv);
  assert.equal(h.status, 200);
  const r = await handle(new Request("https://api.test/v1/quiz", { method: "POST", body: "{}" }), baseEnv);
  assert.equal(r.status, 400);
});

test("quiz: only verified questions are returned, with honest notes", async () => {
  const up = fakeUpstream({
    quiz: [
      { title: "Forces", questions: [
        mcq("Which force keeps the Moon in orbit?", ["Gravity", "Friction", "Magnetism", "Tension"], 0),
        mcq("WRONG Which planet is largest?", ["Earth", "Jupiter", "Mars", "Venus"], 0, "planets"),
        numeric("Weight of a 5 kg mass on Earth (g = 9.81)?", 50, "5 * 9.81"),
        mcq("What is the SI unit of force?", ["Newton", "Joule", "Watt", "Pascal"], 0, "units"),
      ] },
      { title: "Forces", questions: [mcq("What does a newton measure?", ["Force", "Energy", "Power", "Mass"], 0, "units")] },
    ],
    verification: verifierMarking(),
  });
  const store = new MemoryStore();
  const res = await handle(req("/v1/quiz", { topic: "forces", count: 3, lang: "en" }), baseEnv, { store, fetchImpl: up.fetchImpl });
  assert.equal(res.status, 200);
  const body = (await res.json()) as { questions: { prompt: string; type: string; id: string }[]; notes: string[] };
  assert.equal(body.questions.length, 3);
  assert.ok(body.questions.every((q) => !q.prompt.includes("WRONG")));
  assert.ok(!body.questions.some((q) => q.prompt.includes("5 kg")), "wrong calculation must be dropped");
  assert.equal(body.questions[0]!.type, "MULTIPLE_CHOICE");
  assert.equal(up.calls.filter((c) => c.schema === "quiz").length, 2, "second round tops up missing questions");
  // the top-up round is told to avoid already-kept prompts
  const second = up.calls.filter((c) => c.schema === "quiz")[1]!;
  const user = JSON.parse((second.body!.messages as { content: string }[])[1]!.content);
  assert.ok(user.avoidPrompts.includes("Which force keeps the Moon in orbit?"));
});

test("quiz: generic requests are cached; private material never is", async () => {
  const quiz = { title: "Cells", questions: [mcq("What organelle performs photosynthesis?", ["Chloroplast", "Nucleus", "Ribosome", "Vacuole"], 0, "organelles")] };
  const up = fakeUpstream({ quiz: () => quiz, verification: verifierMarking() });
  const store = new MemoryStore();
  const deps = { store, fetchImpl: up.fetchImpl };
  await handle(req("/v1/quiz", { topic: "cells", count: 1 }), baseEnv, deps);
  await handle(req("/v1/quiz", { topic: "Cells ", count: 1 }), baseEnv, deps);
  assert.equal(up.calls.filter((c) => c.schema === "quiz").length, 1, "second identical generic request served from cache");

  const material = "What organelle performs photosynthesis? The chloroplast is where photosynthesis takes place in plants.";
  const groundedQuiz = { title: "Cells", questions: [{ ...quiz.questions[0], sourceQuote: "The chloroplast is where photosynthesis takes place in plants." }] };
  const up2 = fakeUpstream({ quiz: () => groundedQuiz, verification: verifierMarking() });
  const deps2 = { store, fetchImpl: up2.fetchImpl };
  await handle(req("/v1/quiz", { topic: "cells", count: 1, material }), baseEnv, deps2);
  const r = await handle(req("/v1/quiz", { topic: "cells", count: 1, material }), baseEnv, deps2);
  assert.equal(r.status, 200);
  assert.equal(up2.calls.filter((c) => c.schema === "quiz").length, 2, "material requests always regenerate");
  assert.equal(((await r.json()) as { groundedInMaterial: boolean }).groundedInMaterial, true);
});

test("quiz: material null is treated as no material (older app versions send it)", async () => {
  const quiz = { title: "Cells", questions: [mcq("What organelle performs photosynthesis?", ["Chloroplast", "Nucleus", "Ribosome", "Vacuole"], 0, "organelles")] };
  const up = fakeUpstream({ quiz: () => quiz, verification: verifierMarking() });
  const r = await handle(req("/v1/quiz", { topic: "cells", count: 1, material: null }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(r.status, 200);
});

test("quotas: free plan limit enforced; failures are refunded", async () => {
  const up = fakeUpstream({ quiz: () => ({ title: "x", questions: [mcq("WRONG Only bad question here?", ["a", "b", "c"], 0)] }), verification: verifierMarking() });
  const store = new MemoryStore();
  const deps = { store, fetchImpl: up.fetchImpl };
  const fail = await handle(req("/v1/quiz", { topic: "t1", count: 1 }), baseEnv, deps);
  assert.equal(fail.status, 502);
  assert.equal(((await fail.json()) as { error: { code: string } }).error.code, "generation_failed");

  const good = fakeUpstream({ quiz: (u) => ({ title: "x", questions: [mcq(`Question about ${(u as { topic: string }).topic} number one?`, ["a", "b", "c"], 0)] }), verification: verifierMarking() });
  const deps2 = { store, fetchImpl: good.fetchImpl };
  for (let i = 0; i < 5; i++) assert.equal((await handle(req("/v1/quiz", { topic: `topic ${i}`, count: 1 }), baseEnv, deps2)).status, 200, `request ${i}`);
  const sixth = await handle(req("/v1/quiz", { topic: "topic 6", count: 1 }), baseEnv, deps2);
  assert.equal(sixth.status, 429);
  assert.equal(((await sixth.json()) as { error: { code: string } }).error.code, "quota_exceeded");
});

test("budget guard stops AI calls once the daily budget is spent", async () => {
  const up = fakeUpstream({ grade: () => ({ verdict: "correct", feedback: "ok" }) });
  const store = new MemoryStore();
  const env = { ...baseEnv, DAILY_BUDGET_USD: "0.0001", PRICE_FAST: "1,1" };
  const body = { question: "Capital of Poland?", expectedAnswer: "Warsaw", studentAnswer: "Warszawa" };
  assert.equal((await handle(req("/v1/grade", body), env, { store, fetchImpl: up.fetchImpl })).status, 200);
  const r = await handle(req("/v1/grade", body), env, { store, fetchImpl: up.fetchImpl });
  assert.equal(r.status, 503);
  assert.equal(((await r.json()) as { error: { code: string } }).error.code, "budget_exhausted");
});

test("not configured: clear error instead of fake content", async () => {
  const r = await handle(req("/v1/quiz", { topic: "x" }), { ENVIRONMENT: "development" }, { store: new MemoryStore() });
  assert.equal(r.status, 503);
  assert.equal(((await r.json()) as { error: { code: string } }).error.code, "not_configured");
});

test("invalid model JSON is repaired once, then fails cleanly", async () => {
  const up = fakeUpstream({ grade: ["not json at all", { verdict: "correct", feedback: "Same meaning." }] });
  const r = await handle(req("/v1/grade", { question: "Capital of Poland?", expectedAnswer: "Warsaw", studentAnswer: "Warszawa" }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(r.status, 200);
  assert.equal(((await r.json()) as { verdict: string }).verdict, "correct");
  const bad = fakeUpstream({ grade: ["{}", "{}"] });
  const r2 = await handle(req("/v1/grade", { question: "Capital?", expectedAnswer: "Warsaw", studentAnswer: "x" }), baseEnv, { store: new MemoryStore(), fetchImpl: bad.fetchImpl });
  assert.equal(r2.status, 502);
});

test("invalid inputs are rejected with 400", async () => {
  const store = new MemoryStore();
  assert.equal((await handle(req("/v1/quiz", { topic: "" }), baseEnv, { store })).status, 400);
  assert.equal((await handle(req("/v1/panic", { topic: "x", minutes: 7 }), baseEnv, { store })).status, 400);
  assert.equal((await handle(req("/v1/quiz", { topic: "x", count: 500 }), baseEnv, { store })).status, 400);
  const raw = new Request("https://api.test/v1/quiz", { method: "POST", headers: { "x-install-id": "123e4567-e89b-42d3-a456-426614174000" }, body: "{oops" });
  assert.equal((await handle(raw, baseEnv, { store })).status, 400);
});

test("teacher: crisis language gets a safe reply without calling the model", async () => {
  assert.ok(crisisScreen("I want to kill myself"));
  assert.ok(crisisScreen("chcę umrzeć"));
  assert.ok(!crisisScreen("How did the soldiers kill time in the trenches?"));
  const up = fakeUpstream({});
  const r = await handle(req("/v1/teacher", { messages: [{ role: "user", text: "I want to end my life" }], lang: "pl" }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  const body = (await r.json()) as { reply: string; safety: string };
  assert.equal(body.safety, "crisis");
  assert.ok(body.reply.includes("116 111"));
  assert.equal(up.calls.length, 0);
});

test("teacher: plan gates and learner profile is passed to the model", async () => {
  const store = new MemoryStore();
  const up = fakeUpstream({ teacher_reply: (_u, body) => ({ reply: JSON.stringify((body.messages as { content: string }[])[0]!.content.includes("gravitational force")) }) });
  const voice = await handle(req("/v1/teacher", { messages: [{ role: "user", text: "hi" }], mode: "voice" }), baseEnv, { store, fetchImpl: up.fetchImpl });
  assert.equal(voice.status, 403);
  const r = await handle(req("/v1/teacher", {
    messages: [{ role: "user", text: "Can you help me with the thing I got wrong?" }],
    learnerProfile: { weakConcepts: [{ concept: "gravitational force", subject: "Physics", attempts: 3, correct: 0 }] },
  }), baseEnv, { store, fetchImpl: up.fetchImpl });
  assert.equal(((await r.json()) as { reply: string }).reply, "true");
  const pro = await handle(req("/v1/teacher", { messages: [{ role: "user", text: "hi" }], mode: "voice" }), { ...baseEnv, DEV_PLAN_OVERRIDE: "PRO" }, { store, fetchImpl: up.fetchImpl });
  assert.equal(pro.status, 200);
});

test("panic: one verified final question, unverified notes removed", async () => {
  const out = {
    title: "Gravity",
    theory: [{ title: "Newton", body: "Every mass attracts every other mass." }],
    definitions: [{ title: "Weight", body: "FALSE weight is the same as mass." }],
    formulas: [{ title: "Gravitation", body: "F = G·m1·m2 / r^2" }],
    commonMistakes: [], keyFacts: [{ title: "g", body: "g ≈ 9.81 m/s² near Earth's surface." }],
    finalQuestion: numeric("What is the weight of a 2 kg mass (g = 9.81)?", 19.62, "2 * 9.81"),
  };
  const up = fakeUpstream({ panic: () => out, verification: verifierMarking(), statement_verification: okStatements });
  const r = await handle(req("/v1/panic", { topic: "gravity", minutes: 5, focusConcepts: ["gravitational force"] }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(r.status, 200);
  const body = (await r.json()) as { sections: { kind: string }[]; finalQuestion: { answer: string }; notes: string[]; prioritizedConcepts: string[] };
  assert.deepEqual(body.sections.map((s) => s.kind), ["THEORY", "FORMULAS", "KEY_FACTS"]);
  assert.equal(body.finalQuestion.answer, "19.62");
  assert.deepEqual(body.notes, ["removed_unverified:1"]);
  assert.deepEqual(body.prioritizedConcepts, ["gravitational force"]);
  const sys = (up.calls.find((c) => c.schema === "panic")!.body!.messages as { content: string }[])[0]!.content;
  assert.ok(sys.includes("Never suggest that this revision guarantees passing"));
});

test("flashcards: duplicates and incorrect cards dropped", async () => {
  const up = fakeUpstream({
    flashcards: () => ({ title: "Cells", cards: [
      { front: "Mitochondria", back: "Produce ATP through respiration.", concept: "organelles", sourceQuote: null },
      { front: "mitochondria!", back: "dup", concept: "organelles", sourceQuote: null },
      { front: "Nucleus", back: "FALSE makes proteins.", concept: "organelles", sourceQuote: null },
    ] }),
    statement_verification: okStatements,
  });
  const r = await handle(req("/v1/flashcards", { topic: "cells", count: 3 }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  const body = (await r.json()) as { cards: { front: string }[]; notes: string[] };
  assert.deepEqual(body.cards.map((c) => c.front), ["Mitochondria"]);
  assert.deepEqual(body.notes, ["fewer_verified:1"]);
});

test("report: re-check result is returned for confirmed mistakes", async () => {
  const up = fakeUpstream({ report: () => ({ confirmedError: true, explanation: "Jupiter is largest.", corrected: { answer: "Jupiter", correctIndex: 1, explanation: "Jupiter is the largest planet." } }) });
  const r = await handle(req("/v1/report", { itemType: "question", item: { prompt: "Largest planet?", options: ["Earth", "Jupiter"], answer: "Earth" } }), baseEnv, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  const body = (await r.json()) as { confirmedError: boolean; corrected: { correctIndex: number } };
  assert.equal(body.confirmedError, true);
  assert.equal(body.corrected.correctIndex, 1);
});

test("video: explicit not-configured, key stays server-side", async () => {
  const store = new MemoryStore();
  const up = fakeUpstream({});
  const free = await handle(req("/v1/video/session", {}), baseEnv, { store, fetchImpl: up.fetchImpl });
  assert.equal(free.status, 503, "not configured is reported before any free lesson is used");
  const ultra = { ...baseEnv, DEV_PLAN_OVERRIDE: "ULTRA" };
  const nc = await handle(req("/v1/video/session", {}), ultra, { store, fetchImpl: up.fetchImpl });
  assert.equal(((await nc.json()) as { error: { code: string } }).error.code, "not_configured");
  const ok = await handle(req("/v1/video/session", { subject: "Physics", quality: "low" }), { ...ultra, SIMLI_API_KEY: "sk_simli", SIMLI_FACES: "default:face1" }, { store, fetchImpl: up.fetchImpl });
  assert.equal(ok.status, 200);
  const body = (await ok.json()) as Record<string, unknown>;
  assert.equal(body.sessionToken, "tok_123");
  assert.equal(body.resolution, 512);
  assert.ok(!JSON.stringify(body).includes("sk_simli"));
  const tokenCall = up.calls.find((c) => c.url.endsWith("/compose/token"))!;
  assert.equal(tokenCall.headers!["x-simli-api-key"], "sk_simli");
});

test("plans: unverified purchases are free; dev override ignored in production", async () => {
  assert.equal(loadConfig({ ENVIRONMENT: "production", DEV_PLAN_OVERRIDE: "ULTRA" }).devPlanOverride, null);
  const r = await handle(req("/v1/account", undefined, { "x-purchase-token": "fake" }), { ...baseEnv, ENVIRONMENT: "production", DEV_PLAN_OVERRIDE: "ULTRA" }, { store: new MemoryStore() });
  assert.equal(((await r.json()) as { plan: string }).plan, "FREE");
});

test("rate limiting kicks in for bursts", async () => {
  const store = new MemoryStore();
  let last = 0;
  for (let i = 0; i < 31; i++) last = (await handle(req("/v1/account"), baseEnv, { store, now: () => 1_000_000 })).status;
  assert.equal(last, 429);
});

test("video: one free 5-minute lesson per install, reconnects share it, then Ultra is required", async () => {
  const store = new MemoryStore();
  const up = fakeUpstream({});
  let t = Date.UTC(2026, 11, 15, 12, 0, 0);
  const env = { ...baseEnv, SIMLI_API_KEY: "sk_simli", SIMLI_FACES: "default:face1", VIDEO_TRIAL_DAILY_CAP: "50" };
  const deps = { store, fetchImpl: up.fetchImpl, now: () => t };
  const ip = { "cf-connecting-ip": "203.0.113.7" };

  const acc0 = (await (await handle(req("/v1/account", undefined, ip), env, deps)).json()) as { videoTrialSecondsLeft: number };
  assert.equal(acc0.videoTrialSecondsLeft, 300);

  const first = await handle(req("/v1/video/session", { subject: "Physics" }, ip), env, deps);
  assert.equal(first.status, 200);
  const b1 = (await first.json()) as { trial: boolean; maxSeconds: number };
  assert.equal(b1.trial, true);
  assert.equal(b1.maxSeconds, 300);
  assert.equal(up.calls.filter((c) => c.url.endsWith("/compose/token"))[0]!.body!.maxSessionLength, 300);

  t += 120_000; // reconnect two minutes later continues the same lesson
  const second = await handle(req("/v1/video/session", { subject: "Physics" }, ip), env, deps);
  assert.equal(((await second.json()) as { maxSeconds: number }).maxSeconds, 180);

  t += 200_000; // past five minutes
  const over = await handle(req("/v1/video/session", { subject: "Physics" }, ip), env, deps);
  assert.equal(over.status, 403);
  assert.equal(((await over.json()) as { error: { code: string } }).error.code, "plan_required");
  const acc1 = (await (await handle(req("/v1/account", undefined, ip), env, deps)).json()) as { videoTrialSecondsLeft: number };
  assert.equal(acc1.videoTrialSecondsLeft, 0);
});

test("video: free lessons are capped per network and per day", async () => {
  const up = fakeUpstream({});
  const env = { ...baseEnv, SIMLI_API_KEY: "sk_simli", SIMLI_FACES: "default:face1", VIDEO_TRIAL_DAILY_CAP: "50" };
  const deps = { store: new MemoryStore(), fetchImpl: up.fetchImpl };
  const id = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
  const start = (n: number, ip: string, e: Record<string, string> = env) =>
    handle(req("/v1/video/session", { subject: "x" }, { "x-install-id": id(n), "cf-connecting-ip": ip }), e, deps);
  for (let n = 1; n <= 3; n++) assert.equal((await start(n, "198.51.100.1")).status, 200);
  assert.equal((await start(4, "198.51.100.1")).status, 403, "fourth reinstall on the same network gets no new lesson");

  const capped = { ...env, VIDEO_TRIAL_DAILY_CAP: "4" };
  assert.equal((await start(5, "198.51.100.2", capped)).status, 200);
  const r = await start(6, "198.51.100.3", capped);
  assert.equal(r.status, 429);
  assert.equal(((await r.json()) as { error: { code: string } }).error.code, "quota_exceeded");
});

test("video: no free lessons without durable storage (KV), so they can't be reused after restarts", async () => {
  const up = fakeUpstream({});
  const env = { ...baseEnv, SIMLI_API_KEY: "sk_simli", SIMLI_FACES: "default:face1", VIDEO_TRIAL_DAILY_CAP: "50" };
  const r = await handle(req("/v1/video/session", { subject: "x" }), env, { fetchImpl: up.fetchImpl });
  assert.equal(r.status, 403);
});

test("video: free lessons are off by default (they cost Simli minutes)", async () => {
  const up = fakeUpstream({});
  const env = { ...baseEnv, SIMLI_API_KEY: "sk_simli", SIMLI_FACES: "default:face1" };
  const r = await handle(req("/v1/video/session", { subject: "x" }), env, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(r.status, 403);
  assert.equal(up.calls.filter((c) => c.url.endsWith("/compose/token")).length, 0, "no Simli session is created");
});

test("KV over its free daily write limit: the app keeps working and counting", async () => {
  const kv = { get: async () => null, put: async () => { throw new Error("KV put() limit exceeded for the day."); } };
  const store = new KvStore(kv);
  await store.put("q:x", "3", 60);
  assert.equal(await store.get("q:x"), "3");
});

test("testers listed in TESTER_IDS get Ultra; everyone else stays Free", async () => {
  const env = { ...baseEnv, ENVIRONMENT: "production", TESTER_IDS: ` ${INSTALL.toUpperCase()} , other ` };
  const me = (await (await handle(req("/v1/account"), env, { store: new MemoryStore() })).json()) as { plan: string };
  assert.equal(me.plan, "ULTRA");
  const someone = await handle(req("/v1/account", undefined, { "x-install-id": "00000000-0000-4000-8000-000000000999" }), env, { store: new MemoryStore() });
  assert.equal(((await someone.json()) as { plan: string }).plan, "FREE");
});

test("tts: Azure voice for Pro/Ultra, key stays server-side, free plan 403, no key 503", async () => {
  const up = fakeUpstream({});
  const env = { ...baseEnv, AZURE_SPEECH_KEY: "az_secret" };
  const free = await handle(req("/v1/tts", { text: "Cześć!", lang: "pl" }), env, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(free.status, 403);
  const pro = { ...env, DEV_PLAN_OVERRIDE: "PRO" };
  const ok = await handle(req("/v1/tts", { text: "Cześć, jestem Sarah.", lang: "pl", persona: "sarah" }), pro, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(ok.status, 200);
  const body = (await ok.json()) as { audio: string; sampleRate: number };
  assert.equal(body.sampleRate, 24000);
  assert.equal(body.audio, "AAAQACAA");
  assert.ok(!JSON.stringify(body).includes("az_secret"));
  const call = up.calls.find((c) => c.url.includes("tts.speech.microsoft.com"))!;
  assert.equal(call.headers!["ocp-apim-subscription-key"], "az_secret");
  assert.ok(call.url.startsWith("https://westeurope."));
  const nokey = await handle(req("/v1/tts", { text: "x", lang: "pl" }), { ...baseEnv, DEV_PLAN_OVERRIDE: "PRO" }, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(nokey.status, 503);
});

test("tts: Google Chirp 3 HD preferred when GOOGLE_API_KEY is set; WAV header stripped; monthly global ceiling", async () => {
  const up = fakeUpstream({});
  const env = { ...baseEnv, GOOGLE_API_KEY: "g_secret", AZURE_SPEECH_KEY: "az", DEV_PLAN_OVERRIDE: "PRO" };
  const ok = await handle(req("/v1/tts", { text: "Cześć, jestem Anna.", lang: "pl", persona: "anna" }), env, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(ok.status, 200);
  const body = (await ok.json()) as { audio: string; sampleRate: number; encoding: string };
  assert.equal(body.audio, "AAAQACAA");
  assert.equal(body.sampleRate, 24000);
  assert.ok(!JSON.stringify(body).includes("g_secret"));
  const call = up.calls.find((c) => c.url.includes("texttospeech.googleapis.com"))!;
  assert.equal(call.headers!["x-goog-api-key"], "g_secret");
  assert.ok(!call.url.includes("g_secret"), "key goes in a header, not the URL");
  assert.equal((call.body as { voice: { name: string } }).voice.name, "pl-PL-Chirp3-HD-Kore");
  assert.ok(!up.calls.some((c) => c.url.includes("microsoft")));
  // Monthly ceiling across all users keeps usage inside the free allowance.
  const tight = { ...env, TTS_MONTHLY_CHAR_BUDGET: "30" };
  const s = new MemoryStore();
  assert.equal((await handle(req("/v1/tts", { text: "a".repeat(20), lang: "pl" }), tight, { store: s, fetchImpl: up.fetchImpl })).status, 200);
  const over = await handle(req("/v1/tts", { text: "a".repeat(20), lang: "pl" }), tight, { store: s, fetchImpl: up.fetchImpl });
  assert.equal(over.status, 503);
});

test("tts: Google service account signs in with a JWT and sends a Bearer token, never the private key", async () => {
  const pair = (await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"])) as CryptoKeyPair;
  const der = new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey));
  const pem = `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...der))}\n-----END PRIVATE KEY-----\n`;
  const sa = JSON.stringify({ client_email: "tts@recall.iam.gserviceaccount.com", private_key: pem });
  const up = fakeUpstream({});
  const env = { ...baseEnv, GOOGLE_TTS_SERVICE_ACCOUNT_JSON: sa, GOOGLE_API_KEY: "g_key", DEV_PLAN_OVERRIDE: "ULTRA" };
  const ok = await handle(req("/v1/tts", { text: "Dzień dobry", lang: "pl" }), env, { store: new MemoryStore(), fetchImpl: up.fetchImpl });
  assert.equal(ok.status, 200);
  assert.ok(up.calls.some((c) => c.url === "https://oauth2.googleapis.com/token"));
  const call = up.calls.find((c) => c.url.includes("texttospeech.googleapis.com"))!;
  assert.equal(call.headers!["authorization"], "Bearer ya29.test");
  assert.equal(call.headers!["x-goog-api-key"], undefined);
  assert.ok(!JSON.stringify(await ok.json()).includes("PRIVATE"));
});

test("tts: monthly per-user cap and daily global budget protect costs", async () => {
  const up = fakeUpstream({});
  const store = new MemoryStore();
  const ultra = { ...baseEnv, AZURE_SPEECH_KEY: "k", DEV_PLAN_OVERRIDE: "ULTRA", TTS_DAILY_CHAR_BUDGET: "1000000" };
  const big = "a".repeat(1500);
  let last = 200;
  for (let n = 0; n < 101 && last === 200; n++) last = (await handle(req("/v1/tts", { text: big, lang: "pl" }), ultra, { store, fetchImpl: up.fetchImpl })).status;
  assert.equal(last, 429, "Ultra stops at 150k characters a month");
  const tight = { ...ultra, TTS_DAILY_CHAR_BUDGET: "2000" };
  const s2 = new MemoryStore();
  assert.equal((await handle(req("/v1/tts", { text: big, lang: "pl" }), tight, { store: s2, fetchImpl: up.fetchImpl })).status, 200);
  const over = await handle(req("/v1/tts", { text: big, lang: "pl" }), tight, { store: s2, fetchImpl: up.fetchImpl });
  assert.equal(over.status, 503);
  assert.equal(((await over.json()) as { error: { code: string } }).error.code, "budget_exhausted");
});

/* ------------------------------------------------------------------ accounts (Firebase ID tokens) */

async function firebaseSigner(projectId: string) {
  const pair = (await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"],
  )) as CryptoKeyPair;
  const jwk = { ...(await crypto.subtle.exportKey("jwk", pair.publicKey)), kid: "k1", alg: "RS256", use: "sig" };
  const b64 = (b: Uint8Array | string) => Buffer.from(b).toString("base64url");
  const sign = async (claims: Record<string, unknown>, kid = "k1") => {
    const head = b64(JSON.stringify({ alg: "RS256", kid, typ: "JWT" }));
    const body = b64(JSON.stringify(claims));
    const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", pair.privateKey, new TextEncoder().encode(`${head}.${body}`)));
    return `${head}.${body}.${b64(sig)}`;
  };
  const now = Math.floor(Date.now() / 1000);
  const claims = (over: Record<string, unknown> = {}) => ({
    iss: `https://securetoken.google.com/${projectId}`, aud: projectId, sub: "uid_abc", email: "Artem@Example.com",
    iat: now - 10, exp: now + 3600, auth_time: now - 10, ...over,
  });
  const fetchImpl = async (url: string) => {
    if (url.includes("securetoken@system.gserviceaccount.com")) {
      return new Response(JSON.stringify({ keys: [jwk] }), { headers: { "cache-control": "public, max-age=3600" } });
    }
    return new Response("not found", { status: 404 });
  };
  return { sign, claims, fetchImpl };
}

test("accounts: valid Firebase tokens count usage per account; bad ones are refused", async () => {
  const { resetAuthKeyCache } = await import("../src/auth.ts");
  resetAuthKeyCache();
  const fb = await firebaseSigner("recall-test");
  const env = { ...baseEnv, FIREBASE_PROJECT_ID: "recall-test" };
  const store = new MemoryStore();
  const call = async (token?: string) => handle(req("/v1/account", undefined, token ? { authorization: `Bearer ${token}` } : {}), env, { store, fetchImpl: fb.fetchImpl });

  const ok = await call(await fb.sign(fb.claims()));
  assert.equal(ok.status, 200);
  assert.equal(((await ok.json()) as { signedIn: boolean }).signedIn, true);

  // no token is fine while REQUIRE_SIGN_IN is off
  assert.equal(((await (await call()).json()) as { signedIn: boolean }).signedIn, false);

  for (const bad of [
    await fb.sign(fb.claims({ aud: "someone-else" })),
    await fb.sign(fb.claims({ iss: "https://securetoken.google.com/someone-else" })),
    await fb.sign(fb.claims({ exp: Math.floor(Date.now() / 1000) - 3600 })),
    await fb.sign(fb.claims({ sub: "" })),
    await fb.sign(fb.claims(), "unknown-kid"),
    (await fb.sign(fb.claims())).replace(/\.[^.]+$/, ".AAAA"),
    "not-a-jwt",
  ]) {
    const r = await call(bad);
    assert.equal(r.status, 401, `token should be refused: ${bad.slice(0, 20)}`);
    assert.equal(((await r.json()) as { error: { code: string } }).error.code, "auth_invalid");
  }

  const strict = await handle(req("/v1/account"), { ...env, REQUIRE_SIGN_IN: "true" }, { store, fetchImpl: fb.fetchImpl });
  assert.equal(strict.status, 401);
});

test("accounts: testers can be listed by email; account deletion forgets the counters", async () => {
  const { resetAuthKeyCache } = await import("../src/auth.ts");
  resetAuthKeyCache();
  const fb = await firebaseSigner("recall-test");
  const env = { ...baseEnv, ENVIRONMENT: "production", FIREBASE_PROJECT_ID: "recall-test", TESTER_IDS: "artem@example.com" };
  const store = new MemoryStore();
  const token = await fb.sign(fb.claims());
  const auth = { authorization: `Bearer ${token}` };
  const me = (await (await handle(req("/v1/account", undefined, auth), env, { store, fetchImpl: fb.fetchImpl })).json()) as { plan: string };
  assert.equal(me.plan, "ULTRA");

  const day = new Date().toISOString().slice(0, 10);
  await store.put(`q:quiz:u:uid_abc:${day}`, "4", 3600);
  await store.put(`q:quiz:${INSTALL}:${day}`, "2", 3600);
  const refused = await handle(req("/v1/account/delete", {}, auth), env, { store, fetchImpl: fb.fetchImpl });
  assert.equal(refused.status, 400);
  const del = await handle(req("/v1/account/delete", { confirm: true }, auth), env, { store, fetchImpl: fb.fetchImpl });
  assert.equal(del.status, 200);
  assert.equal(await store.get(`q:quiz:u:uid_abc:${day}`), null);
  assert.equal(await store.get(`q:quiz:${INSTALL}:${day}`), null);
});
