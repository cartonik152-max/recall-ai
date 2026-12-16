# Backend setup

The backend is one Web-standard `fetch` handler (`backend/src/index.ts`). It holds every provider key; the Android app only knows the backend URL.

## Endpoints (all JSON, all require header `x-install-id: <uuid>`, except health)

| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/health` | Liveness + which services are configured |
| GET | `/v1/account` | Verified plan, limits and today's usage |
| POST | `/v1/quiz` | Generate a verified quiz |
| POST | `/v1/flashcards` | Generate verified flashcards |
| POST | `/v1/panic` | Generate a Panic Mode revision sheet + one final question |
| POST | `/v1/grade` | Semantic grading of a short answer |
| POST | `/v1/teacher` | AI Teacher reply (text / voice / video modes) |
| POST | `/v1/report` | Re-check a reported question; returns a correction if confirmed |
| POST | `/v1/video/session` | Ultra: short-lived Simli session token + ICE servers |

Optional header `x-purchase-token` carries the Google Play subscription token; the server verifies it itself.

## Accounts

`POST /v1/account/delete` with `{"confirm": true}` deletes every usage counter kept for the signed-in account and the app install (the app calls it from Settings → Account → Delete account, before deleting the Firebase account). Tokens are verified with Google's public keys (RS256, audience = project ID, issuer `https://securetoken.google.com/<project>`, not expired).

## Configuration

| Variable | Secret? | Meaning |
|---|---|---|
| `GROQ_API_KEY` | yes | Groq API key (OpenAI-compatible endpoint) |
| `GENERATION_MODEL` / `VERIFIER_MODEL` / `FAST_MODEL` | no | Defaults `openai/gpt-oss-120b`, `openai/gpt-oss-20b`, `openai/gpt-oss-20b`. A verifier from a different model family is preferable when available. |
| `MODERATION_MODEL` | no | Optional classifier for teacher messages (keyword crisis screen always runs) |
| `PRICE_GENERATION` / `PRICE_VERIFIER` / `PRICE_FAST` | no | `"input,output"` USD per 1M tokens, used by the budget guard. Defaults are deliberately higher than observed list prices. |
| `DAILY_BUDGET_USD` | no | Global daily spend ceiling (default 5). AI pauses with a friendly message when reached. |
| `SIMLI_API_KEY` | yes | Simli key (Ultra video) |
| `SIMLI_FACES` | yes | `stem:<Anna faceId>,humanities:<Sarah faceId>,default:<Anna faceId>` |
| `GOOGLE_TTS_SERVICE_ACCOUNT_JSON` | no (secret) | Preferred way to sign in to Google Text-to-Speech (Chirp 3: HD voices): the JSON key of a service account in the Google Cloud project where the Text-to-Speech API is enabled and billing is on. Set it from the file: `Get-Content key.json -Raw \| npx.cmd wrangler secret put GOOGLE_TTS_SERVICE_ACCOUNT_JSON`, then delete the downloaded file. |
| `GOOGLE_API_KEY` | no (secret) | Alternative to the service account (some projects refuse API keys for this API with HTTP 401): Google Cloud Text-to-Speech, Chirp 3: HD (`pl-PL-Chirp3-HD-Kore` / `-Leda`). Restrict the key to the Cloud Text-to-Speech API. Billing must be enabled on the Google Cloud project; Google includes a free monthly allowance and `TTS_MONTHLY_CHAR_BUDGET` keeps the whole app under it by default. |
| `TTS_MONTHLY_CHAR_BUDGET` | no (var) | Characters spoken per calendar month across all users. Default 900000 (just under Google's free Chirp 3: HD allowance at the time of writing; check the pricing page). Past it the app uses the phone's voice until next month. |
| `AZURE_SPEECH_KEY` | no (secret) | Fallback natural voices when no Google key is set (Azure Speech, prebuilt neural voices) for Pro/Ultra and the free video lesson. Without it the app uses the phone's voice. Caps: Pro 60k / Ultra 150k characters per user per month, plus `TTS_DAILY_CHAR_BUDGET` (default 60000) across everyone per day. Use the paid S0 tier before selling (F0 output isn't for commercial use). |
| `AZURE_SPEECH_REGION` | no (var) | `westeurope` (in wrangler.toml). |
| `GEMINI_API_KEY` | **never** | Gemini API terms forbid apps likely used by under-18s; removed. |
| `TESTER_IDS` | no (secret) | Comma-separated app IDs (Settings → bottom, tap to copy), account e-mails or Firebase account IDs that get Ultra free for testing. The daily AI budget still applies. |
| `FIREBASE_PROJECT_ID` | no (var) | Your Firebase project ID (not a secret). When set, the server checks the app's sign-in token (`Authorization: Bearer`) and counts usage per account. |
| `REQUIRE_SIGN_IN` | no (var) | `true` = refuse AI requests without a valid sign-in. Turn on only when every app version in use has sign-in. |
| `VIDEO_TRIAL_DAILY_CAP` | no | `0` = free 5-minute video lesson **off** (default; Simli minutes cost money). Set e.g. `20` to turn it on, and build the app with `-Precall.videoTrial=true`. Each install gets one; max 3 per network per 30 days. |
| `PLAY_PACKAGE_NAME` | no | `app.recallai.study` (the applicationId; the Kotlin namespace stays com.recallai.app) |
| `PLAY_SERVICE_ACCOUNT_JSON` | yes | Service account with Play Console "View financial data" access |
| `ENVIRONMENT` | no | `production` (default) or `development` |
| `DEV_PLAN_OVERRIDE` | no | Development only: treat every caller as FREE/PRO/ULTRA. Ignored in production. |
| `RECALL_KV` | binding | Cloudflare KV namespace for counters, cache and reports |

## Run locally

```bash
cd backend
npm ci
npm test            # 18 tests, fake upstream, no network
GROQ_API_KEY=gsk_... ENVIRONMENT=development npm run dev
curl localhost:8787/v1/health
```
Android emulator: `recall.apiBaseUrl=http://10.0.2.2:8787` in `android/local.properties` (debug builds allow cleartext only to 10.0.2.2/localhost).

## Deploy to Cloudflare Workers

```bash
cd backend
npx wrangler login
npx wrangler kv namespace create RECALL_KV      # paste id into wrangler.toml
npx wrangler secret put GROQ_API_KEY
npx wrangler secret put SIMLI_API_KEY            # optional
npx wrangler secret put SIMLI_FACES              # optional
npx wrangler secret put PLAY_SERVICE_ACCOUNT_JSON
npx wrangler deploy
```
Then set the repository variable `RECALL_API_BASE_URL` (https) so CI/release builds point to it.

## Security notes
- Keys never leave the server; the app has no secrets.
- Body size limit 200 kB; strict input schemas; per-IP and per-install rate limits; per-plan daily quotas; global budget guard; 20–60 s model timeouts with one retry; friendly error codes only (no stack traces to clients).
- Generic content is cached only when the request contains no student material and no personal weaknesses.
- Reports are stored without any user identifier for 90 days.
- Recommended before launch: Play Integrity attestation, Durable Object counters, log redaction review.
