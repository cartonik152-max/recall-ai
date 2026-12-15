import type { Config, KVNamespaceLike } from "./env.ts";
import { ApiError } from "./http.ts";

/**
 * Small key-value store abstraction. MemoryStore is for local dev/tests and single instances.
 * KvStore uses Cloudflare KV; KV is eventually consistent, so counters there are approximate —
 * for strict production quotas move counters to a Durable Object or a database (see docs).
 */
export interface Store {
  get(key: string): Promise<string | null>;
  put(key: string, value: string, ttlSeconds: number): Promise<void>;
  delete(key: string): Promise<void>;
}

export class MemoryStore implements Store {
  private map = new Map<string, { v: string; exp: number }>();
  constructor(private now: () => number = Date.now) {}
  async get(key: string) {
    const e = this.map.get(key);
    if (!e) return null;
    if (e.exp < this.now()) {
      this.map.delete(key);
      return null;
    }
    return e.v;
  }
  async delete(key: string) {
    this.map.delete(key);
  }
  async put(key: string, value: string, ttlSeconds: number) {
    if (this.map.size > 50_000) this.map.clear(); // crude memory guard for long-lived dev servers
    this.map.set(key, { v: value, exp: this.now() + ttlSeconds * 1000 });
  }
}

/**
 * Cloudflare KV, made fail-soft: the free plan allows 1,000 writes a day and then refuses writes.
 * When KV fails we keep counting in memory, so the app keeps working, limits and the daily budget
 * still apply (per server instance), and nothing is ever billed.
 */
export class KvStore implements Store {
  private overlay = new MemoryStore();
  private overlayKeys = new Set<string>();
  constructor(private kv: KVNamespaceLike) {}
  async get(key: string) {
    if (this.overlayKeys.has(key)) return this.overlay.get(key);
    try {
      return await this.kv.get(key);
    } catch {
      return this.overlay.get(key);
    }
  }
  async delete(key: string) {
    this.overlayKeys.delete(key);
    await this.overlay.delete(key);
    try {
      if (this.kv.delete) await this.kv.delete(key);
      else await this.kv.put(key, "", { expirationTtl: 60 });
    } catch {
      // KV write limit reached: the counter still expires on its own (at most 32 days).
    }
  }
  async put(key: string, value: string, ttlSeconds: number) {
    try {
      await this.kv.put(key, value, { expirationTtl: Math.max(60, ttlSeconds) });
      if (this.overlayKeys.delete(key)) await this.overlay.put(key, value, 1);
    } catch {
      this.overlayKeys.add(key);
      await this.overlay.put(key, value, ttlSeconds);
    }
  }
}

export function dayKey(now: number) {
  return new Date(now).toISOString().slice(0, 10);
}
export function monthKey(now: number) {
  return new Date(now).toISOString().slice(0, 7);
}

/** Short-window rate limit (burst protection) per caller. */
export class RateLimiter {
  constructor(private store: Store, private now: () => number = Date.now) {}

  async hit(caller: string, limit: number, windowSeconds: number) {
    const bucket = Math.floor(this.now() / (windowSeconds * 1000));
    const key = `rl:${caller}:${bucket}`;
    const count = Number((await this.store.get(key)) ?? "0") + 1;
    await this.store.put(key, String(count), windowSeconds + 5);
    if (count > limit) {
      const retry = windowSeconds - Math.floor((this.now() / 1000) % windowSeconds);
      throw new ApiError(429, "rate_limited", "You're going a bit fast. Please wait a moment.", retry);
    }
  }
}

/** Per-plan usage quotas (daily or monthly). */
export class Quotas {
  constructor(private store: Store, private now: () => number = Date.now) {}

  private key(caller: string, feature: string, period: "day" | "month") {
    return `q:${feature}:${caller}:${period === "day" ? dayKey(this.now()) : monthKey(this.now())}`;
  }

  /** Removes this caller's current counters (account deletion). */
  async forget(caller: string, features: string[]) {
    for (const f of features) {
      await this.store.delete(this.key(caller, f, "day"));
      await this.store.delete(this.key(caller, f, "month"));
    }
  }

  async used(caller: string, feature: string, period: "day" | "month" = "day") {
    return Number((await this.store.get(this.key(caller, feature, period))) ?? "0");
  }

  /** Throws when the allowance is used up; otherwise consumes [amount]. */
  async consume(caller: string, feature: string, limit: number, amount = 1, period: "day" | "month" = "day") {
    if (limit <= 0) throw new ApiError(403, "plan_required", "This feature isn't included in your plan.");
    const used = await this.used(caller, feature, period);
    if (used + amount > limit) {
      throw new ApiError(429, "quota_exceeded", period === "day"
        ? "You've reached today's limit for this feature. It resets tomorrow."
        : "You've reached this month's limit for this feature.");
    }
    await this.store.put(this.key(caller, feature, period), String(used + amount), period === "day" ? 2 * 86400 : 32 * 86400);
    return limit - used - amount;
  }

  /** Gives an allowance back when generation failed through no fault of the student. */
  async refund(caller: string, feature: string, amount = 1, period: "day" | "month" = "day") {
    const used = await this.used(caller, feature, period);
    await this.store.put(this.key(caller, feature, period), String(Math.max(0, used - amount)), period === "day" ? 2 * 86400 : 32 * 86400);
  }
}

/** Global spending cap: estimates cost from token usage and refuses work once the daily budget is spent. */
export class Budget {
  constructor(private cfg: Config, private store: Store, private now: () => number = Date.now) {}

  private key() {
    return `budget:${dayKey(this.now())}`;
  }

  async spentUsd() {
    return Number((await this.store.get(this.key())) ?? "0");
  }

  async assertAvailable() {
    if ((await this.spentUsd()) >= this.cfg.dailyBudgetUsd) {
      throw new ApiError(503, "budget_exhausted", "AI features are paused for today. Saved materials still work offline.", 3600);
    }
  }

  costUsd(model: string, inputTokens: number, outputTokens: number) {
    const p = this.cfg.prices[model] ?? { input: 1, output: 2 }; // unknown model: assume expensive
    return (inputTokens * p.input + outputTokens * p.output) / 1_000_000;
  }

  async record(model: string, inputTokens: number, outputTokens: number) {
    const spent = (await this.spentUsd()) + this.costUsd(model, inputTokens, outputTokens);
    await this.store.put(this.key(), spent.toFixed(6), 2 * 86400);
  }
}
