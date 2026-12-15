import type { Config } from "../env.ts";
import type { Llm } from "../llm.ts";
import type { Quotas, Store } from "../limits.ts";
import type { GenericCache } from "../cache.ts";
import type { Plan } from "../entitlements.ts";
import type { GeneratedQuestion } from "../schemas.ts";
import type { FetchLike } from "../llm.ts";

export interface Ctx {
  cfg: Config;
  llm: Llm;
  quotas: Quotas;
  cache: GenericCache;
  store: Store;
  caller: string;
  /** Client IP (abuse guards only; never stored beyond short-lived counters). */
  ip: string;
  now: () => number;
  /** True when counters survive restarts (Cloudflare KV). Free trials need it, or they could be reused. */
  durableStore: boolean;
  plan: Plan;
  fetchImpl: FetchLike;
}

/** Shape the app's Codecs.question() reads. */
export function toAppQuestion(q: GeneratedQuestion, id: string) {
  return {
    id,
    type: q.type === "multiple_choice" ? "MULTIPLE_CHOICE" : "SHORT_ANSWER",
    prompt: q.prompt.trim(),
    options: q.type === "multiple_choice" ? q.options.map((o) => o.trim()) : [],
    correctIndex: q.type === "multiple_choice" ? q.correctIndex : -1,
    answer: q.answer.trim(),
    acceptableAnswers: q.acceptableAnswers.map((a) => a.trim()).filter(Boolean),
    numericAnswer: q.numericAnswer,
    tolerance: q.tolerance,
    explanation: q.explanation.trim(),
    concept: q.concept.trim(),
    sourceQuote: q.sourceQuote,
  };
}

export function newId() {
  return crypto.randomUUID();
}
