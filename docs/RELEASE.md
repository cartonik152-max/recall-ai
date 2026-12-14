# Building a signed Android App Bundle for Google Play

1. **Create an upload key** (once; keep it out of git and back it up):
   ```bash
   keytool -genkeypair -v -keystore recall-upload.jks -alias recall-upload -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **Enrol in Play App Signing** in Play Console (Google holds the app signing key; you sign uploads with the upload key).
3. **Local build** (environment variables only — nothing is written to the repo):
   ```bash
   cd android
   export RECALL_KEYSTORE_PATH=/secure/path/recall-upload.jks
   export RECALL_KEYSTORE_PASSWORD=...  RECALL_KEY_ALIAS=recall-upload  RECALL_KEY_PASSWORD=...
   export RECALL_API_BASE_URL=https://api.your-domain.example
   ./gradlew :core:test :app:bundleRelease
   # → app/build/outputs/bundle/release/app-release.aab
   ```
   On Windows PowerShell use `$env:RECALL_KEYSTORE_PATH="C:\secure\recall-upload.jks"` etc. and `gradlew.bat`.
4. **CI build**: add repository secrets `RECALL_KEYSTORE_BASE64` (`base64 -w0 recall-upload.jks`), `RECALL_KEYSTORE_PASSWORD`, `RECALL_KEY_ALIAS`, `RECALL_KEY_PASSWORD` and variable `RECALL_API_BASE_URL`, then run **Actions → Release bundle (manual)**. The keystore is decoded to the runner's temp dir and deleted afterwards.
5. **Before uploading**: bump `versionCode`/`versionName` in `android/app/build.gradle.kts`; if the terms changed, bump `TERMS_VERSION` (users will re-accept).
6. **Play Console checklist**: subscriptions `recall_pro` (base plans `pro-monthly` 14.99 PLN, `pro-yearly` 99.99 PLN) and `recall_ultra` (`ultra-monthly` 59.99 PLN); licence testers; Data safety; content rating; target audience (includes children → Families policy); privacy policy URL; internal testing track first.

Play requirements checked on 2026-12-14: new apps and updates must target API level 36 (Android 16) — the app does; Play Billing Library 8 or newer — the app uses 8.0.0.
