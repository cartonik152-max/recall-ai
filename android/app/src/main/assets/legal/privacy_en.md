# Privacy Policy (draft)
DRAFT FOR LEGAL REVIEW — version 2026-12-15. Must be completed and approved by a qualified professional before release.

## Summary
- To use Recall you sign in with an e-mail address and password, or with your Google account. Your study materials and progress are stored on your device.
- We do not ask for your birthday or school. We store only an age band (for example "13–15") to keep the app age-appropriate.
- When you use an AI feature, the text needed for that request is sent to our server and to our AI provider to produce the answer.

## What is processed, and why
- Study requests (topic, settings, and text you typed or that was read from your photo/PDF on your phone): to generate quizzes, flashcards, revision notes and teacher replies.
- Learning memory (names of concepts you find hard, with simple counts): stored on your device and sent with AI Teacher, quiz and Panic Mode requests so they can focus on your weak spots. This is a core part of the service; deleting your data (Settings → Delete all my data) erases it.
- Your account (e-mail address, and for Google sign-in the name and account ID Google shares): to sign you in, keep your plan and apply fair-use limits per account. Passwords are handled by Google Firebase Authentication; Recall never sees or stores them. Our server receives a short-lived sign-in token and uses only the account ID from it.
- A random app identifier: to apply fair-use limits and prevent abuse. It is not linked to your identity and is reset when you delete your data.
- Your network's IP address: used to limit abuse. For the one free video lesson it is kept only as a one-way hash inside a counter that is deleted after 30 days.
- Subscription token from Google Play (paid plans only): to confirm your plan.
- Voice tutoring uses your phone's own speech services; Recall's server receives only the text.
- Photos and PDFs are converted to text on your phone. The images themselves are not uploaded.

## Who receives data
- Our hosting provider: [name, region].
- AI provider(s): [e.g. Groq, Inc. — region, retention, whether data is used for training: TO VERIFY].
- Voice provider for the teacher's spoken replies (Pro and Ultra): Microsoft Azure Speech (EU region). Only the teacher's reply text is sent, never the student's words or recordings. On the free plan the phone's own voice is used. [Lawyer: confirm Microsoft's terms and data processing.]
- Video avatar provider (video tutoring: Ultra and the one free lesson): [e.g. Simli — TO VERIFY].
- Google Play (payments).
- Google Firebase Authentication (accounts and sign-in): Google LLC / Google Ireland. [Lawyer: confirm the Firebase data processing terms, region and transfers.]
- [Lawyer: confirm transfers outside the EEA and safeguards.]

## Retention
- On your device: until you delete it (Settings → Delete all my data).
- Your account: until you delete it (Settings → Account → Delete account). This removes the account and what our server keeps for it. A paid subscription must be cancelled in Google Play separately.
- On our server: request contents are not stored, except anonymous copies of reported questions kept for up to 90 days for quality review. Usage counters expire automatically.

## Your rights
- Access, deletion, objection and complaint to your data protection authority (in Poland: UODO). Contact: [e-mail].
- Children: parents or guardians can exercise these rights for their child.

## Ads
- No analytics SDKs are included.
- On the free plan, Google AdMob shows up to 4 full-screen ads a day, only after a finished quiz or flashcard session — never while studying, in the AI Teacher or in Panic Mode, and never on Pro or Ultra.
- Ads are limited to general-audience (G) content. Students under 16 get non-personalised ads; under-13s are flagged as child-directed. Recall does not use the advertising ID.
- In the EU you are asked for consent through Google's consent form before any ad is requested.
- Google AdMob processes data such as the device's IP address and ad interactions under Google's own policies: [lawyer to confirm wording and link].
