# Firebase leaderboard setup

Android keeps its existing `AndroidGameAnalytics` Firebase implementation. The iPhone app uses a
small equivalent Apple Firebase adapter: Analytics records `game_started`, and Firestore reads the
same aggregate `leaderboards/current` document. Each event includes an anonymous SHA-256 `run_key`
derived from the Archipelago seed name, team, and server-assigned player number. BigQuery counts
distinct keys per catalog game, so reconnects and separate devices connected to the same slot count
once. The key contains no reversible slot identifier. There is no public contribution endpoint or
Waystone-hosted service to operate.

The default Google-enabled Android build activates the Google Services plugin automatically when
`androidApp/google-services.json` exists. Both that file and
`iosApp/iosApp/GoogleService-Info.plist` are ignored. Supply your own Firebase
client configuration to enable the service. Firestore Security Rules control access.

The `-PgooglePlayServices=false` Android distribution excludes Firebase, Google Play services,
and Play Billing at compile time, ignores any local `google-services.json`, and does not record
contributions or fetch the leaderboard. Its diagnostics remain local.

## Console setup

1. Create or select a Firebase project on the Blaze plan and enable Google Analytics. Scheduled
   functions and BigQuery require billing, though both have no-cost allowances.
2. Register the production Android app ID `dev.nattle.waystone` and the debug Android app ID
   `dev.nattle.waystone.dev`. Download an Android configuration containing both clients and save it
   as `androidApp/google-services.json` (with no filename suffix). The Google Services plugin
   selects the matching client for each build variant. Register the iOS bundle ID
   `dev.nattle.waystone` and save its configuration as `iosApp/iosApp/GoogleService-Info.plist`.
3. Open **Build → Firestore Database**, create a production-mode database, and choose a location.
4. Open **Project settings → Integrations → BigQuery → Link**, enable Google Analytics export, and
   choose a dataset location. The first Analytics tables can take until the next daily export to
   appear.
5. In BigQuery, note the generated dataset ID, normally `analytics_PROPERTY_ID`. The full value used
   below is `PROJECT_ID.analytics_PROPERTY_ID`.

## CLI deployment

From the repository root:

```sh
npm install --prefix functions
npx firebase-tools login
npx firebase-tools use --add
npx firebase-tools deploy --only firestore:rules,functions
```

The first deploy prompts for `ANALYTICS_DATASET`; enter the full value from step 5. The CLI saves it
to `functions/.env.PROJECT_ID`, which is intentionally ignored by Git.

The deployed second-generation function uses the Compute Engine default service account
`PROJECT_NUMBER-compute@developer.gserviceaccount.com`. If the hourly function logs a BigQuery
permission error, grant that account **BigQuery Job User** on the project and **BigQuery Data
Viewer** on the Analytics dataset. Avoid broader Editor/Admin roles.

## Verification

1. Build Android with `./gradlew :androidApp:assembleDebug`, and build the `iosApp` scheme in Xcode.
2. On each platform, connect successfully to a curated game. In Analytics DebugView, verify a
   `game_started` event with `game_id` and opaque `run_key` parameters. Reconnect and connect a
   second device to the same slot; the aggregate must remain one run.
3. After Analytics has exported an `events_*` table, run `aggregateLeaderboard` from the Google
   Cloud console or wait for its hourly schedule.
4. Confirm Firestore contains `leaderboards/current` with `games` and `updated_at`, then open
   **Popular games** in the app.

`aggregateLeaderboard` is an hourly Cloud Functions for Firebase scheduled function. It uses the service account supplied by the managed runtime, queries the Analytics export, and writes one read-optimized document at `leaderboards/current`. The mobile app never receives BigQuery or service-account credentials.

Both clients log `game_started` only after a successful online Archipelago connection using a
catalog repository ID and a server-provided seed name. Offline sessions and manually imported packs
are intentionally excluded. Contributions are enabled by default and can be disabled in app
settings. Because the aggregate now requires `run_key`, historical pre-change raw event totals are
intentionally not included after deployment.

## SDK security baseline (November 2026)

Android uses Firebase BoM 35.1.0 (Firestore 27.1.0). The Kotlin Toolchain Android descriptor
reads that same catalog alias. iOS requires Firebase Apple SDK 13.1.1 or newer within major 13;
commit Xcode's regenerated `Package.resolved` alongside the project requirement. Firebase
13.1.1 removes compromised CA certificates from Firestore's embedded trust store:
https://github.com/firebase/firebase-ios-sdk/releases/tag/13.1.1.

The Functions project uses Firebase Admin 14.5.0, Functions 7.4.0, BigQuery 9.6.1 and
TypeScript 7.0.2. Its deployment runtime remains Node 22. TypeScript now requires the explicit
`rootDir: src` to preserve the deployed entry point `lib/index.js`. Update the npm lock as well
as the version ranges so patched transitive dependencies are deployed. Validate from a clean
install with Node 22 using `npm ci`, `npm run build`, and `npm audit` in `functions/`.
SDK updates do not deploy the function; deployment remains a separate operation.

Validated with `./gradlew spotlessApply test -PexcludeLocalPacksCorpus=true`, Google-enabled
Android debug assembly and lint, a full no-Google debug rebuild, and an unsigned Xcode Debug
build for generic iOS devices. Gradle dependency insight resolves Firestore 27.1.0. Node 22
clean installation, compilation, the scheduled v2 export contract and `npm audit` pass (zero
findings). The shared native build also required replacing a JVM-only `putIfAbsent` call with
common Kotlin `getOrPut`, preserving first-match location lookup. No simulator/device session,
live Firebase verification, Functions deployment or release was performed. This Mac's outdated
CoreSimulator service prevents simulator testing.
