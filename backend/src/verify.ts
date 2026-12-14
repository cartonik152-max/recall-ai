import type { GeneratedQuestion } from "./schemas.ts";
import { VerifyOutput, StatementVerifyOutput } from "./schemas.ts";
import { closeEnough, evaluateOrNull } from "./math.ts";
import type { Llm } from "./llm.ts";
import { prompts } from "./prompts.ts";

/** Lower-case, strip accents and punctuation, collapse spaces (mirrors the app's AnswerGrader.normalize). */
export function normalize(s: string): string {
  return s
    .toLowerCase()
    .replace(/ł/g, "l")
    .normalize("NFD")
    .replace(/\p{Mn}+/gu, "")
    .replace(/[^\p{L}\p{N}\s]/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
}

const META_OPTION = /^(all|none|both|neither) of (the )?(above|these|them)$|^(wszystkie|zadne) (z )?(powyzszych)$/;

export interface Rejection {
  index: number;
  reason: string;
}

/** Structural checks: options, indices, duplicates, contradictions. Returns indices to drop. */
export function structuralCheck(questions: GeneratedQuestion[]): Rejection[] {
  const out: Rejection[] = [];
  const seen: { tokens: Set<string>; answer: string }[] = [];
  questions.forEach((q, index) => {
    const reject = (reason: string) => out.push({ index, reason });
    if (q.type === "multiple_choice") {
      if (q.options.length < 3 || q.options.length > 5) return reject("option_count");
      if (q.correctIndex < 0 || q.correctIndex >= q.options.length) return reject("correct_index");
      const norm = q.options.map(normalize);
      if (new Set(norm).size !== norm.length) return reject("duplicate_options");
      if (norm.filter((o) => META_OPTION.test(o)).length > 1) return reject("conflicting_meta_options");
      if (normalize(q.answer) !== norm[q.correctIndex]) return reject("answer_option_mismatch");
    } else if (q.answer.trim().length === 0) {
      return reject("missing_answer");
    }
    const tokens = new Set(normalize(q.prompt).split(" ").filter((t) => t.length > 1));
    for (const prev of seen) {
      const inter = [...tokens].filter((t) => prev.tokens.has(t)).length;
      const union = new Set([...tokens, ...prev.tokens]).size;
      if (union > 0 && inter / union >= 0.8) {
        return reject(prev.answer === normalize(q.answer) ? "duplicate" : "contradictory_duplicate");
      }
    }
    seen.push({ tokens, answer: normalize(q.answer) });
  });
  return out;
}

/** Programmatic check of any calculation the model claimed. Mismatch or unparseable → reject. */
export function mathCheck(questions: GeneratedQuestion[]): Rejection[] {
  const out: Rejection[] = [];
  questions.forEach((q, index) => {
    if (!q.calculation) return;
    const value = evaluateOrNull(q.calculation);
    if (value === null) return out.push({ index, reason: "calculation_unparseable" });
    const claimed = q.numericAnswer ?? Number(q.answer.replace(",", ".").match(/-?\d+(\.\d+)?(e[-+]?\d+)?/i)?.[0] ?? NaN);
    if (!Number.isFinite(claimed)) return out.push({ index, reason: "calculation_without_answer" });
    const tol = q.tolerance ? Math.abs(value - claimed) <= q.tolerance : closeEnough(value, claimed, 5e-3);
    if (!tol) out.push({ index, reason: "calculation_mismatch" });
  });
  return out;
}

/** Does a quote actually appear in the student's material (whitespace/punctuation-insensitive)? */
export function quoteInMaterial(quote: string | null, material: string): boolean {
  if (!quote) return false;
  const q = normalize(quote);
  if (q.length < 12) return false;
  const m = normalize(material);
  if (m.includes(q)) return true;
  // Allow light paraphrase in long quotes: 90% of the quote's 4-grams must occur in the material.
  const words = q.split(" ");
  if (words.length < 8) return false;
  const grams: string[] = [];
  for (let k = 0; k + 4 <= words.length; k++) grams.push(words.slice(k, k + 4).join(" "));
  const hit = grams.filter((g) => m.includes(g)).length;
  return hit / grams.length >= 0.9;
}

export function groundingCheck(questions: { sourceQuote: string | null }[], material: string | undefined): Rejection[] {
  if (!material) return [];
  const out: Rejection[] = [];
  questions.forEach((q, index) => {
    if (!quoteInMaterial(q.sourceQuote, material)) out.push({ index, reason: "not_supported_by_material" });
  });
  return out;
}

/**
 * Independent verification pass with a second model: it answers each question itself (without the
 * explanation) and flags wrong keys, ambiguity, unsupported claims and unsafe content.
 */
export async function verifierPass(llm: Llm, model: string, questions: GeneratedQuestion[], lang: string, material?: string): Promise<Rejection[]> {
  if (questions.length === 0) return [];
  const compact = questions.map((q, index) => ({
    index,
    type: q.type,
    prompt: q.prompt,
    options: q.options,
    keyedAnswer: q.type === "multiple_choice" ? q.options[q.correctIndex] : q.answer,
    alsoAccepted: q.acceptableAnswers,
  }));
  const out = await llm.json({
    model,
    schema: VerifyOutput,
    schemaName: "verification",
    reasoningEffort: "medium",
    temperature: 0,
    maxTokens: 3000,
    messages: [
      { role: "system", content: prompts.verifier(lang, Boolean(material)) },
      { role: "user", content: JSON.stringify({ material: material ? material.slice(0, 20_000) : undefined, questions: compact }) },
    ],
  });
  const rejections: Rejection[] = [];
  const byIndex = new Map(out.verdicts.map((v) => [v.index, v]));
  questions.forEach((_, index) => {
    const v = byIndex.get(index);
    // Missing verdict = not verified = not shipped.
    if (!v) rejections.push({ index, reason: "not_verified" });
    else if (v.status !== "ok") rejections.push({ index, reason: v.status });
  });
  return rejections;
}

/** Verifies plain statements (flashcards, Panic Mode notes). Returns indices judged incorrect/uncertain. */
export async function verifyStatements(llm: Llm, model: string, statements: string[], lang: string, material?: string): Promise<Rejection[]> {
  if (statements.length === 0) return [];
  const out = await llm.json({
    model,
    schema: StatementVerifyOutput,
    schemaName: "statement_verification",
    reasoningEffort: "medium",
    temperature: 0,
    maxTokens: 2500,
    messages: [
      { role: "system", content: prompts.statementVerifier(lang, Boolean(material)) },
      { role: "user", content: JSON.stringify({ material: material ? material.slice(0, 20_000) : undefined, statements: statements.map((text, index) => ({ index, text })) }) },
    ],
  });
  const byIndex = new Map(out.verdicts.map((v) => [v.index, v]));
  const rej: Rejection[] = [];
  statements.forEach((_, index) => {
    const v = byIndex.get(index);
    if (!v) rej.push({ index, reason: "not_verified" });
    else if (v.status !== "ok") rej.push({ index, reason: v.status });
  });
  return rej;
}

export function dropRejected<T>(items: T[], ...lists: Rejection[][]): T[] {
  const bad = new Set(lists.flat().map((r) => r.index));
  return items.filter((_, i) => !bad.has(i));
}
