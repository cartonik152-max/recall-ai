import type { FetchLike } from "./llm.ts";

/** Short-lived Google OAuth access tokens from a service-account key (JWT bearer flow), cached per isolate. */
const cache = new Map<string, { value: string; exp: number }>();

export async function googleAccessToken(saJson: string, scope: string, fetchImpl: FetchLike, now: number): Promise<string> {
  const sa = JSON.parse(saJson) as { client_email?: string; private_key?: string };
  if (!sa.client_email || !sa.private_key) throw new Error("service account JSON is missing client_email or private_key");
  const id = `${sa.client_email}|${scope}`;
  const hit = cache.get(id);
  if (hit && hit.exp > now + 60_000) return hit.value;
  const iat = Math.floor(now / 1000);
  const enc = (o: unknown) => b64url(new TextEncoder().encode(JSON.stringify(o)));
  const unsigned = `${enc({ alg: "RS256", typ: "JWT" })}.${enc({ iss: sa.client_email, scope, aud: "https://oauth2.googleapis.com/token", iat, exp: iat + 3600 })}`;
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
  const res = await fetchImpl("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${b64url(sig)}` }).toString(),
  });
  if (!res.ok) throw new Error(`google oauth ${res.status} ${(await res.text().catch(() => "")).slice(0, 200)}`);
  const data = (await res.json()) as { access_token: string; expires_in: number };
  cache.set(id, { value: data.access_token, exp: now + data.expires_in * 1000 });
  return data.access_token;
}

function b64url(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
