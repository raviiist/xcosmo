# XCosmo 1.0 — Google Play upload kit

Everything to upload, type or choose in Play Console, in order. All files are in this `store/` folder
of the repo (https://github.com/raviiist/xcosmo/tree/main/store).

## What is in the kit

| Play Console field | File / value |
|---|---|
| App bundle (AAB) | `XCosmo-v1.0.aab` — GitHub → Actions → **android** → latest green run → Artifacts → `XCosmo-builds` (zip also has the signed release APK for sideload testing) |
| App icon 512×512 PNG | `store/play-icon-512.png` |
| Feature graphic 1024×500 | `store/feature-graphic-1024x500.png` |
| Phone screenshots (8, 1080×1920, 9:16) | `store/screenshots/phone-01 … phone-08.png` (in upload order) |
| App name, short + full description, release notes — 10 languages | `store/listings/<language>.txt` (en-US, hi-IN, es-ES, fr-FR, de-DE, pt-BR, ru-RU, ar, zh-CN, ja-JP) |
| Privacy policy URL | https://raviiist.github.io/xcosmo/privacy.html |
| Website (optional) | https://raviiist.github.io/xcosmo/ |
| In-app product | `xcosmo_full_unlock` (section 3) |
| Upload key | `xcosmo-upload.jks` (kept by you, never in the repo) — SHA-1 9A:A0:F9:51:71:E5:0B:AA:7C:EE:59:C2:3F:A4:CA:1C:9D:EF:E7:AD |

Tablet / Chromebook / Wear screenshots: optional — leave empty (the app is phone-first; Play then
simply does not feature it in the tablet section). Promo video: optional — leave empty.

## 0. Before you start
- Privacy policy page live: https://raviiist.github.io/xcosmo/privacy.html
- Developer e-mail you read (shown on the store page; also the privacy contact). Phone number optional.

## 1. Create app
| Field | Value |
|---|---|
| App name | XCosmo: Satellite Tracker |
| Default language | English (United States) – en-US |
| App or game | App |
| Free or paid | Free (the unlock is an in-app purchase) |
| Declarations | Tick Developer Program Policies + US export laws |

## 2. Testing → Closed testing (required for a personal account) → Production
1. Create release → accept **Play App Signing** (Google keeps the app-signing key; you keep the upload key).
2. Upload `XCosmo-v1.0.aab`. Release name `1.0 (1)`.
3. Release notes: paste the "RELEASE NOTES" block from each `store/listings/<lang>.txt` (en-US is enough; add others if you like).
4. Personal developer account: **closed test with ≥ 12 testers for 14 continuous days** before you can apply for production. Add tester e-mails (or a Google Group), share the opt-in link, ask them to keep it installed.
5. After 14 days: Dashboard → *Apply for production* → answer the short questionnaire (what testers did, feedback you got) → then Production → Create release → *Add from library* (same AAB).

## 3. Monetize → Products → In-app products
| Field | Value |
|---|---|
| Product ID | `xcosmo_full_unlock` (must match exactly) |
| Name | XCosmo Full Unlock |
| Description | Passes of every object, collision watch, ground-station schedules, HPOP, exports, sky view and alerts. One payment. |
| Price | your choice (e.g. ₹199–₹299) → **Activate** |

Setup → **License testing** → add your Gmail and testers so they can test the purchase without being charged.
Payments profile: your merchant account must be set up (Settings → Payments profile) before the product can be activated.

## 4. Policy → App content (answer every card)
| Section | Answer |
|---|---|
| Privacy policy | https://raviiist.github.io/xcosmo/privacy.html |
| Ads | **No**, my app does not contain ads |
| App access | All functionality is available without special access (no login) |
| Content rating | Category **Reference, News, or Educational**. Violence, fear, sexuality, language, drugs, gambling, crude humour: **No**. Users interact / share content: **No**. Shares user location with others: **No**. Digital purchases: **Yes**. Expected result: Everyone / PEGI 3 / IARC 3+ |
| Target audience | **13–15, 16–17, 18+** (not designed for children; do not tick under-13) |
| Appeals to children? | No |
| News app | No |
| COVID-19 contact tracing | No |
| Data safety | see below |
| Government app | No |
| Financial features | None |
| Health | None |
| Advertising ID | **No** (the app does not use the advertising ID) |
| Foreground service / full-screen intent | Not used |
| Exact alarms | Not declared (`SCHEDULE_EXACT_ALARM` only up to Android 12) |
| Photo & video permissions | Not used (exports use the system Downloads folder, no storage permission) |

**Data safety form**
- Does your app collect or share any of the required user data types? → **Yes** (crash reports, and the city name you type for place search).
- Is all collected data encrypted in transit? → **Yes**.
- Do you provide a way to request deletion? → **Yes** (by email; reports are anonymous and deleted after the fix or 12 months at most).
- Data types:
  - **App info and performance → Crash logs**: Collected ✔ · Shared ✘ · Processed ephemerally ✘ · Optional ✘ (automatic) · Purpose: **App functionality**. Not linked to the user.
  - **App info and performance → Diagnostics** (app version, Android version, phone model, which part failed): Collected ✔ · Shared ✘ · Optional ✘ · Purpose: **App functionality**.
  - **Device or other IDs** (Firebase anonymous user ID used only to accept the report): Collected ✔ · Shared ✘ · Optional ✘ · Purpose: **App functionality**.
  - **Location → Approximate location**: Collected ✔ · Shared ✘ · Processed ephemerally ✔ · Optional ✔ · Purpose: **App functionality**. (A typed city name goes to Open-Meteo to find coordinates.)
  - Precise location: **not collected** (GPS is used only on the phone and never leaves it).
  - Personal info, financial info (purchases are handled by Google Play), health, messages, photos/videos (Sky View camera preview is never stored or sent), audio, files, calendar ("Add to calendar" only opens your calendar app), contacts, app activity, web browsing: **not collected**.
- Google Firebase is our processor (service provider), not "sharing".

**Permissions** Google will list: `ACCESS_FINE/COARSE_LOCATION` (passes over you), `CAMERA` (optional Sky View), `POST_NOTIFICATIONS` (alerts), `RECEIVE_BOOT_COMPLETED` (re-plan alerts after restart), `INTERNET`, `ACCESS_NETWORK_STATE`, `com.android.vending.BILLING`.

## 5. Grow → Store presence → Main store listing
1. **Default (en-US):** copy App name, Short description, Full description from `store/listings/en-US.txt`.
2. **Graphics:** app icon `play-icon-512.png`; feature graphic `feature-graphic-1024x500.png`; phone screenshots `screenshots/phone-01 … 08` in that order.
3. **Translations:** *Manage translations → Add your own translation* → pick hi-IN, es-ES, fr-FR, de-DE, pt-BR, ru-RU, ar, zh-CN, ja-JP and paste each `store/listings/<code>.txt`. (Screenshots/graphics fall back to the default ones — that is fine.)

**Store settings:** App category **Education** (alternative: Tools) · Tags: Astronomy, Science, Education, Space · Contact e-mail · Website https://raviiist.github.io/xcosmo/ · External marketing: allowed.

## 6. Countries & rollout
Production → Countries/regions → India (+ any others you want) → review → **Send for review**. Review usually takes a few days for a new app.

## 7. Every later update
1. Bump `versionCode` (+1) and `versionName` in `android/app/build.gradle.kts`.
2. Push → Actions builds a new signed AAB with the same upload key.
3. Production (or testing track) → Create release → upload → release notes → roll out.

## 8. Checks before you press "Send for review"
- [ ] Install the release APK from the same Actions run on a real phone: globe renders, passes compute, purchase dialog opens (license tester).
- [ ] 7 taps on the version line in Settings show the developer signature.
- [ ] Privacy-policy link opens.
- [ ] In-app product is **Active** and its ID is `xcosmo_full_unlock`.
- [ ] All App content cards show a green tick.
