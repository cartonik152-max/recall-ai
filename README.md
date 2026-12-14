# Recall AI

**The study app that learns how you learn.**

Native Android app (Kotlin + Jetpack Compose) with four connected learning features — **Quizzes, Flashcards, AI Teacher and Panic Mode** — plus a small secure backend that talks to AI providers so no API key ever ships in the APK.

> Status: Stage 1 + most of Stage 2 implemented. Read [`docs/IMPLEMENTATION_REPORT.md`](docs/IMPLEMENTATION_REPORT.md) for exactly what works, what was tested, what needs credentials and what must happen before release.

## Repository layout

```
android/            Android app (Gradle, Kotlin 2.2, Compose, minSdk 26, targetSdk 36)
  core/             Pure-Kotlin learning engine: grading, spaced repetition, weaknesses,
                    progress, entitlements, ad rules, content validation (JVM unit tests)
  app/              Compose UI, local storage, API client, Play Billing, voice, OCR, video
backend/            AI proxy (TypeScript, Cloudflare Workers or Node 22+), zod schemas, tests
web/video/          Source for the bundled Simli video-avatar bridge (built into app assets)
tools/              Resource checks used by CI
.github/workflows/  CI (tests + debug APK) and manual signed-bundle release
docs/               Implementation report, backend setup, release, costs, legal review, ads
```

## Why this stack

- **Kotlin + Jetpack Compose (native)**: best performance and battery life on older phones, first-class access to Play Billing, speech recognition, text-to-speech, ML Kit and accessibility services, and a single maintainable language. A web wrapper would make billing, voice and offline storage harder and was explicitly ruled out by the brief.
- **No heavy frameworks**: no DI framework, no annotation processors, no JSON library, no HTTP library. Smaller APK, faster startup, fewer things to break.
- **Pure-Kotlin `core` module**: all learning logic is testable on the JVM without an emulator.
- **Backend as a single fetch handler**: runs on Cloudflare Workers (cheap, global) or any Node 22+ host.
- **On-device speech + OCR**: Android's own speech recognition/TTS and ML Kit's bundled text recogniser cost nothing per use and keep images and audio on the phone.

## Quick start

```bash
# Backend (needs a Groq API key for real AI output)
cd backend && npm ci && npm test
GROQ_API_KEY=... ENVIRONMENT=development npm run dev     # http://localhost:8787

# Android (Android Studio, JDK 17, SDK 36)
cd android
echo "recall.apiBaseUrl=http://10.0.2.2:8787" >> local.properties   # emulator → your machine
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

Without a backend URL the app still runs: saved materials work offline, and AI features show a clear "not set up in this build" message instead of fake content.
