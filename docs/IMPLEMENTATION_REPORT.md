# Recall AI — Implementation report

Date: 2026-12-14 · App version 0.1.0 · Terms version 2026-12-14

This report separates four things on purpose: **what is implemented**, **what was actually tested**, **what depends on external credentials**, and **what is incomplete or must be resolved before a commercial release**. Nothing here is marked as working unless it was run.

---

## 1. Verification status at a glance

| Area | Implemented | Tested here | Notes |
|---|---|---|---|
| Core learning engine (`android/core`) | ✅ | ✅ **22/22 JVM tests pass** (locally and in GitHub Actions via Gradle) | Grading, SRS, weaknesses, progress, entitlements, ad rules, validator, math checker, JSON |
| Backend (`backend/`) | ✅ | ✅ **18/18 tests pass**, `tsc --noEmit` clean (locally and in GitHub Actions) | AI provider calls are tested against a fake upstream, not the real Groq/Simli APIs |
| Android app module (`android/app`) | ✅ | ✅ **Compiles in GitHub Actions; debug APK built (~31 MB); app unit tests pass; Android lint: 0 errors** (26 warnings, mostly newer library versions available and plural-form suggestions) | Build fixes so far: CI SDK setup, one shadowed variable, one API-27 theme attribute, a quiz transition bug found by lint, untranslatable app name. |
| Audio conversion for video avatar | ✅ | ✅ 2/2 tests pass | `Pcm.kt` is pure Kotlin |
| EN/PL resources | ✅ | ✅ script check | 306 strings + 4 plurals referenced, all defined in both languages |
| Screens on real devices / tablets | ✅ written | ❌ **not visually inspected** | Needs a successful build, then emulator screenshots at phone and tablet sizes |

**Do not treat this as finished.** The APK now builds, but nobody has launched it yet. The brief requires running the app and inspecting every screen at phone and tablet sizes; that is the next step.

## 2. What is implemented

### Four learning features
- **Quizzes** — topic, subject, difficulty, 5–20 questions, education level, multiple-choice and/or short-answer, Learn mode (instant feedback) or Exam mode (results at the end), optional material (pasted text free; photo/PDF read on-device for Pro). One question per screen, report button on every question, resumable attempts.
  Results: score ring, correct/to-review counts, honest notes when fewer questions passed verification, weak spots, **Practice weak spots** (new, different questions on missed concepts; previous prompts are sent as `avoidPrompts`), **Retry mistakes**, **Make flashcards** from mistakes, **Ask the AI Teacher** about the weakest concept, full answer review.
- **Grading that doesn't punish wording**: multiple choice and numbers (with tolerance, decimal commas, fractions, scientific notation) are graded on the device; text is marked correct locally only on exact/reordered/typo matches and otherwise sent to a semantic grader. If that's unreachable the student self-grades. Text is **never** marked wrong locally.
- **Flashcards** — generate from topic or notes/photo/PDF, tap-to-flip 3D animation, Known / Not yet, spaced repetition (SM-2 variant), hard cards prioritised automatically, missed cards re-shown in-session (max twice), deck editing (add/edit/delete cards, rename), targeted decks from quiz mistakes. **Unlimited practice of saved decks on every plan, offline.**
- **AI Teacher** — text chat, voice (tap to talk, tap to interrupt, speed control) and Ultra live video. Three fictional subject personas (Maths, Science, Languages & humanities), clear AI disclosure on every mode, learning-memory context with a privacy switch, Socratic prompt that guides instead of handing over answers, crisis-language safeguard (EN/PL) that bypasses the model and points to trusted adults, 112 and 116 111.
- **Panic Mode** — topic, 5/10/15/30 minutes, level, optional material; concise theory, definitions, formulas, common mistakes and key facts; **exactly one** verified final question with a short correction if wrong; countdown; weak spots prioritised; saved to Library; **no ads**, no guarantee language ("can't guarantee exam results").

