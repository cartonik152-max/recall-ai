# Advertising

Google AdMob is integrated (`android/app/src/main/java/com/recallai/app/ads/AdsManager.kt`).

| | |
|---|---|
| AdMob app | Recall AI — `ca-app-pub-3788270008299237~7973346324` |
| Interstitial unit | "After study session" — `ca-app-pub-3788270008299237/6991437148` |
| Debug builds | Google's official test unit `ca-app-pub-3940256099942544/1033173712` |

Rules (`core/ads/AdPolicy.kt`, unit-tested):
- One full-screen ad after a finished quiz or flashcard session, 100% chance (`SHOW_CHANCE`), at most 4 a day (`MAX_INTERSTITIALS_PER_DAY`).
- Never during studying, the AI Teacher or Panic Mode; never for Pro or Ultra; never twice for the same session.
- The Library shows Recall's own upgrade card (not an ad network ad).

Child-safety configuration:
- EU consent via Google's User Messaging Platform before any ad request; age band passed as "under age of consent" for everyone not confirmed adult.
- Max content rating G; under-13s tagged child-directed; advertising ID permission removed from the manifest.
- AdMob is a Google Play Families self-certified ads SDK.

Before real ads serve:
1. Publish the app on Google Play and link the store listing to the AdMob app (AdMob → Apps → Recall AI → App settings).
2. Complete AdMob's app review; set up payments in AdMob.
3. Add an `app-ads.txt` file to your developer website.
4. In AdMob → Privacy & messaging, create the GDPR consent message for the app (the app shows it automatically).
5. Never click your own live ads — use the debug build (test ads) for testing.
