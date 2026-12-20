# English Coach AI

Android English speaking and learning app built from the *English Coach AI Technical Blueprint*.
**Everything, including the AI tutor, runs on the phone.** There is no server and no running cost.

| Part | Folder | Tech |
|---|---|---|
| Android app | `android-app/` | Kotlin, Jetpack Compose, Room, WorkManager, Play Billing 8, AdMob + UMP consent |
| On-device AI | `android-app/.../ai/` | Google LiteRT-LM (small LLM on the phone), Android SpeechRecognizer, Android TextToSpeech |
| CI | `.github/workflows/android-build.yml` | GitHub Actions: tests, lint, debug APK, signed release APK + AAB |

## What the app does

- **Onboarding + placement test** (grammar, vocabulary, listening) that suggests a level.
- **12 categories × 3 levels**, each with vocabulary, listening dialogues, roleplays and speaking prompts.
- **30-day and 45-day plans** generated from category + level + duration. Each day: vocabulary (3 min),
  grammar (4), listening (3), AI speaking (7), daily test (3). Day 30/45 is a final assessment.
- **AI tutor and roleplay, fully offline**: speak → Android on-device speech recognition → small LLM on the
  phone gives a correction, explanation, a more natural phrasing and one follow-up question → phone voice
  reads it. Corrections are saved and scheduled for revision.
- **Pronunciation practice** with word-level feedback, **listening**, **vocabulary** review, **grammar
  library**, **progress** (streak, trends, mistake history), **offline audio packs**, **profile/settings**.
- Lessons, quizzes and progress always work offline.

## On-device AI

| Piece | How |
|---|---|
| Speech → text | `SpeechRecognizer.createOnDeviceSpeechRecognizer` on Android 12+, otherwise the system recognizer with *prefer offline*. If the offline English pack is missing it asks Android to download it. |
| Tutor | [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) running a model downloaded once inside the app (Profile → AI tutor): **Qwen2.5 1.5B** (1.6 GB, phones with 4 GB+ RAM) or **Gemma 4 E2B** (2.5 GB, 8 GB+ RAM). Both Apache-2.0, from Hugging Face `litert-community`. Download runs in the background (WorkManager), resumes, and is SHA-256 verified. |
| Without a model | A built-in rule-based coach corrects common Indian-English mistakes (since/for, "am agree", "years old", 3rd-person -s, a/an, etc.) so the tutor always works. |
| Voice | Android TextToSpeech. |
| Daily AI time | Counted on the phone: free 5 min/day, Premium 30 min/day. |

APKs contain 64-bit libraries only (arm64-v8a, x86_64), which covers all current Play devices.

## Monetization

**Free**: 3 starter categories (Job & Interview, Travel, Daily Life), Beginner level, 7-day preview of
the 30-day plan, 5 AI minutes/day, ads.
**Premium, ₹33/month, monthly only (product id `premium_monthly`)**: everything unlocked, 30 AI
minutes/day, all downloads, no ads.

- **Google Play Billing 8** (`billing/BillingManager.kt`): loads the monthly offer price from Play,
  launches purchase, handles PURCHASED / PENDING / cancelled / already-owned, **acknowledges**
  purchases, **restore** button, refreshes on app start and when internet returns, optional on-device
  signature check (`PLAY_LICENSE_KEY`). Purchase success is never simulated. Cached status lasts 14 days offline.
- **AdMob** (`ads/AdsManager.kt`): UMP consent first, then **banner on Home**, **interstitial after a
  completed lesson** (at most every 2nd lesson and 4 minutes apart), **rewarded** ad for an optional
  extra practice set. No ads in tutor, listening or tests; ads hidden for Premium and when offline.

## Publishing on Google Play

Store listing text, app icon, feature graphic, phone screenshots, release notes, privacy policy and
suggested answers for every Play Console form are in [`play-store/`](play-store/README.md). Every build
also attaches them as the **play-store-listing** artifact.

## Building with GitHub Actions

Every push and pull request runs `.github/workflows/android-build.yml`: unit tests, lint, debug APK,
release APK and AAB. Download them from the run's **Artifacts**. Pushing a tag like `v1.0.0` also attaches
the release APK/AAB to a GitHub Release. You can start a build by hand from **Actions → Android build → Run workflow**.

Set these in **GitHub → repo Settings → Secrets and variables → Actions**:

| Name | Type | What |
|---|---|---|
| `ADMOB_APP_ID` | Variable | AdMob app id `ca-app-pub-…~…` |
| `ADMOB_BANNER_ID` | Variable | Banner ad unit id `ca-app-pub-…/…` |
| `ADMOB_INTERSTITIAL_ID` | Variable | Interstitial ad unit id |
| `ADMOB_REWARDED_ID` | Variable | Rewarded ad unit id |
| `PREMIUM_PRODUCT_ID` | Variable (optional) | Defaults to `premium_monthly` |
| `VERSION_NAME` | Variable (optional) | e.g. `1.0.0`. versionCode is the run number, so it always increases. |
| `PLAY_LICENSE_KEY` | Secret (optional) | Play Console → Monetize setup → Licensing, Base64 key |
| `ANDROID_KEYSTORE_BASE64` | Secret | Your upload keystore, base64: `base64 -w0 upload.jks` (macOS: `base64 -i upload.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` | Secret | Keystore password |
| `ANDROID_KEY_ALIAS` | Secret | Key alias |
| `ANDROID_KEY_PASSWORD` | Secret | Key password (if empty, the keystore password is used) |

The AdMob ids can also be Secrets instead of Variables. If they are missing, the build uses Google's
**test ads** and the run shows a warning. If the keystore is missing, release files are unsigned.

Create an upload keystore once:
```
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```
Keep it and its passwords safe; never commit it.

## Before publishing

1. **AdMob**: create the app + 3 ad units and set the `ADMOB_*` variables above. Set up the consent
   message in AdMob → Privacy & messaging.
2. **Play Console**: create the app with package `com.englishcoachai.learn` (already done; the Kotlin code package stays `com.englishcoach.ai`), create subscription
   **`premium_monthly`** with one **monthly auto-renewing base plan at ₹33**. Add licence testers.
   Billing only works for builds installed from Play (an internal testing track is fine).
3. **Signing**: set the keystore secrets, run the workflow, upload `app-release.aab` from the artifacts.
4. Publish a privacy policy URL (in-app text in `ui/onboarding/Onboarding.kt` is a starting point) and
   fill in the Data safety form (ads, purchases; speech and AI processed on the device).

## Local build

```
cd android-app
./gradlew assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest lintDebug
```
JDK 17+ and Android SDK 36. Target SDK 36, min SDK 24. AdMob ids can also go in `android-app/gradle.properties`.

## Notes and limits

- Scores are practice estimates, not CEFR results. AI feedback can be wrong.
- The on-device model needs about 2–3 GB of free storage and is slower on low-end phones; the basic
  coach is always available as a fallback.
