import { ApiError } from "../http.ts";
import { QuizOutput, type GeneratedQuestion, type QuizRequest } from "../schemas.ts";
import { prompts } from "../prompts.ts";
import { dropRejected, groundingCheck, mathCheck, structuralCheck, verifierPass } from "../verify.ts";
import { GenericCache } from "../cache.ts";
import { QUOTAS } from "../entitlements.ts";
import { type Ctx, newId, toAppQuestion } from "./context.ts";

const MAX_ROUNDS = 2;

/** Generates questions, then runs every accuracy check. Only verified questions are returned. */
export async function verifiedQuestions(ctx: Ctx, req: QuizRequest, want: number): Promise<{ title: string; questions: GeneratedQuestion[]; dropped: number }> {
  let title = req.topic;
  const kept: GeneratedQuestion[] = [];
  let dropped = 0;
  for (let round = 0; round < MAX_ROUNDS && kept.length < want; round++) {
    const ask = Math.min(25, Math.ceil((want - kept.length) * 1.3) + 1);
    const out = await ctx.llm.json({
      model: ctx.cfg.generationModel,
      schema: QuizOutput,
      schemaName: "quiz",
      reasoningEffort: "medium",
      maxTokens: 9000,
      timeoutMs: 60_000,
      messages: [
        { role: "system", content: prompts.quiz(req.lang, req.level, Boolean(req.material)) },
        {
          role: "user",
          content: JSON.stringify({
            topic: req.topic,
            subject: req.subject || undefined,
            difficulty: req.difficulty,
            numberOfQuestions: ask,
            allowedTypes: req.types.map((t) => t.toLowerCase()),
            focusConcepts: req.focusConcepts,
            avoidPrompts: [...req.avoidPrompts, ...kept.map((q) => q.prompt)],
            material: req.material,
          }),
        },
      ],
    });
    if (round === 0) title = out.title;
    const allowed = new Set(req.types.map((t) => t.toLowerCase()));
    let batch = out.questions.filter((q) => allowed.has(q.type));
    // Checks run on the batch together with already-kept questions so duplicates across rounds are caught.
    const combined = [...kept, ...batch];
    const structural = structuralCheck(combined).filter((r) => r.index >= kept.length).map((r) => ({ ...r, index: r.index - kept.length }));
    const before = batch.length;
    batch = dropRejected(batch, structural, mathCheck(batch), groundingCheck(batch, req.material));
    batch = dropRejected(batch, await verifierPass(ctx.llm, ctx.cfg.verifierModel, batch, req.lang, req.material));
    dropped += before - batch.length + (out.questions.length - before);
    kept.push(...batch);
  }
  return { title, questions: kept.slice(0, want), dropped };
}

export async function generateQuiz(ctx: Ctx, req: QuizRequest) {
  if (req.material && !QUOTAS[ctx.plan].photoPdf && req.material.length > 4000) {
    // Pasted text is free; large documents (photo/PDF extraction) are a Pro feature.
    throw new ApiError(403, "plan_required", "Long documents and photos need Recall Pro.");
  }
  const cacheable = GenericCache.isCacheable(req);
  const key = cacheable ? await ctx.cache.key("quiz", { t: req.topic, s: req.subject, d: req.difficulty, c: req.count, l: req.level, g: req.lang, y: req.types.join() }) : null;
  await ctx.quotas.consume(ctx.caller, "quiz", QUOTAS[ctx.plan].quiz);
  try {
    if (key) {
      const hit = await ctx.cache.get<ReturnType<typeof shape>>(key);
      if (hit) return { ...hit, questions: hit.questions.map((q) => ({ ...q, id: newId() })) };
    }
    const result = await verifiedQuestions(ctx, req, req.count);
    if (result.questions.length === 0) throw new ApiError(502, "generation_failed", "We couldn't create questions we're confident are correct. Try rephrasing the topic.");
    const body = shape(req, result);
    if (key && body.questions.length === req.count) await ctx.cache.put(key, body);
    return body;
  } catch (e) {
    await ctx.quotas.refund(ctx.caller, "quiz");
    throw e;
  }
}

function shape(req: QuizRequest, r: { title: string; questions: GeneratedQuestion[]; dropped: number }) {
  const notes: string[] = [];
  if (r.questions.length < req.count) notes.push(`fewer_verified:${r.questions.length}`);
  if (req.material && r.questions.length < req.count) notes.push("material_limited");
  return {
    title: r.title,
    groundedInMaterial: Boolean(req.material),
    notes,
    questions: r.questions.map((q) => toAppQuestion(q, newId())),
  };
}
