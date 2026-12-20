# English Coach AI

Android-first English speaking and learning app built from the *English Coach AI Technical Blueprint*.

| Part | Folder | Tech |
|---|---|---|
| Android app | `android-app/` | Kotlin, Jetpack Compose, Room, Play Billing 8, AdMob + UMP consent |
| Local AI server (user's PC) | `local-server/` | FastAPI, Ollama (Qwen), whisper.cpp, Piper, SQLite |

## What the app does

- **Onboarding + placement test** (grammar, vocabulary, listening) that suggests a level.
- **12 categories × 3 levels**, each with vocabulary, listening dialogues, roleplays and speaking prompts.
- **30-day and 45-day plans** generated from category + level + duration. Each day: vocabulary (3 min),
  grammar (4), listening (3), AI speaking (7), daily test (3). Day 30/45 is a final assessment.
- **AI tutor and roleplay** over the private LAN: record → whisper.cpp → Qwen correction + one follow-up
  question → Piper voice (or the phone's voice). Corrections are saved and scheduled for revision.
- **Pronunciation practice** with estimated word-level feedback, **listening practice**, **vocabulary**
  review (known/learning/favourites, spaced review), **grammar library**, **progress** (streak, trends,
  category progress, mistake history), **offline audio packs**, **profile/settings** (PC pairing, voice,
  text size, privacy, data export/delete).
- Works offline: all lessons, quizzes and progress are on the phone. Status always separates
  "Offline lessons available" from "Local AI connected".

## Monetization

**Free**: 3 starter categories (Job & Interview, Travel, Daily Life), Beginner level, 7-day preview of
the 30-day plan, 5 AI minutes/day, basic pronunciation feedback, ads.
**Premium – ₹33/month, monthly only (product id `premium_monthly`)**: everything unlocked, 30 AI
minutes/day, detailed feedback, all downloads, no ads.

- **Google Play Billing 8** (`billing/BillingManager.kt`): loads the monthly offer price from Play,
  launches purchase, handles PURCHASED / PENDING / cancelled / already-owned, **acknowledges**
  purchases, **restore** button, refreshes on app start and when internet returns, optional on-device
  signature check (`PLAY_LICENSE_KEY`), optional server-side token verification on the PC.
  Purchase success is never simulated. Cached status survives offline for 14 days.
- **AdMob** (`ads/AdsManager.kt`): UMP consent first, then **banner on Home**, **interstitial after a
  completed lesson** (paced: at most every 2nd lesson and 4 minutes), **rewarded** ad for an optional
  extra practice set (reward stated before viewing). No ads in tutor, listening or tests; all ads hidden
  for Premium and when offline. Ad privacy choices are in Profile when required.

## Before publishing – what you need to do

1. **AdMob**: create the app + 3 ad units (banner, interstitial, rewarded) and put the ids in
   `android-app/gradle.properties` (they are Google's test ids now – keep test ids while developing).
   Set up the GDPR/consent message in AdMob → Privacy & messaging.
2. **Play Console**: create the app with package `com.englishcoach.ai` (change `applicationId` in
   `app/build.gradle.kts` first if you want another), create subscription **`premium_monthly`** with one
   **monthly auto-renewing base plan at ₹33**. No annual plan. Add licence testers to test purchases.
   Billing only works for builds installed from Play (internal testing track is fine).
3. Optional: paste the Play licence key into `PLAY_LICENSE_KEY` for signature checks.
4. **Signing**: create an upload keystore and set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`,
   `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` in `~/.gradle/gradle.properties`, then
   `./gradlew bundleRelease` and upload `app/build/outputs/bundle/release/app-release.aab`.
5. Publish a privacy policy URL in Play Console (the in-app text in `ui/onboarding/Onboarding.kt` is a
   starting point) and complete the Data safety form (ads, purchases, audio processed on the user's PC).

## Build

```
cd android-app
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest lintDebug
```
Requires JDK 17+ and Android SDK 36 (Android Studio works out of the box). Target SDK 36, min SDK 24.

## PC server

See `local-server/README.md`. Quick start on Windows: install Ollama (`ollama pull qwen3:4b`),
whisper.cpp + `ggml-base.en.bin`, optionally Piper; copy `.env.example` to `.env`, run
`start_server.bat`, open `http://127.0.0.1:8000/admin`, create a pairing code and enter it in the app.

## Notes and limits

- Scores are labelled practice estimates, not CEFR results.
- A single home PC serves the AI; a public launch needs an availability/capacity plan (blueprint §17).
- Check model and voice licences (Qwen, Piper voices) before commercial use.
