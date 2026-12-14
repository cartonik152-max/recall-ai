/**
 * Local development server on Node 22+:
 *   GROQ_API_KEY=... ENVIRONMENT=development npm run dev
 * Then set recall.apiBaseUrl=http://10.0.2.2:8787 in android/local.properties for the emulator.
 * For production, deploy src/index.ts to Cloudflare Workers (see docs/BACKEND.md).
 */
import { createServer } from "node:http";
import { handle } from "./index.ts";
import type { Env } from "./env.ts";

const port = Number(process.env.PORT ?? 8787);
const env = process.env as unknown as Env;

createServer(async (req, res) => {
  const chunks: Buffer[] = [];
  for await (const c of req) chunks.push(c as Buffer);
  const headers = new Headers();
  for (const [k, v] of Object.entries(req.headers)) if (typeof v === "string") headers.set(k, v);
  headers.set("x-forwarded-for", req.socket.remoteAddress ?? "local");
  const request = new Request(`http://localhost:${port}${req.url}`, {
    method: req.method,
    headers,
    body: req.method === "GET" || req.method === "HEAD" ? undefined : Buffer.concat(chunks),
  });
  const response = await handle(request, env);
  res.writeHead(response.status, Object.fromEntries(response.headers));
  res.end(Buffer.from(await response.arrayBuffer()));
}).listen(port, () => console.log(`Recall AI backend on http://localhost:${port}`));
