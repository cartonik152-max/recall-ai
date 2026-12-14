import type { Config } from "./env.ts";
import type { FetchLike } from "./llm.ts";
import type { Store } from "./limits.ts";
import { sha256Hex } from "./http.ts";

export type Plan = "FREE" | "PRO" | "ULTRA";

/** Must match core/billing/Entitlements.kt in the app. Provisional until costs are verified. */
export const QUOTAS: Record<Plan, {
  quiz: number; flashcards: number; teacher: number; panic: number; videoMinutesPerMonth: number; personalizationDepth: number;
  voice: boolean; photoPdf: boolean; video: boolean;
}> = {
  FREE: { quiz: 5, flashcards: 5, teacher: 25, panic: 5, videoMinutesPerMonth: 0, personalizationDepth: 3, voice: false, photoPdf: false, video: false },
  PRO: { quiz: 40, flashcards: 40, teacher: 200, panic: 30, videoMinutesPerMonth: 0, personalizationDepth: 10, voice: true, photoPdf: true, video: false },
  ULTRA: { quiz: 80, flashcards: 80, teacher: 400, panic: 60, videoMinutesPerMonth: 300, personalizationDepth: 10, voice: true, photoPdf: true, video: true },
};

export const PRODUCT_PLAN: Record<string, Plan> = { recall_pro: "PRO", recall_ultra: "ULTRA" };

/**
 * Resolves the caller's plan. The app's claim is never trusted on its own: the purchase token is
 * verified with the Google Play Developer API (subscriptionsv2). Without Play credentials configured
 * every caller is treated as FREE (a development override exists outside production only).
 */
export class EntitlementService {
  private accessToken: { value: string; exp: number } | null = null;

  constructor(private cfg: Config, private store: Store, private fetchImpl: FetchLike = (i, init) => fetch(i, init), private now: () => number = Date.now) {}

  async planFor(purchaseToken: string | null): Promise<Plan> {
    if (this.cfg.devPlanOverride && this.cfg.devPlanOverride in QUOTAS) return this.cfg.devPlanOverride as Plan;
    if (!purchaseToken || !this.cfg.playPackage || !this.cfg.playServiceAccount) return "FREE";
    if (purchaseToken.length > 2000) return "FREE";
    const cacheKey = `plan:${await sha256Hex(purchaseToken)}`;
    const cached = await this.store.get(cacheKey);
    if (cached && cached in QUOTAS) return cached as Plan;
    let plan: Plan = "FREE";
    try {
      plan = await this.verifyWithPlay(purchaseToken);
    } catch (e) {
      console.warn("play verification failed", (e as Error).message);
      return "FREE"; // fail closed, but don't cache failures
    }
    await this.store.put(cacheKey, plan, 600);
    return plan;
  }

  private async verifyWithPlay(token: string): Promise<Plan> {
    const access = await this.googleAccessToken();
    const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(this.cfg.playPackage!)}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`;
    const res = await this.fetchImpl(url, { headers: { authorization: `Bearer ${access}` } });
    if (res.status === 404 || res.status === 410) return "FREE";
    if (!res.ok) throw new Error(`play api ${res.status}`);
    const data = (await res.json()) as { subscriptionState?: string; lineItems?: { productId?: string; expiryTime?: string }[] };
    const activeStates = new Set(["SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD"]);
    if (!activeStates.has(data.subscriptionState ?? "")) return "FREE";
    let best: Plan = "FREE";
    for (const li of data.lineItems ?? []) {
      const p = PRODUCT_PLAN[li.productId ?? ""];
      const notExpired = !li.expiryTime || Date.parse(li.expiryTime) > this.now();
      if (p && notExpired && (best === "FREE" || p === "ULTRA")) best = p;
    }
    return best;
  }

  private async googleAccessToken(): Promise<string> {
    if (this.accessToken && this.accessToken.exp > this.now() + 60_000) return this.accessToken.value;
    const sa = JSON.parse(this.cfg.playServiceAccount!) as { client_email: string; private_key: string };
    const iat = Math.floor(this.now() / 1000);
    const enc = (o: unknown) => b64url(new TextEncoder().encode(JSON.stringify(o)));
    const unsigned = `${enc({ alg: "RS256", typ: "JWT" })}.${enc({
      iss: sa.client_email, scope: "https://www.googleapis.com/auth/androidpublisher",
      aud: "https://oauth2.googleapis.com/token", iat, exp: iat + 3600,
    })}`;
    const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
    const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
    const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
    const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned)));
    const res = await this.fetchImpl("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${b64url(sig)}` }).toString(),
    });
    if (!res.ok) throw new Error(`oauth ${res.status}`);
    const data = (await res.json()) as { access_token: string; expires_in: number };
    this.accessToken = { value: data.access_token, exp: this.now() + data.expires_in * 1000 };
    return data.access_token;
  }
}

function b64url(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
