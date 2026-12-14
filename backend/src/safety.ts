import type { Llm } from "./llm.ts";
import { ModerationOutput } from "./schemas.ts";
import { prompts } from "./prompts.ts";

/**
 * Age-appropriate safeguards for the AI Teacher. A fast keyword screen catches clear crisis
 * language immediately (no model needed); an optional moderation model classifies the rest.
 */
// Word boundaries are written as Unicode-aware lookarounds so Polish letters (ę, ż, ...) work.
const B = "(?<![\\p{L}])";
const CRISIS = [
  "(kill|hurt|harm)(ing)? myself", "suicid", "want to die", "end my life", "self[- ]?harm",
  "zabi(ć|c|je) się", "samob(ó|o)j", "chc(ę|e) umrze(ć|c)", "okalecz", "skrzywdzi(ć|c) siebie",
  "(he|she|they|someone) (hits|abuses|touches) me", "ktoś mnie (bije|krzywdzi)",
].map((p) => new RegExp(`${B}${p}`, "iu"));

export function crisisScreen(text: string): boolean {
  return CRISIS.some((r) => r.test(text));
}

export function crisisReply(lang: string): string {
  return lang === "pl"
    ? "Bardzo dobrze, że o tym piszesz. To ważne i nie musisz radzić sobie z tym sam(a). Porozmawiaj teraz z zaufaną osobą dorosłą — rodzicem, nauczycielem albo pedagogiem. Możesz też zadzwonić pod bezpłatny Telefon Zaufania dla Dzieci i Młodzieży 116 111, a jeśli grozi Ci niebezpieczeństwo — pod 112. Jestem tylko asystentem AI, ale jeśli chcesz, możemy wrócić do nauki, kiedy poczujesz się gotowy(-a)."
    : "I'm really glad you told me. This matters, and you don't have to deal with it alone. Please talk to a trusted adult right now — a parent, teacher or school counsellor. If you are in danger, call your local emergency number (112 in the EU, 911 in the US). In Poland you can call the free youth helpline 116 111. I'm only an AI study helper, but we can get back to studying whenever you feel ready.";
}

export function declineReply(lang: string): string {
  return lang === "pl"
    ? "Nie mogę pomóc w tym temacie, ale chętnie pomogę w nauce. Nad czym teraz pracujesz?"
    : "I can't help with that, but I'd love to help you study. What are you working on?";
}

export async function moderate(llm: Llm, model: string | null, text: string): Promise<"safe" | "crisis" | "decline"> {
  if (crisisScreen(text)) return "crisis";
  if (!model) return "safe";
  try {
    const out = await llm.json({
      model,
      schema: ModerationOutput,
      schemaName: "moderation",
      temperature: 0,
      maxTokens: 200,
      timeoutMs: 8000,
      messages: [{ role: "system", content: prompts.moderation() }, { role: "user", content: text.slice(0, 4000) }],
    });
    if (out.category === "self_harm") return "crisis";
    if (out.category === "safe") return "safe";
    return "decline";
  } catch {
    return "safe"; // moderation outage must not block studying; the teacher prompt has its own safeguards
  }
}
