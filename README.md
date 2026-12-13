# KPSS İlan

> Scans Turkish public-sector job postings that require the KPSS exam, extracts the province and score type from each one, and sends a push notification to an Android app when a posting matches the user's selection.

<!-- ![Screenshot](docs/assets/screenshot.png) -->

## Overview

A TypeScript scanner collects postings, filters them and stores them in Cloud Firestore. New records are announced through Firebase Cloud Messaging (FCM) topics. The Android app subscribes to the topics that match the chosen provinces and score types (default: Balıkesir, P94).

```
Scheduler (every 5 h) -> scanner -> Firestore "ilanlar" -> FCM -> Android app
```

The scanner can run as Firebase Cloud Functions or as a scheduled GitHub Actions workflow.

| Path | Contents |
|---|---|
| `functions/` | Scrapers, filter and notification code (TypeScript, Node 22) |
| `android/` | Android app (Kotlin, Jetpack Compose) |
| `contract/` | Extraction rules and test vectors shared by both codebases |
| `docs/` | Project brief (Turkish) |
| `firestore.rules` | Public read, restricted and validated writes |

## Key Features

- Extracts province and KPSS score type from posting text and attached PDFs.
- Sends notifications only for the provinces and score types selected in the app.
- Runs on the Firebase free plan through GitHub Actions.

## Sources

| Source | Method | Notes |
|---|---|---|
| Kariyer Kapısı | JSON API | Attached PDFs are scanned by the backend. The service blocks some foreign cloud IPs, so the Android app also scans it from the phone (WorkManager, every 3 hours and on app start). |
| Resmî Gazete | Daily PDF announcements | Today and the previous day. |
| İŞKUR | Playwright | Balıkesir public-sector listing only. Detail pages require a login, so the score type cannot be verified. Enabled with `ISKUR_ETKIN=1`; skipped in Cloud Functions. |

A posting is stored if its text mentions KPSS or a KPSS score type. The extraction rules are described in [`contract/KONTRAT.md`](contract/KONTRAT.md). Postings with more than 10 provinces, or none, are treated as nationwide.

## Tech Stack

- TypeScript, Node 22, cheerio, unpdf, Playwright, Vitest
- Firebase: Firestore, Cloud Messaging, Cloud Functions v2 (optional)
- Kotlin, Jetpack Compose, WorkManager (minSdk 26, targetSdk 35)

## Getting Started

### Prerequisites

- Node 22 and the Firebase CLI
- Android Studio with JDK 17
- A Firebase project with a Firestore database in `europe-west1`

### Firebase configuration

```bash
git clone https://github.com/felitit/kpss-job-alerter.git
cd kpss-job-alerter
cp .firebaserc.example .firebaserc   # set your project ID
npm i -g firebase-tools
firebase login
firebase deploy --only firestore
```

The composite index in `firestore.indexes.json` takes a few minutes to build after the first deploy.

### Backend

```bash
cd functions
npm install
npm test
npm run dry-run   # fetches the live sites, writes nothing
```

Run it in one of two ways.

**GitHub Actions (free Spark plan).** In the repository settings, add a secret named `FIREBASE_SERVICE_ACCOUNT` containing the service account key JSON. Optionally add the variable `ISKUR_ETKIN=1`. The workflow [`.github/workflows/tara.yml`](.github/workflows/tara.yml) runs every 5 hours and can also be started manually. GitHub disables scheduled workflows in public repositories after 60 days without activity.

**Cloud Functions (Blaze plan).**

```bash
firebase deploy --only functions,firestore
```

To run a single scan locally, set the variables listed in `.env.example` in your shell, then run `npx tsx scripts/run-scan.ts` from `functions/`.

### Android

1. Add an Android app with package name `com.kpss.balikesir` in the Firebase console.
2. Put the downloaded `google-services.json` in `android/app/` (see `google-services.json.example`).
3. Open `android/` in Android Studio and run the app. Allow notifications on Android 13 and later.

For release builds, create `android/keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Both this file and the keystore are ignored by Git.

To keep the background scan from being delayed by battery optimization:

```bash
adb shell dumpsys deviceidle whitelist +com.kpss.balikesir
```

## Usage

1. On the preferences screen, select provinces, score types and whether to include nationwide postings.
2. The list shows stored postings that match the selection.
3. Tapping a notification or a list entry opens the detail view, which links to the official application page.

## Testing

Backend:

```bash
cd functions
npm test
```

Android:

```bash
cd android
./gradlew testDebugUnitTest
```

The extraction tests in both codebases read `contract/vectors.json`, so the TypeScript and Kotlin logic are checked against the same cases.

## Implementation Notes

- Sources run independently; a failure in one does not stop the others.
- HTTP requests use timeouts and exponential backoff on 429 and 5xx responses.
- A posting ID is the first 40 hex characters of `sha256(source|source ID)` and records are written with `create()`, so duplicates are not stored.
- A lock document in `bildirimler/` prevents a notification from being sent twice.

## Roadmap / Future Improvements

- [ ] Scan PDF attachments in the on-device scanner.
- [ ] Verify the score type of İŞKUR postings.
- [ ] Restrict client writes to Firestore (for example with Firebase App Check).

## License

MIT. See [LICENSE](LICENSE).
