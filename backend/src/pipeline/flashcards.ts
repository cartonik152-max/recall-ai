import { ApiError } from "../http.ts";
import { FlashcardOutput, type FlashcardRequest } from "../schemas.ts";
import { prompts } from "../prompts.ts";
import { dropRejected, groundingCheck, normalize, verifyStatements } from "../verify.ts";
import { GenericCache } from "../cache.ts";
import { QUOTAS } from "../entitlements.ts";
import { type Ctx, newId } from "./context.ts";

export async function generateFlashcards(ctx: Ctx, req: FlashcardRequest) {
  if (req.material && !QUOTAS[ctx.plan].photoPdf && req.material.length > 4000) {
    throw new ApiError(403, "plan_required", "Long documents and photos need Recall Pro.");
  }
  const key = GenericCache.isCacheable(req)
    ? await ctx.cache.key("cards", { t: req.topic, s: req.subject, c: req.count, l: req.level, g: req.lang })
    : null;
  await ctx.quotas.consume(ctx.caller, "flashcards", QUOTAS[ctx.plan].flashcards);
  try {
    if (key) {
      const hit = await ctx.cache.get<{ title: string; cards: { front: string; back: string; concept: string }[] }>(key);
      if (hit) return { ...hit, cards: hit.cards.map((c) => ({ ...c, id: newId() })) };
    }
    const out = await ctx.llm.json({
      model: ctx.cfg.generationModel,
      schema: FlashcardOutput,
      schemaName: "flashcards",
      reasoningEffort: "low",
      maxTokens: 6000,
      timeoutMs: 60_000,
      messages: [
        { role: "system", content: prompts.flashcards(req.lang, req.level, Boolean(req.material)) },
        { role: "user", content: JSON.stringify({ topic: req.topic, subject: req.subject, numberOfCards: req.count, focusConcepts: req.focusConcepts, notes: req.material }) },
      ],
    });
    // Dedupe fronts, check grounding, then verify each card's claim independently.
    const seen = new Set<string>();
    let cards = out.cards.filter((c) => {
      const k = normalize(c.front);
      if (seen.has(k)) return false;
      seen.add(k);
      return true;
    });
    cards = dropRejected(cards, groundingCheck(cards, req.material));
    cards = dropRejected(cards, await verifyStatements(ctx.llm, ctx.cfg.verifierModel, cards.map((c) => `${c.front} — ${c.back}`), req.lang, req.material));
    if (cards.length === 0) throw new ApiError(502, "generation_failed", "We couldn't create flashcards we're confident are correct.");
    const body = {
      title: out.title,
      notes: cards.length < req.count ? [`fewer_verified:${cards.length}`] : [],
      cards: cards.slice(0, req.count).map((c) => ({ id: newId(), front: c.front.trim(), back: c.back.trim(), concept: c.concept.trim() })),
    };
    if (key && body.cards.length === req.count) await ctx.cache.put(key, body);
    return body;
  } catch (e) {
    await ctx.quotas.refund(ctx.caller, "flashcards");
    throw e;
  }
}
