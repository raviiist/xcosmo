# XCosmo — turn on automatic crash reports (one-time, about 10 minutes)

XCosmo uses the same Firebase project as GovJob Radar and Exam Pulse (**govjob-radar-bc884**), with its own
collection `xc_reports`. Until these steps are done the app keeps reports on the phone and sends them later;
Settings › System health shows "not set up yet".

## 1. Register the two XCosmo apps in Firebase
Firebase console → **govjob-radar-bc884** → ⚙ Project settings → *Your apps* → **Add app → Android**, twice:

| | Play version | Your developer edition |
|---|---|---|
| Package name | `com.dhruvaxtechnologies.xcosmo` | `com.dhruvaxtechnologies.xcosmo.dev` |
| App nickname | XCosmo | XCosmo Dev |
| Debug signing SHA-1 | `9A:A0:F9:51:71:E5:0B:AA:7C:EE:59:C2:3F:A4:CA:1C:9D:EF:E7:AD` | same |

(That SHA-1 is the XCosmo upload key.) You do **not** need google-services.json. Copy each **App ID**
(`1:234462626564:android:…`).

## 2. Put the App IDs into the app
`android/app-config.properties` → `FIREBASE_APP_ID=` (Play version) and `FIREBASE_APP_ID_DEV=` (developer edition).
On GitHub: open the file → pencil → paste → Commit. Or just send both IDs to Claude.

## 3. Firestore rules
Firestore Database → **Rules** → replace everything with the whole of `firebase/firestore.rules` from this repo
→ **Publish**. It is Exam Pulse's rules file unchanged, plus one new block for `xc_reports` (at the end).
If you change the rules for another app later, keep that block.

## 4. Only if reports or sign-in fail with "API key not valid / blocked"
Google Cloud console → APIs & Services → Credentials → the Android key → *Android apps* → add both package
names above with the same SHA-1.

## 5. After the first Play upload
Play Console → *Test and release → App integrity* → copy the **App signing key SHA-1** → add it to the
`com.dhruvaxtechnologies.xcosmo` Firebase app (Add fingerprint). Without it, Developer sign-in on the Play
version fails; crash reports from the Play version still work.

## Where to look
- **In the app:** Settings › About › **System health**. The developer edition shows the **Developer** section
  (sign in with sherlockadbone@gmail.com): every phone's reports, grouped by problem, with "Mark as fixed".
  On the Play version, tap the "System health" title 7 times to show it.
- **On a computer:** Firebase console → Firestore Database → `xc_reports`.
