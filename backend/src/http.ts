/** Error codes the app maps to friendly, translated messages. Never leak internals to users. */
export type ErrorCode =
  | "bad_request"
  | "auth_invalid"
  | "auth_required"
  | "auth_unavailable"
  | "not_found"
  | "rate_limited"
  | "quota_exceeded"
  | "plan_required"
  | "budget_exhausted"
  | "ai_unavailable"
  | "ai_timeout"
  | "not_configured"
  | "content_blocked"
  | "generation_failed"
  | "internal";

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: ErrorCode,
    message: string,
    public retryAfterSeconds?: number,
  ) {
    super(message);
  }
}

export function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });
}

export function errorResponse(e: unknown): Response {
  if (e instanceof ApiError) {
    const headers: Record<string, string> = {};
    if (e.retryAfterSeconds) headers["retry-after"] = String(e.retryAfterSeconds);
    return json({ error: { code: e.code, message: e.message, retryAfterSeconds: e.retryAfterSeconds ?? null } }, e.status, headers);
  }
  console.error("unhandled", e instanceof Error ? e.stack : e);
  return json({ error: { code: "internal", message: "Something went wrong. Please try again.", retryAfterSeconds: null } }, 500);
}

export const MAX_BODY_BYTES = 200_000;

export async function readJson(req: Request): Promise<unknown> {
  const len = Number(req.headers.get("content-length") ?? "0");
  if (len > MAX_BODY_BYTES) throw new ApiError(413, "bad_request", "Request is too large.");
  const text = await req.text();
  if (text.length > MAX_BODY_BYTES) throw new ApiError(413, "bad_request", "Request is too large.");
  try {
    return JSON.parse(text);
  } catch {
    throw new ApiError(400, "bad_request", "Request body must be JSON.");
  }
}

export async function sha256Hex(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
