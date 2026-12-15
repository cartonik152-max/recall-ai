# Turning on sign-in (Firebase), about 10 minutes, free

Firebase's no-cost Spark plan needs no payment method and includes e-mail/password and Google sign-in.
Until you finish these steps the app works without accounts.

1. Go to https://console.firebase.google.com → **Create a project** → name it `recall-ai` (Google Analytics: off).
2. **Build → Authentication → Get started**. Enable **Email/Password**, then **Google** (pick your support e-mail, Save).
3. **Project settings (gear) → Your apps → Android**. Package name: `app.recallai.study`. Nickname: Recall.
   For Google sign-in add the **SHA-1** of your upload key: in a terminal run
   `keytool -list -v -keystore "C:\Users\<you>\Documents\recall-upload-key.jks" -alias recall`
   and paste the SHA1 line. Also add the debug SHA-1 if you test debug builds (Android Studio → Gradle → signingReport).
   After uploading to Google Play, also add the **App signing key SHA-1** from Play Console → Test and release → App integrity.
4. Download **google-services.json** and put it in `RecallAI\android\app\`. It is git-ignored; never commit it to the public repo.
5. Server: in `RecallAI\backend` run `npx wrangler deploy --var FIREBASE_PROJECT_ID:<your-project-id>` (or add it under `[vars]` in wrangler.toml and `npx wrangler deploy`).
6. Build the signed APK again. The app now shows the sign-in screen after the first-run steps.
7. Before publishing: Play Console → App content → **App access**: give reviewers a test e-mail and password.
