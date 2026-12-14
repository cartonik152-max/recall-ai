# Advertising

Rules (enforced by `core/ads/AdPolicy.kt`, unit-tested):
- Only three placements: after a quiz, after a flashcard session, a discreet Library card.
- Never during quizzes, active flashcard sessions, AI tutoring or Panic Mode (Panic screens contain no ad slot at all).
- Never for Pro or Ultra.
- Frequency cap: at most one completion-screen ad every 2 completions.

Current build: **no ad SDK**. The slot shows Recall's own upgrade card. Revenue from ads is therefore zero; don't assume otherwise.

To add real ads later:
1. Use a Google Play Families self-certified SDK (e.g. AdMob) configured for child-directed treatment / under-age-of-consent requests and `G`-rated content only.
2. Integrate Google's User Messaging Platform for EEA consent; serve non-personalised ads to minors.
3. Re-check the Play Families Policy and update the Data safety form and privacy policy.
4. Render the SDK's native/banner ad inside `AdSlot` only when `AdPolicy.canShow(...)` is true; keep the `AD_ID` permission removed for child audiences.