### Connected learning
Quiz answers write concept-level results → `WeaknessAnalyzer` (recency-weighted, recovers after 3 correct in a row) → used by targeted practice, flashcards-from-mistakes, the teacher's learner profile, Panic Mode focus, Home's "Recommended next" and Progress. The scenario from the brief (physics 6/10, gravitational-force weakness flowing into every feature) is an automated test (`WeaknessTests.connectedLearningScenario`).

### Accuracy engine (server)
Strict zod schemas for every model output with one repair retry → structural checks (option count, single correct key, answer/option mismatch, duplicate options, conflicting "all/none of the above") → duplicate and contradictory-duplicate detection → programmatic calculation check (safe evaluator, no `eval`) → grounding check (quotes must appear in the student's material) → **independent verifier pass with a second model** that solves each question without the explanation. Anything not explicitly "ok" is dropped; one bounded top-up round replaces dropped questions. Flashcards and Panic notes go through statement verification. Student reports trigger a high-effort re-check; confirmed errors are corrected in the saved quiz and affected answers are re-graded. The app re-validates every question again on the device. Accuracy is never claimed to be 100%.

### Library, Progress, Settings
- Library: search, filters, rename, delete (with confirmation), in-progress/completed/best-score status, due cards, resume, recently studied.
- Progress: time studied (per-question/per-event caps so idle screens don't inflate it), quiz accuracy, questions answered, cards mastered, 7-day chart, study streak, per-subject accuracy (shown only after 5 answers — otherwise "answer a few more"), often-missed concepts, recommended next. No predictions, no fabricated mastery.
- Settings: app language (system/English/Polski, per-app locale incl. Android ≤12 backport), default level, reduce motion (also honours the system setting), vibration, learning memory, delete all data, plan & manage subscription, terms, privacy, AI explainer, open-source licences.

### Design
White/off-white background, muted yellow and green palette exactly as specified, Fraunces (headings) + Nunito (UI) bundled locally with OFL licence files, organic background shapes and dot grid, rounded cards with soft tinted shadows, 30+ custom stroke icons drawn for this app, press-scale buttons, flip animation, score-ring + celebration burst, page transitions, haptics, reduced-motion support everywhere, one primary action per screen, studying reachable in ≤3 taps (Home → feature → Create). Tablet: content capped at 720 dp, 4-column home grid, navigation rail ≥840 dp.

### Plans, billing and ads
- Plans/quotas live in one table shared by app (`Entitlements.kt`) and server (`entitlements.ts`). All quotas are finite; nothing is "unlimited AI".
- Google Play Billing Library 8: product `recall_pro` (base plans `pro-monthly`, `pro-yearly`) and `recall_ultra` (`ultra-monthly`); prices are always shown from Google Play, never hard-coded; acknowledgement; upgrade/downgrade with proration; manage-subscription deep link. **No Ultra annual price exists anywhere.**
- The server never trusts the app's plan: it verifies the purchase token with the Play Developer API (subscriptionsv2) using a service account; without credentials everyone is Free. A debug-only plan simulator exists for screen testing.
- Ads: Google AdMob full-screen ads after a finished quiz/flashcard session (100% chance, max 4/day), never during studying/teacher/Panic, never for Pro/Ultra; EU consent (UMP), G-rated, non-personalised for minors, child-directed for under-13s (see `docs/ADS.md`). Real ads require a published, AdMob-linked Play listing; debug builds use test ads.

### Privacy and safety
No accounts; data stored locally with atomic writes; backups excluded; only an age band is stored (no birthday/name/email); random install ID for quotas; photos/PDFs OCR'd on-device; voice handled by the phone's speech services; learning memory sends concept names only and can be switched off; versioned, timestamped, unchecked-by-default terms/privacy acceptance; parental-consent step for under-16s gating AI features; offline studying always available; HTTPS-only release network config; `AD_ID` permission removed; no analytics SDKs.

## 3. What requires external credentials (not verified live)

| Integration | Needed | Status |
|---|---|---|
| Groq (text generation, verification, grading, teacher) | `GROQ_API_KEY` | Code paths tested with a fake upstream. Structured-output (`json_schema`) support per model, `reasoning_effort`, model names and prices **must be confirmed against the live API**. Fallback to JSON mode is implemented. |
| Simli (Ultra video) | `SIMLI_API_KEY`, `SIMLI_FACES` | Token/ICE endpoints taken from the official `simli-client` 3.2.0 SDK source (`/compose/token`, `/compose/ice`). **Never run against a live account or on a device.** Audio format assumption: PCM16 mono 16 kHz. |
| Google Play Billing | Play Console app, products, licence testers | Not run. Test only with licence testers / internal testing track. |
| Play purchase verification | `PLAY_PACKAGE_NAME`, `PLAY_SERVICE_ACCOUNT_JSON` | JWT/OAuth + subscriptionsv2 implemented; not run. |
| Hosting | Cloudflare account (or Node host), optional KV | Not deployed. |

## 4. Incomplete / known limitations

1. **The APK builds but has not been run** on an emulator or device yet (see §1). Library versions (AGP 8.11.1, Kotlin 2.2.0, Compose BOM 2025.06.00, Billing 8.0.0, …) compile; lint reports newer versions are available — upgrade deliberately after first device testing.
2. **No visual QA**: no screenshots at phone/tablet sizes yet. Plan: add Roborazzi screenshot tests or capture from emulators in CI once the build is green.
3. **Quota counters** on Cloudflare KV are eventually consistent (approximate). Use a Durable Object or a database for strict limits.
4. **Abuse prevention** relies on install-ID + IP rate limits. For production add **Play Integrity API** attestation; install IDs can be regenerated.
5. **Cloud sync / optional accounts are not implemented** (local-only by design for v1; Supabase was evaluated but deferred until privacy/consent questions are settled).
6. **Voice uses Android's built-in speech services** rather than Whisper/Piper. Quality and offline availability vary by device; some devices send audio to the speech provider (Google). This must be disclosed accurately (privacy policy marks it TO VERIFY).
7. **Interrupting the voice teacher** works by tapping; continuous barge-in (talking over it) is not implemented.
8. **Text extraction from PDFs uses OCR** on rendered pages (max 20 pages) rather than embedded text; slower and less exact for long text PDFs.
9. **AdMob integrated but not yet seen on a device.** Verify test ads, the EU consent form and the 4/day cap on a phone; real ads only after the Play listing is linked in AdMob.
10. **Teacher chats** are saved locally but there is no chat history screen yet.
11. Instrumented UI tests are not included; only JVM tests.

## 5. Must be resolved before commercial release

- [x] Green CI build (tests + debug APK + lint without errors).
- [ ] Run on at least: a low-end phone (Android 8/9, 2–3 GB RAM), a modern phone, a 10" tablet; screenshot every screen; fix layout/contrast/animation issues.
- [ ] Legal review of everything in `docs/LEGAL_REVIEW.md` (age thresholds, verifiable parental consent, privacy policy, terms, EU withdrawal rights, AI Act transparency, provider DPAs and age limits).
- [ ] Verify current prices, quotas, data retention, training-use and age policies for Groq and Simli; re-derive plan quotas (`docs/COSTS.md`); set `DAILY_BUDGET_USD` and per-model prices.
- [ ] Create Play Console products/base plans with the PLN prices (14.99 / 99.99 / 59.99) and test purchases with licence testers only.
- [ ] Play Console: Data safety form, content rating, target audience & Families policy declarations (the app targets students including children).
- [ ] Deploy backend with secrets; enable KV/Durable Objects; add Play Integrity.
- [ ] Commercial-licence audit of all dependencies (`assets/licenses/`, Gradle deps).
- [ ] Replace bracketed placeholders in the in-app legal drafts.
