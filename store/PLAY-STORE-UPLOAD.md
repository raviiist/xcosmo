# XCosmo 1.0 — Google Play upload sheet

Everything to type or choose in Play Console, in order. Upload file: **XCosmo-v1.0.aab** from
GitHub → Actions → **android** → latest green run → Artifacts → `XCosmo-builds` (signed only after the
`XC_SIGNING_PASSWORD` secret is set — see SETUP.md).

## 0. Before you start
- **Privacy policy:** https://raviiist.github.io/xcosmo/privacy.html (live once GitHub Pages is switched on, SETUP step 1).
- **Developer e-mail:** one you read; it is shown on the store page and is the privacy contact.

## 1. Create app
| Field | Value |
|---|---|
| App name | XCosmo: Satellite Tracker |
| Default language | English (United States) – en-US |
| App or game | App |
| Free or paid | Free (the unlock is an in-app purchase) |
| Declarations | Tick Developer Program Policies + US export laws |

## 2. Testing → Internal testing (first)
1. Create release → accept **Play App Signing**.
2. Upload `XCosmo-v1.0.aab`. Release name `1.0 (1)`.
3. Release notes (en-US): `First release of XCosmo: live 3-D globe of every satellite and debris object, passes over any place ±12 h, collision watch, ground-station schedules, launches and sky events in 10 languages.`
4. Add your testers, roll out, install from the opt-in link.
5. Personal developer account: a **closed test with ≥12 testers for 14 days** is required before production (same as your other apps).

## 3. Monetize → Products → In-app products
| Field | Value |
|---|---|
| Product ID | `xcosmo_full_unlock` (must match exactly) |
| Name | XCosmo Full Unlock |
| Description | Passes of every object, collision watch, ground-station schedules, sky view and alerts. One payment. |
| Price | your choice (e.g. ₹199–₹299). Set it, then **Activate**. |

Setup → **License testing** → add your Gmail so you can unlock for free while testing (this is the
"free for me as developer" switch — nothing is hidden in the code).

## 4. App content
| Section | Answer |
|---|---|
| Privacy policy | https://raviiist.github.io/xcosmo/privacy.html |
| Ads | No |
| App access | All functionality is available without special access |
| Content rating | Category *Reference, News, or Educational*. Answer **No** to violence, fear, sexuality, language, drugs, gambling. User interaction: No. Shares location: **No** (location never leaves the phone). Digital purchases: **Yes**. Expected: Everyone / PEGI 3 |
| Target audience | 13–15, 16–17, 18+ (not designed for children) |
| News app | No |
| Data safety | see below |
| Government app | No |
| Financial features / Health | None |
| Foreground service, full-screen intent, exact alarm | Nothing to declare (`SCHEDULE_EXACT_ALARM` only up to Android 12, user-granted) |

**Data safety form**
- Does your app collect or share user data? → **Yes** (only because a typed city name is sent to the geocoding service).
- Location → **Approximate location**: Collected ✔, Shared ✘, *processed ephemerally* ✔, optional ✔, purpose **App functionality**.
- Precise location: **not collected** (GPS is used only on the phone).
- Everything else (personal info, photos/camera, contacts, app activity, device IDs …): **not collected**. The camera preview in Sky View is never stored or sent.
- Encrypted in transit: **Yes**. Users can request deletion: not needed (nothing is stored) → choose "No" / "data is deleted automatically".

**Permissions shown to Google:** `ACCESS_FINE/COARSE_LOCATION` (passes over you), `CAMERA` (optional Sky View), `POST_NOTIFICATIONS` (alerts), `RECEIVE_BOOT_COMPLETED` (re-plan alerts after restart), `INTERNET`.

## 5. Main store listing
**Short description (en, 79 chars):**
Every satellite & debris live: passes over you, collision alerts, launches.

**Full description (en):**
XCosmo tracks everything orbiting the Earth — live, on a holographic 3-D globe that looks like it came from another civilisation.

🛰 EVERY OBJECT, LIVE
Thousands of active satellites, the ISS and Tiangong, rocket bodies and the big debris clouds, calculated on your phone with the standard SGP4 orbit model from official US Space Force orbit data (via CelesTrak). Filter LEO · MEO · GEO · HEO, satellites · debris · rocket bodies, or families like ISRO, Starlink, OneWeb, navigation and weather.

⏱ WHAT PASSED OVER YOU — AND WHAT WILL
Pick any place (GPS, a city or coordinates) and any time. XCosmo lists every object that passed or will pass within ±1, 6, 12 or 24 hours or the next 3 days: rise and set direction, highest elevation, duration, and whether you can see it with your own eyes. A time machine replays the sky ±12 h.

🔎 INSTANT SEARCH
Type "Starlink", "Cartosat" or a NORAD number and pick from suggestions as you type. Each object shows live position, speed and altitude, orbit details, owner and launch facts, and its next passes over you.

📡 GROUND-STATION SCHEDULES
AOS/LOS schedules over ISTRAC/ISRO stations (Bengaluru, Lucknow, Port Blair, Mauritius, Brunei, Biak …), worldwide stations, or your own — with a timeline chart and CSV export.

🛡 COLLISION WATCH
Pin satellites and XCosmo checks them against the whole public catalogue (CelesTrak SOCRATES): close approaches, miss distance, maximum probability — plus alerts for orbit changes and re-entries.

🚀 LAUNCHES EVERY DAY
Every launch worldwide with countdowns, missions, rockets, pads and alerts 30 minutes before lift-off. Filter Indian launches.

☄️ SKY & DEEP SPACE
Meteor showers with Moon and radiant height for your place, eclipses, asteroids passing Earth, comets, impact-risk watch, fireballs and space weather (Kp, solar flares).

👁 SKY VIEW
Point your phone at the sky to see where satellites are, with optional camera view.

🌐 10 LANGUAGES
English, हिन्दी, Español, Français, Deutsch, Português, Русский, العربية, 中文, 日本語.

🔗 SOURCES ON EVERY NUMBER
Tap any source chip to see where a value came from: CelesTrak, Launch Library 2, NASA/JPL, NOAA, IMO, NASA eclipse tables.

Free for 10 days with everything. After that the live globe, ISS, launches and sky events stay free; unlock the rest once — no subscription, no ads, no account.

Not for operational or safety-critical use.

**Graphics**
| Asset | File |
|---|---|
| App icon 512×512 | `store/play-icon-512.png` |
| Feature graphic 1024×500 | `store/feature-graphic-1024x500.png` |
| Phone screenshots (2–8) | Take on your phone: Orbit globe, globe with a selected satellite, Passes list, Pass detail sky plot, Find "Starlink", Satellite profile, Ground-station timeline, Launches. (The emulator test also saves screenshots in branch `ci-logs`, folder `shots/`, but real-phone ones look better.) |

**Categorisation:** App category **Education** · Tags: Astronomy, Space, Education, Science.

## 6. Countries & rollout
Production → Countries → India (+ any others) → promote the tested release → send for review.

## 7. Every later update
1. Bump `versionCode` and `versionName` in `android/app/build.gradle.kts`.
2. Push → Actions builds a new AAB with the same upload key.
3. Upload it to a new release.
