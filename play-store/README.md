# Google Play Store listing – English Coach AI

Everything needed for the Play Console store listing, plus suggested answers for the
Play Console forms. Every GitHub Actions build attaches this folder as the
**`play-store-listing`** artifact.

| What | File | Play Console field | Limit |
|---|---|---|---|
| App name | [`listing/en-US/title.txt`](listing/en-US/title.txt) | Main store listing → App name | 30 chars |
| Short description | [`listing/en-US/short-description.txt`](listing/en-US/short-description.txt) | Short description | 80 chars |
| Full description | [`listing/en-US/full-description.txt`](listing/en-US/full-description.txt) | Full description | 4000 chars |
| App icon | [`graphics/app-icon-512.png`](graphics/app-icon-512.png) | App icon | 512×512 PNG, 32-bit, ≤1 MB |
| Feature graphic | [`graphics/feature-graphic-1024x500.png`](graphics/feature-graphic-1024x500.png) | Feature graphic | 1024×500 PNG/JPG, no transparency |
| Phone screenshots (7) | [`screenshots/phone/`](screenshots/phone/) | Phone screenshots | 2–8, 1080×1920 (9:16) |
| Release notes | [`release-notes/en-US.txt`](release-notes/en-US.txt) | Release → Release notes `<en-US>` | 500 chars |
| Privacy policy | [`../docs/privacy-policy.html`](../docs/privacy-policy.html) | App content → Privacy policy (URL) | public URL |

Upload the screenshots in file-name order (01 → 07). Tablet screenshots and a promo video
are optional; skip them for the first release.

Release notes go in the Console as:
```
<en-US>
…contents of release-notes/en-US.txt…
</en-US>
```

## Store settings

| Setting | Value |
|---|---|
| App or game | App |
| Free or paid | Free (Premium is an in-app subscription) |
| Category | **Education** |
| Tags | Language learning, Education, Productivity (pick up to 5 offered by Play) |
| Contact email | your support email (required, shown publicly) |
| Website | optional |
| Default language | English (United States) – en-US |

## Privacy policy URL

The policy is [`docs/privacy-policy.html`](../docs/privacy-policy.html). To get a public URL for free:

1. Replace every `SUPPORT_EMAIL` in it with your support email.
2. GitHub → repo **Settings → Pages** → Source: *Deploy from a branch*, Branch: `main`, Folder: `/docs` → Save.
3. After a minute the URL is `https://tester947.github.io/ENGLISH-COACH-AI/privacy-policy.html`.
   Paste it in Play Console → **Policy → App content → Privacy policy**.

## App content forms (Play Console → Policy → App content)

**App access**: *All functionality is available without special access* (there is no login).

**Ads**: *Yes, my app contains ads* (AdMob, free tier).

**Content rating** (IARC questionnaire) – category *Reference, News, or Educational*:
violence, sexuality, language, controlled substances, gambling: **No** to all.
User-generated content shared with other users: **No**. Users interact/communicate with each other: **No**.
Shares location with other users: **No**. Digital purchases: **Yes** (subscription).
Expected rating: Everyone / PEGI 3 / IARC 3+.

**Target audience and content**: choose **18 and over** (you can add 13–17 later).
Picking any age under 13 puts the app under the Families policy, which needs
family-safe ad settings (AdMob child-directed tags) that this build does not set.
"Could your store listing unintentionally appeal to children?" → **No**.

**News app**: No. **COVID-19 tracing**: No. **Government app**: No.
**Financial features**: *My app doesn't provide any financial features*. **Health**: No health features.

**Advertising ID**: *Yes* – used for **Advertising or marketing** and **Analytics** (the AdMob SDK).
The manifest already declares `com.google.android.gms.permission.AD_ID`.

**Data safety** (suggested, based on what the app and its SDKs do – check Google's current SDK
guidance for [AdMob](https://developers.google.com/admob/android/privacy/play-data-disclosure) and
[Play Billing](https://developer.android.com/google/play/billing/data-safety) before submitting):

- Does your app collect or share any of the required user data types? **Yes** (because of AdMob).
- Is all collected data encrypted in transit? **Yes**.
- Do you provide a way for users to request that their data be deleted? **Yes** (Profile → Privacy deletes all data on the phone; uninstall also removes it).

| Data type | Collected | Shared | Optional? | Purposes |
|---|---|---|---|---|
| Location → Approximate location (IP, AdMob) | Yes | Yes | No | Advertising, Fraud prevention |
| App activity → App interactions (AdMob) | Yes | Yes | No | Advertising, Analytics |
| App info and performance → Crash logs, Diagnostics (AdMob) | Yes | Yes | No | Analytics, Fraud prevention |
| Device or other IDs (advertising ID, AdMob) | Yes | Yes | No | Advertising, Analytics, Fraud prevention |
| Financial info → Purchase history (Play Billing) | Yes | No | Yes | App functionality |
| Audio (microphone) | **No** – processed on the phone, never leaves it | | | |
| Name, learning progress, messages | **No** – stored only on the phone | | | |

Data processed only on the phone is not "collected" in Play's definition, so the voice,
name and learning data are not declared.

## Monetization (Play Console → Monetize)

1. **Payments profile**: set up a merchant account (needed before you can create a subscription).
2. **Products → Subscriptions → Create subscription**: Product ID **`premium_monthly`**, name *English Coach Premium*.
3. Add a **base plan**: *Auto-renewing*, billing period **1 month**, price **₹33** (let Play convert other countries or set them yourself). Activate it.
4. Optional: **Monetize setup → Licensing** → copy the Base64 key into the GitHub secret `PLAY_LICENSE_KEY`.

## Release (Play Console → Test and release)

1. New personal developer accounts must run a **closed test with at least 12 testers for 14 days** before
   applying for production. Upload the AAB to **Closed testing** first and add testers' emails.
2. Upload `app-release.aab` from the GitHub Actions run's **english-coach-release** artifact.
   It must be signed with your upload key (set the `ANDROID_KEYSTORE_*` secrets) and use real AdMob ids
   (set the `ADMOB_*` variables), otherwise it is unsigned / shows test ads.
3. Let Google manage the app signing key (**Play App Signing**, default).
4. Countries: India (and any others you want).

## Re-creating the screenshots and graphics

The screenshots are the app's real Compose screens, rendered on the JVM with Robolectric from
sample learner data (`android-app/app/src/test/.../StoreScreenshotsTest.kt`):

```
cd android-app
./gradlew testDebugUnitTest --tests "*StoreScreenshots*" -PstoreScreens=true   # → play-store/raw-screens/
cd ..
pip install pillow
python3 play-store/tools/make_assets.py                                      # → graphics/ and screenshots/phone/
```

Or run **Actions → Play Store assets → Run workflow** and download the `play-store-listing` artifact.
Captions and the screenshot order are in `SCREENS` at the top of `tools/make_assets.py`.
