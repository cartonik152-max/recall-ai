import type { FetchLike } from "../src/llm.ts";

export const INSTALL = "123e4567-e89b-42d3-a456-426614174000";

type Handler = (userContent: unknown, body: Record<string, unknown>) => unknown;

/** Fake Groq + Simli. Routes chat completions by the requested schema name. Records every call. */
export function fakeUpstream(handlers: Record<string, Handler | unknown[]>) {
  const calls: { url: string; schema?: string; body?: Record<string, unknown>; headers?: Record<string, string> }[] = [];
  const counters: Record<string, number> = {};
  const fetchImpl: FetchLike = async (url, init) => {
    const headers = Object.fromEntries(new Headers(init?.headers).entries());
    if (url.endsWith("/chat/completions")) {
      const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
      const rf = body.response_format as { json_schema?: { name?: string } };
      const schema = rf.json_schema?.name ?? "json";
      calls.push({ url, schema, body, headers });
      const h = handlers[schema];
      if (h === undefined) throw new Error(`no handler for ${schema}`);
      let out: unknown;
      if (Array.isArray(h)) {
        const n = counters[schema] ?? 0;
        counters[schema] = n + 1;
        out = h[Math.min(n, h.length - 1)];
      } else {
        const msgs = body.messages as { role: string; content: string }[];
        const user = msgs.filter((m) => m.role === "user").at(-1)?.content ?? "";
        let parsed: unknown = user;
        try { parsed = JSON.parse(user); } catch { /* plain text */ }
        out = (h as Handler)(parsed, body);
      }
      const content = typeof out === "string" ? out : JSON.stringify(out);
      return new Response(JSON.stringify({ choices: [{ message: { content } }], usage: { prompt_tokens: 1000, completion_tokens: 500 } }), { status: 200 });
    }
    if (url.includes("tts.speech.microsoft.com")) {
      calls.push({ url, headers, body: undefined });
      return new Response(new Uint8Array([0, 0, 16, 0, 32, 0]), { status: 200 });
    }
    if (url.startsWith("https://texttospeech.googleapis.com/")) {
      const body = JSON.parse(String(init?.body ?? "{}"));
      calls.push({ url, headers, body });
      // A real LINEAR16 reply: 44-byte WAV header + PCM samples.
      const pcm = [0, 0, 16, 0, 32, 0];
      const wav = new Uint8Array(44 + pcm.length);
      wav.set([..."RIFF"].map((c) => c.charCodeAt(0)), 0);
      wav.set([..."WAVEfmt "].map((c) => c.charCodeAt(0)), 8);
      wav.set([16, 0, 0, 0], 16);
      wav.set([..."data"].map((c) => c.charCodeAt(0)), 36);
      wav.set([pcm.length, 0, 0, 0], 40);
      wav.set(pcm, 44);
      return new Response(JSON.stringify({ audioContent: btoa(String.fromCharCode(...wav)) }));
    }
    if (url === "https://oauth2.googleapis.com/token") {
      calls.push({ url, headers, body: undefined });
      return new Response(JSON.stringify({ access_token: "ya29.test", expires_in: 3600 }));
    }
    calls.push({ url, headers, body: init?.body ? JSON.parse(String(init.body)) : undefined });
    if (url.endsWith("/compose/token")) return new Response(JSON.stringify({ session_token: "tok_123", warnings: [] }));
    if (url.endsWith("/compose/ice")) return new Response(JSON.stringify([{ urls: ["turn:example"] }]));
    return new Response("not found", { status: 404 });
  };
  return { fetchImpl, calls };
}

export function req(path: string, body?: unknown, headers: Record<string, string> = {}) {
  return new Request(`https://api.test${path}`, {
    method: body === undefined ? "GET" : "POST",
    headers: { "content-type": "application/json", "x-install-id": INSTALL, ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

export const baseEnv = { GROQ_API_KEY: "test-key", ENVIRONMENT: "development" };

export function mcq(prompt: string, options: string[], correctIndex: number, concept = "gravitational force") {
  return {
    type: "multiple_choice", prompt, options, correctIndex, answer: options[correctIndex],
    acceptableAnswers: [], numericAnswer: null, tolerance: null, calculation: null,
    explanation: "Because physics.", concept, sourceQuote: null,
  };
}

export function numeric(prompt: string, answer: number, calculation: string) {
  return {
    type: "short_answer", prompt, options: [], correctIndex: -1, answer: String(answer),
    acceptableAnswers: [], numericAnswer: answer, tolerance: null, calculation,
    explanation: "Multiply.", concept: "weight", sourceQuote: null,
  };
}

/** Verifier that marks every question ok except prompts containing a marker. */
export function verifierMarking(badMarker = "WRONG") {
  return (u: unknown) => {
    const qs = (u as { questions: { index: number; prompt: string }[] }).questions;
    return { verdicts: qs.map((q) => ({ index: q.index, status: q.prompt.includes(badMarker) ? "wrong_answer" : "ok", reason: "" })) };
  };
}

export function okStatements(u: unknown) {
  const st = (u as { statements: { index: number; text: string }[] }).statements;
  return { verdicts: st.map((s) => ({ index: s.index, status: s.text.includes("FALSE") ? "incorrect" : "ok", reason: "" })) };
}
