import { ApiError } from "../http.ts";
import { PanicOutput, type PanicRequest } from "../schemas.ts";
import { prompts } from "../prompts.ts";
import { dropRejected, groundingCheck, mathCheck, structuralCheck, verifierPass, verifyStatements } from "../verify.ts";
import { QUOTAS } from "../entitlements.ts";
import { type Ctx, newId, toAppQuestion } from "./context.ts";

const SECTIONS = [
  ["theory", "THEORY"],
  ["definitions", "DEFINITIONS"],
  ["formulas", "FORMULAS"],
  ["commonMistakes", "COMMON_MISTAKES"],
  ["keyFacts", "KEY_FACTS"],
] as const;

/** Panic Mode: concise revision + exactly one verified final question. Never cached (personalised). */
export async function generatePanic(ctx: Ctx, req: PanicRequest) {
  if (req.material && !QUOTAS[ctx.plan].photoPdf && req.material.length > 4000) {
    throw new ApiError(403, "plan_required", "Long documents and photos need Recall Pro.");
  }
  await ctx.quotas.consume(ctx.caller, "panic", QUOTAS[ctx.plan].panic);
  try {
    for (let attempt = 0; attempt < 2; attempt++) {
      const out = await ctx.llm.json({
        model: ctx.cfg.generationModel,
        schema: PanicOutput,
        schemaName: "panic",
        reasoningEffort: "low",
        maxTokens: 5000,
        timeoutMs: 45_000,
        messages: [
          { role: "system", content: prompts.panic(req.lang, req.level, req.minutes, Boolean(req.material)) },
          { role: "user", content: JSON.stringify({ topic: req.topic, subject: req.subject, focusConcepts: req.focusConcepts.slice(0, QUOTAS[ctx.plan].personalizationDepth), material: req.material }) },
        ],
      });
      const fq = [out.finalQuestion];
      const qProblems = [...structuralCheck(fq), ...mathCheck(fq), ...groundingCheck(fq, req.material)];
      if (qProblems.length > 0) continue;
      if ((await verifierPass(ctx.llm, ctx.cfg.verifierModel, fq, req.lang, req.material)).length > 0) continue;

      // Verify every note; drop anything judged incorrect or uncertain.
      const flat = SECTIONS.flatMap(([k]) => out[k].map((item) => ({ k, item })));
      const rejected = await verifyStatements(ctx.llm, ctx.cfg.verifierModel, flat.map((f) => `${f.item.title}: ${f.item.body}`), req.lang, req.material);
      const kept = dropRejected(flat, rejected);
      const sections = SECTIONS.map(([k, kind]) => ({ kind, items: kept.filter((f) => f.k === k).map((f) => ({ title: f.item.title.trim(), body: f.item.body.trim() })) }))
        .filter((s) => s.items.length > 0);
      if (sections.length === 0) continue;
      return {
        title: out.title,
        sections,
        finalQuestion: toAppQuestion(out.finalQuestion, newId()),
        prioritizedConcepts: req.focusConcepts,
        notes: rejected.length > 0 ? [`removed_unverified:${rejected.length}`] : [],
      };
    }
    throw new ApiError(502, "generation_failed", "We couldn't build a revision sheet we're confident in. Try a more specific topic.");
  } catch (e) {
    await ctx.quotas.refund(ctx.caller, "panic");
    throw e;
  }
}
