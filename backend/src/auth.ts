import { ApiError } from "./http.ts";
import type { FetchLike } from "./llm.ts";

/**
 * Verifies Firebase Authentication ID tokens (RS256 JWTs signed by Google) with WebCrypto, no SDK.
 * Rules from Firebase's "verify ID tokens using a third-party JWT library" guide:
 * alg RS256, kid from Google's securetoken keys, aud = project id, iss = https://securetoken.google.com/<project>,
 * exp in the future, iat and auth_time in the past, non-empty sub.
 */
export interface FirebaseUser {
  uid: string;
  email: string | null;
}

const JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

interface Jwk extends JsonWebKey { kid?: string }
let keyCache: { keys: Map<string, CryptoKey>; until: number } | null = null;

function b64urlBytes(s: string): Uint8Array<ArrayBuffer> {
  const pad = s.length % 4 === 0 ? "" : "=".repeat(4 - (s.length % 4));
  const bin = atob(s.replace(/-/g, "+").replace(/_/g, "/") + pad);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function b64urlJson(s: string): Record<string, unknown> {
  return JSON.parse(new TextDecoder().decode(b64urlBytes(s))) as Record<string, unknown>;
}

async function googleKeys(fetchImpl: FetchLike, now: number): Promise<Map<string, CryptoKey>> {
  if (keyCache && keyCache.until > now) return keyCache.keys;
  const res = await fetchImpl(JWKS_URL, { method: "GET" });
  if (!res.ok) throw new ApiError(503, "auth_unavailable", "Sign-in check is unavailable right now. Try again soon.");
  const body = (await res.json()) as { keys?: Jwk[] };
  const keys = new Map<string, CryptoKey>();
  for (const jwk of body.keys ?? []) {
    if (!jwk.kid) continue;
    keys.set(jwk.kid, await crypto.subtle.importKey("jwk", { ...jwk, alg: "RS256", ext: true }, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]));
  }
  const maxAge = Number(/max-age=(\d+)/.exec(res.headers.get("cache-control") ?? "")?.[1] ?? "3600");
  keyCache = { keys, until: now + Math.min(maxAge, 6 * 3600) * 1000 };
  return keys;
}

/** For tests: forget cached Google keys. */
export function resetAuthKeyCache() {
  keyCache = null;
}

const invalid = () => new ApiError(401, "auth_invalid", "Your sign-in has expired. Please sign in again.");

export async function verifyFirebaseToken(token: string, projectId: string, fetchImpl: FetchLike, now: number): Promise<FirebaseUser> {
  const parts = token.split(".");
  if (parts.length !== 3) throw invalid();
  let header: Record<string, unknown>;
  let payload: Record<string, unknown>;
  try {
    header = b64urlJson(parts[0]!);
    payload = b64urlJson(parts[1]!);
  } catch {
    throw invalid();
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string") throw invalid();
  const keys = await googleKeys(fetchImpl, now);
  let key = keys.get(header.kid);
  if (!key) {
    // Google rotates keys; refetch once before failing.
    keyCache = null;
    key = (await googleKeys(fetchImpl, now)).get(header.kid);
  }
  if (!key) throw invalid();
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64urlBytes(parts[2]!), new TextEncoder().encode(`${parts[0]}.${parts[1]}`));
  if (!ok) throw invalid();
  const sec = Math.floor(now / 1000);
  const skew = 60;
  if (payload.aud !== projectId || payload.iss !== `https://securetoken.google.com/${projectId}`) throw invalid();
  if (typeof payload.exp !== "number" || payload.exp + skew < sec) throw invalid();
  if (typeof payload.iat !== "number" || payload.iat - skew > sec) throw invalid();
  if (typeof payload.auth_time === "number" && payload.auth_time - skew > sec) throw invalid();
  if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) throw invalid();
  return { uid: payload.sub, email: typeof payload.email === "string" ? payload.email.toLowerCase() : null };
}
