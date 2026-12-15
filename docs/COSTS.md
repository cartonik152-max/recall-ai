# Costs and usage allowances (provisional)

**Nothing in this file is a financial projection.** It explains how quotas were set and what must be measured before launch.

## Prices
- Groq GPT-OSS models: searches on 2026-12-14 found **conflicting third-party reports** of current prices, including a reported change effective 1 December 2026. Verify on Groq's own pricing page and in your billing dashboard before launch.
- The budget guard therefore uses deliberately pessimistic defaults: 120B `$0.40 in / $0.80 out` and 20B `$0.20 / $0.40` per 1M tokens (override with `PRICE_*`).
- Simli: per-minute price not verified. Video quotas must be set from the real price.
- Free video lesson: every new install can use 5 Simli minutes once. Worst case per day = `VIDEO_TRIAL_DAILY_CAP` (default 50) × 5 min = 250 Simli minutes. Lower the cap if that is too much for the real price.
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
