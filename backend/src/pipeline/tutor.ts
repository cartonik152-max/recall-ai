import { videoTrialActive } from "./video.ts";
import { ApiError } from "../http.ts";
import { GradeOutput, ReportOutput, TeacherOutput, type GradeRequest, type ReportRequest, type TeacherRequest } from "../schemas.ts";
import { prompts } from "../prompts.ts";
import { QUOTAS } from "../entitlements.ts";
import { crisisReply, declineReply, moderate } from "../safety.ts";
import { sha256Hex } from "../http.ts";
import type { Ctx } from "./context.ts";

/** Semantic grading of short answers: accepts equivalent wording instead of exact matches. */
export async function gradeAnswer(ctx: Ctx, req: GradeRequest) {
  await ctx.quotas.consume(ctx.caller, "grade", 300); // generous anti-abuse ceiling, same for all plans
  const out = await ctx.llm.json({
    model: ctx.cfg.fastModel,
    schema: GradeOutput,
    schemaName: "grade",
    temperature: 0,
    reasoningEffort: "low",
    maxTokens: 800,
    timeoutMs: 20_000,
    messages: [
      { role: "system", content: prompts.grader(req.lang) },
      { role: "user", content: JSON.stringify({ question: req.question, expectedAnswer: req.expectedAnswer, alsoAccepted: req.acceptableAnswers, studentAnswer: req.studentAnswer }) },
    ],
  });
  return out;
}

export async function teacherChat(ctx: Ctx, req: TeacherRequest) {
  const q = QUOTAS[ctx.plan];
  if (req.mode === "voice" && !q.voice) throw new ApiError(403, "plan_required", "Voice tutoring is part of Recall Pro.");
  if (req.mode === "video" && !q.video && !(await videoTrialActive(ctx))) throw new ApiError(403, "plan_required", "Video tutoring is part of Recall Ultra.");
  const last = req.messages[req.messages.length - 1]!;
  if (last.role !== "user") throw new ApiError(400, "bad_request", "The last message must be from the student.");

  const verdict = await moderate(ctx.llm, ctx.cfg.moderationModel, last.text);
  if (verdict === "crisis") return { reply: crisisReply(req.lang), safety: "crisis" };
  if (verdict === "decline") return { reply: declineReply(req.lang), safety: "declined" };

  await ctx.quotas.consume(ctx.caller, "teacher", q.teacher);
  const profile = req.learnerProfile
    ? JSON.stringify({
        weakConcepts: req.learnerProfile.weakConcepts.slice(0, q.personalizationDepth),
        difficultFlashcards: req.learnerProfile.difficultFlashcards.slice(0, q.personalizationDepth),
      })
    : null;
  try {
    const out = await ctx.llm.json({
      model: ctx.cfg.generationModel,
      schema: TeacherOutput,
      schemaName: "teacher_reply",
      temperature: 0.5,
      reasoningEffort: "low",
      maxTokens: 1500,
      timeoutMs: 30_000,
      messages: [
        { role: "system", content: prompts.teacher({ lang: req.lang, level: req.level, subject: req.subject, name: req.teacherName, mode: req.mode, ageBand: req.ageBand, profile }) },
        ...req.messages.slice(-16).map((m) => ({ role: m.role === "user" ? ("user" as const) : ("assistant" as const), content: m.text })),
      ],
    });
    return { reply: out.reply, safety: "ok" };
  } catch (e) {
    await ctx.quotas.refund(ctx.caller, "teacher");
    throw e;
  }
}

/** Student reports a wrong answer: independent re-check; confirmed corrections go back to the app. */
export async function reportItem(ctx: Ctx, req: ReportRequest) {
  await ctx.quotas.consume(ctx.caller, "report", 30);
  const out = await ctx.llm.json({
    model: ctx.cfg.verifierModel,
    schema: ReportOutput,
    schemaName: "report",
    temperature: 0,
    reasoningEffort: "high",
    maxTokens: 2500,
    messages: [
      { role: "system", content: prompts.report(req.lang) },
      { role: "user", content: JSON.stringify({ itemType: req.itemType, item: req.item, studentReason: req.reason }) },
    ],
  });
  // Keep an anonymous record for quality review (content only; no user identifiers).
  const id = await sha256Hex(JSON.stringify(req.item));
  await ctx.store.put(`report:${new Date().toISOString().slice(0, 10)}:${id.slice(0, 16)}`, JSON.stringify({ item: req.item, reason: req.reason, result: out }), 90 * 86400);
  return out;
}
