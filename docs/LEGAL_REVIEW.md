# Items flagged for qualified professional review

Recall is intended for students including minors. The app was built privacy-first, but **none of this has been reviewed by a lawyer.** Each item below needs a decision before release.

## Age, consent and children
1. **Age of digital consent per launch country.** Poland uses 16 (GDPR Art. 8). The app currently requires parental consent for the AI features for everyone under 16 in every country (safe default). Confirm per-country thresholds and the lawful basis for AI processing (consent vs. contract).
2. **Verifiable parental consent.** The app records an on-device "I am the parent or guardian" confirmation with timestamp and terms version. This is very likely insufficient on its own (e.g. COPPA if US users under 13 are possible). Decide on a mechanism or restrict regions.
3. **Provider age restrictions.** Check Groq's and Simli's terms for minimum user age / restrictions on use by minors, and whether a DPA with no-training and zero-retention options is available.
4. **Google Play Families Policy** and target-audience declaration.

## Privacy
5. Complete the privacy policy (`android/app/src/main/assets/legal/privacy_*.md`): controller identity, processors, regions, transfers outside the EEA, retention, legal bases, DPO if required.
6. Android speech recognition may send audio to the device's speech provider; confirm and disclose accurately.
7. Data safety form in Play Console.
8. DPIA (likely required: children + AI).
9a. Learning memory is now always on (product decision). Confirm the legal basis (contract/legitimate interest vs. consent) for always sending weak-concept names with AI requests, especially for minors.

## Consumer, subscription and AI law
9. EU consumer rules for digital content and subscriptions (withdrawal right waiver at purchase, cancellation, price display incl. VAT) — Play handles checkout, but terms must be correct.
10. EU AI Act transparency obligations for chatbots and AI-generated video avatars (the app discloses AI on every teacher mode; confirm wording and placement).
11. Terms of use: liability limits, "no guarantee of grades", acceptable use, governing law.

## Intellectual property and licences
12. Student-uploaded material: terms must cover rights and processing; no public caching (implemented).
13. Open-source licences: Fonts (OFL — notices bundled), simli-client and its bundled dependencies (MIT / Apache-2.0 / BSD / 0BSD — notices bundled), AndroidX/Compose/Kotlin (Apache-2.0), ML Kit and Play Billing (Google terms). Confirm notices and attribution are complete.
14. The "Recall AI" name and logo: trademark search.
15. Fictional teacher personas must not resemble real people.

## Security
16. Penetration test of the backend before launch; Play Integrity; key rotation process.

## AI providers and minors (added 2026-12-15)
- **Groq** (quizzes, flashcards, teacher): its privacy policy says its services are not intended for under-18s. Confirm with Groq / a lawyer that a study app used by minors (incl. under-13s with parental consent) may send requests through our server, and on which agreement/DPA.
- **Simli** (video avatar): no age terms found; confirm before selling Ultra.
- **Gemini API**: not usable — its terms forbid apps likely used by under-18s (and require paid tiers for EEA users). Removed from the setup.
- **Voices**: Free plan uses the phone's own engine ("Speech Services by Google" when installed). Pro/Ultra use Azure Speech prebuilt neural voices (Microsoft's AI code of conduct forbids exploiting/manipulating children; no 18+ app clause found). Use the paid S0 tier for commercial output; confirm DPA and EU data residency.

## Accounts (added 2026-12-15)
- Sign-in is required once the app is built with Firebase (`app/google-services.json`). Accounts hold an e-mail address (and, with Google sign-in, the name and account ID Google shares). Passwords are handled by Firebase, never by Recall.
- Decide whether students under 16 need parental consent **before creating an account** (GDPR art. 8, Poland: 16). Today the app asks for consent only before AI features, and the sign-in screen comes right after the age step.
- Confirm Firebase's data processing terms, processing region and transfers, and list Google as a processor in the privacy policy (draft text added).
- Google Play: apps with accounts must offer account deletion in the app (Settings → Account → Delete account, done) and a web link to request deletion (needed for the Play Console data safety form: still to create, e.g. a page on the privacy-policy site with a contact e-mail).
- Play review: when sign-in is required, give Google Play reviewers a working test account in Play Console → App content → App access.
