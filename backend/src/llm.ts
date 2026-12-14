import { z } from "zod";
import type { Config } from "./env.ts";
import { ApiError } from "./http.ts";
import type { Budget } from "./limits.ts";

export interface ChatMessage {
  role: "system" | "user" | "assistant";
  content: string;
}

export interface LlmCall<T> {
  model: string;
  messages: ChatMessage[];
  schema: z.ZodType<T>;
  schemaName: string;
  maxTokens?: number;
  temperature?: number;
  reasoningEffort?: "low" | "medium" | "high";
  timeoutMs?: number;
}

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

/**
 * OpenAI-compatible chat client (Groq by default) that only ever returns schema-valid objects.
 * - asks for JSON schema output, falls back to JSON mode if the model refuses the schema format
 * - validates with zod; one repair attempt with the validation error, then fails cleanly
 * - timeouts, one retry on 429/5xx, and token accounting against the daily budget
 */
export class Llm {
  constructor(
    private cfg: Config,
    private budget: Budget,
    private fetchImpl: FetchLike = (i, init) => fetch(i, init),
  ) {}

  get configured(): boolean {
    return this.cfg.groqKey !== null;
  }

  async json<T>(call: LlmCall<T>): Promise<T> {
    if (!this.cfg.groqKey) throw new ApiError(503, "not_configured", "The AI service is not configured on this server.");
    await this.budget.assertAvailable();
    let messages = call.messages;
    for (let attempt = 0; attempt < 2; attempt++) {
      const raw = await this.complete(call, messages);
      let parsed: unknown;
      try {
        parsed = JSON.parse(stripFences(raw));
      } catch {
        parsed = undefined;
      }
      const result = call.schema.safeParse(parsed);
      if (result.success) return result.data;
      const issues = result.success ? "" : result.error.issues.slice(0, 5).map((i) => `${i.path.join(".")}: ${i.message}`).join("; ");
      messages = [
        ...call.messages,
        { role: "assistant", content: raw.slice(0, 6000) },
        { role: "user", content: `Your JSON did not match the required schema (${issues || "invalid JSON"}). Reply again with only corrected JSON.` },
      ];
    }
    throw new ApiError(502, "generation_failed", "The AI returned an invalid response. Please try again.");
  }

  private async complete<T>(call: LlmCall<T>, messages: ChatMessage[], useSchema = true): Promise<string> {
    const body: Record<string, unknown> = {
      model: call.model,
      messages,
      temperature: call.temperature ?? 0.4,
      max_completion_tokens: call.maxTokens ?? 4000,
      response_format: useSchema
        ? { type: "json_schema", json_schema: { name: call.schemaName, schema: z.toJSONSchema(call.schema, { io: "input", unrepresentable: "any" }), strict: false } }
        : { type: "json_object" },
    };
    if (call.model.startsWith("openai/gpt-oss")) body.reasoning_effort = call.reasoningEffort ?? "low";

    let lastStatus = 0;
    for (let attempt = 0; attempt < 2; attempt++) {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), call.timeoutMs ?? 45_000);
      let res: Response;
      try {
        res = await this.fetchImpl(`${this.cfg.groqBaseUrl}/chat/completions`, {
          method: "POST",
          headers: { authorization: `Bearer ${this.cfg.groqKey}`, "content-type": "application/json" },
          body: JSON.stringify(body),
          signal: controller.signal,
        });
      } catch (e) {
        clearTimeout(timer);
        if ((e as Error)?.name === "AbortError") throw new ApiError(504, "ai_timeout", "The AI took too long to answer. Please try again.");
        if (attempt === 0) continue;
        throw new ApiError(502, "ai_unavailable", "The AI service could not be reached.");
      }
      clearTimeout(timer);
      lastStatus = res.status;
      if (res.ok) {
        const data = (await res.json()) as {
          choices?: { message?: { content?: string | null } }[];
          usage?: { prompt_tokens?: number; completion_tokens?: number };
        };
        await this.budget.record(call.model, data.usage?.prompt_tokens ?? 0, data.usage?.completion_tokens ?? 0);
        return data.choices?.[0]?.message?.content ?? "";
      }
      const errText = await res.text().catch(() => "");
      // Some models don't support json_schema response format: retry once in plain JSON mode.
      if (res.status === 400 && useSchema && /response_format|json_schema/i.test(errText)) {
        return this.complete(call, messages, false);
      }
      if ((res.status === 429 || res.status >= 500) && attempt === 0) {
        await sleep(res.status === 429 ? 1500 : 500);
        continue;
      }
      break;
    }
    if (lastStatus === 429) throw new ApiError(503, "ai_unavailable", "The AI service is busy right now. Please try again in a minute.", 60);
    throw new ApiError(502, "ai_unavailable", "The AI service is temporarily unavailable.");
  }
}

function stripFences(s: string): string {
  const t = s.trim();
  const m = /^```(?:json)?\s*([\s\S]*?)\s*```$/.exec(t);
  return m ? m[1]! : t;
}

function sleep(ms: number) {
  return new Promise((r) => setTimeout(r, ms));
}
