import type { Store } from "./limits.ts";
import { sha256Hex } from "./http.ts";

/**
 * Cache for GENERIC content only (e.g. "10 medium photosynthesis questions, high school, English").
 * Requests that include the student's own material or personal weaknesses are never cached, so
 * private material can never be served to someone else.
 */
export class GenericCache {
  constructor(private store: Store, private ttlSeconds = 7 * 86400) {}

  static isCacheable(req: { material?: string; focusConcepts?: string[]; avoidPrompts?: string[] }) {
    return !req.material && (req.focusConcepts?.length ?? 0) === 0 && (req.avoidPrompts?.length ?? 0) === 0;
  }

  async key(kind: string, parts: Record<string, unknown>) {
    const canonical = JSON.stringify(Object.keys(parts).sort().map((k) => [k, typeof parts[k] === "string" ? (parts[k] as string).trim().toLowerCase() : parts[k]]));
    return `cache:${kind}:${await sha256Hex(canonical)}`;
  }

  async get<T>(key: string): Promise<T | null> {
    const raw = await this.store.get(key);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as T;
    } catch {
      return null;
    }
  }

  async put(key: string, value: unknown) {
    await this.store.put(key, JSON.stringify(value), this.ttlSeconds);
  }
}
