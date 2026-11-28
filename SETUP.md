# XCosmo — one-time setup (about 10 minutes, all free)

XCosmo needs **no server of its own**: the phone downloads live data straight from CelesTrak, Launch
Library 2, NASA/JPL and NOAA, and calculates every position and pass itself. GitHub only builds the app
and runs one small nightly job for the explainers.

```
every push      GitHub "android": builds the 3-D globe + app → Artifacts XCosmo-builds (APK + AAB)
                GitHub "ui-test": runs the app in an emulator → screenshots in branch ci-logs/shots
02:11 IST       GitHub "feed": Gemini explainers (10 languages) + launch mirror + config → GitHub Pages
phone           orbits every 2 h (CelesTrak rule), launches hourly, collision check every 4–6 h
```

## 1. GitHub Pages (1 minute) — feed + privacy policy
Repo **raviiist/xcosmo** → **Settings → Pages → Build and deployment → Source: GitHub Actions**.
Then Actions → **feed** → *Run workflow*. Privacy policy: https://raviiist.github.io/xcosmo/privacy.html

## 2. Secrets (Settings → Secrets and variables → Actions → New repository secret)
| Name | Value | Needed for |
|---|---|---|
| `XC_SIGNING_PASSWORD` | the password in `KEY-DETAILS.txt` (sent with the upload key) | signed release APK + AAB for Play |
| `GEMINI_API_KEY` | https://aistudio.google.com → *Get API key* → **Create API key in new project** (own free quota, separate from GovJob Radar / Current Pulse) | nightly explainers |

Optional variable (Variables tab): `GEMINI_MODEL` if Google retires the default `gemini-2.5-flash`.

## 3. Build
Actions → **android** → *Run workflow* (or push any change). Download `XCosmo-builds` → install
`XCosmo-v1.0-debug.apk` (or `-release.apk`) on your phone. Upload `XCosmo-v1.0.aab` to Play
(store/PLAY-STORE-UPLOAD.md).

## 4. In the app
- Settings → **Full catalogue (Space-Track)** — optional: sign in with your own free space-track.org
  account to see every debris piece and rocket body (CelesTrak's public groups cover active satellites,
  stations and the big debris clouds).
- Free for you as developer: Play Console → Setup → License testing → add your Gmail.

## Where things live
| Path | What |
|---|---|
| `android/` | the app (Kotlin + Compose). Orbit engine: `orbit/Sgp4.kt` (Vallado SGP4/SDP4, unit-tested against python-sgp4 + Skyfield) |
| `globe/src/main.js` | the 3-D globe (three.js, satellite.js, Natural Earth) — built into `android/app/src/main/assets/globe/` |
| `server/explainers.py` | nightly feed job |
| `site/` | privacy policy + landing page (GitHub Pages) |
| `store/` | Play icon, feature graphic, upload sheet |
