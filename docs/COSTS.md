# Costs and usage allowances (provisional)

**Nothing in this file is a financial projection.** It explains how quotas were set and what must be measured before launch.

## Prices
- Groq GPT-OSS models: searches on 2026-12-14 found **conflicting third-party reports** of current prices, including a reported change effective 1 December 2026. Verify on Groq's own pricing page and in your billing dashboard before launch.
- The budget guard therefore uses deliberately pessimistic defaults: 120B `$0.40 in / $0.80 out` and 20B `$0.20 / $0.40` per 1M tokens (override with `PRICE_*`).
- Simli: per-minute price not verified. Video quotas must be set from the real price.
- Simli price (simli.com/pricing, checked 2026-12-15): Free = 50 min/month and 1 concurrent session; Hobby $10/month = 1,000 min; Pro $49/month = 5,500 min. The free plan cannot carry Ultra's 300 min/user/month or more than one call at a time — upgrade Simli before selling Ultra.
- Free video lesson: built but OFF (`VIDEO_TRIAL_DAILY_CAP=0`, app flag `recall.videoTrial`). Each lesson uses 5 Simli minutes, so Simli Free covers only ~10 a month (and they would block Ultra users' minutes).
- Cloudflare KV free plan: 1,000 writes/day (≈ 200–250 AI requests/day). Over that, counting falls back to memory (fail-soft) — nothing is billed. Workers Paid ($5/month) raises it to 1M writes/month.
- On-device speech recognition, text-to-speech and OCR have no per-use cost to Recall.

## Rough per-action estimate (using the pessimistic prices — to be replaced by measured token counts)
| Action | Tokens (est.) | Cost (est.) |
|---|---|---|
| 10-question quiz incl. verification pass | ~2.5k in + 6k out (gen) + ~3k in + 2k out (verify) | ≈ $0.007 |
| 15 flashcards incl. verification | ~1.5k in + 3k out + ~2k in + 1k out | ≈ $0.004 |
| Panic Mode sheet incl. verification | ~1.5k in + 3k out + ~3k in + 1.5k out | ≈ $0.004 |
| Teacher message | ~1.5k in + 0.5k out | ≈ $0.001 |
| Short-answer semantic grade | ~0.4k in + 0.2k out | < $0.0002 |

The backend records actual token usage per call (`Budget.record`). Log it for a few weeks of beta, then recompute.

## Current allowances (`core/.../Entitlements.kt` and `backend/src/entitlements.ts` — keep in sync)
| Per day unless noted | Free | Pro | Ultra |
|---|---|---|---|
| Quiz generations | 5 | 40 | 80 |
| Flashcard generations | 5 | 40 | 80 |
| Teacher messages | 25 | 200 | 400 |
| Panic sessions | 5 | 30 | 60 |
| Video minutes / month | 0 | 0 | 300 (provisional — depends on Simli price) |

A Free user at every daily maximum costs roughly $0.08/day at the pessimistic prices; most users won't hit limits. Re-derive Pro/Ultra limits so that a heavy user stays well below the net subscription revenue after Google's fee and VAT. Do not advertise "unlimited".

## Natural teacher voice (Azure Speech)
- Price: roughly $15 per 1M characters for prebuilt neural voices (to confirm in the Azure calculator); F0 includes 0.5M characters/month free (testing only).
- A 100-character sentence ≈ $0.0015; a typical 300-character teacher reply ≈ $0.0045.
- Caps: Pro 60k, Ultra 150k characters per user per month (max ≈ $0.90 / $2.25 per user), `TTS_DAILY_CHAR_BUDGET` 60k characters/day across all users (max ≈ $0.90/day). Over a cap the app uses the phone's voice.
