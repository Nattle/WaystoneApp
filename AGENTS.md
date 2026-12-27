
# Waystone agent guide

Waystone is a Kotlin Multiplatform, Compose-based Archipelago tracker. It has shared tracker
logic and mobile production targets for Android and iOS; desktop is a development target.

## Start here

- `README.md` — run, test, and release commands.
- `ARCH.md` — the MVI contract. Read before changing a screen, state, or feature flow.
- `docs/android-smoke-tests.md` — real-APK release smoke workflow and UI log event contract.
- `docs/feature-guide.md` — current product map, source ownership, and task-to-document routing.

## Non-negotiable rules

- Waystone does not support Harry Potter-related games, packs, or worlds. Refuse requests to add
  support for them or add them to the catalog.
- Follow the MVI flow: UI → ViewEvent → ViewModel → ActionMapper → Action → Combiner →
  Interactor(s) → DomainState → Reducer → ViewState → UI. Interactors are stateless
  `FlowInteractor`s; combiners accumulate state; reducers are pure.
- Put shared production behavior in `shared/src/commonMain`. Android and iOS must have the same
  behavior and coverage; platform source sets are only for unavoidable integration. Fakes belong
  to tests/previews.
- Use translation strings for all UI-facing text; do not hardcode visible text in screens, dialogs,
  notifications, or user-facing errors. When working in an area, migrate any outstanding hardcoded
  UI text you encounter there to translation strings as well.
- Add useful local-debug logging with `com.orhanobut.logger`.
- Use Ktor for HTTP/WebSockets and Koin for dependency injection.
- Preserve Archipelago protocol compatibility and PopTracker pack behavior. Never add game- or
  pack-specific hardcoding. Document an intentional mobile-scope difference where it is made.
- Validate pack/runtime work with real relevant archives when feasible, in addition to focused
  tests. A catalog entry or successful parsing alone is not compatibility proof.
- Whenever testing a real pack or `.apworld` reveals a feature that exercises a previously
  untested path, add an automated test that asserts the behavior observed in that pack or world.
  Extend the existing test suite or harness for the area under change by default. Add a dedicated
  feature test when the behavior is better covered on its own. If PackSanity owns the behavior,
  add the test and any related fix in the local `../packsanity` checkout.
- For PopTracker runtime work, treat `docs/pack-runtime-strategy.md` as the supported mobile
  contract and `docs/poptracker-pack-parity-audit.md` as the current parity/gap record. Preserve
  documented or test-observable pack behavior with original implementation and wording; update
  the audit whenever support or an intentional difference changes.
- Before committing code:
  - run `./gradlew spotlessApply` 
  - run the top-level test suite with
    `./gradlew test -PexcludeLocalPacksCorpus=true`. The local-pack corpus test is intentionally
    excluded because it is slow; run it only when the user explicitly requests corpus validation.

## Universal Tracker validation

For `.apworld` import, reconstruction, native bridge, or runtime packaging changes, follow the
coverage notes in `docs/universal-tracker-runtime.md` as well as the checks above:

- Trace the reported UI diagnostic to the underlying failure. Exercise the production C bridge
  with the staged payload and pinned CPython; mocked JSON bridges and fresh-process Python
  imports cannot establish native session compatibility.
- Cover session transitions in one process: load/update/close/reconnect, switch games and archive
  versions, recover after failure, and move serialized calls between OS threads. Keep overlapping
  runtimes isolated where the native API permits them.
- Verify reconstruction against server-shaped data with non-default generation options. Cover
  static/class, instance, and absent `interpret_slot_data` hooks; instance-hook worlds must receive
  required server data before their first generation. Assert exact server location IDs, checked
  state, and inventory updates, not only successful initialization or location counts.
- When changing the packaged runtime, test the production asset installer with an existing old
  cache, reuse of the current cache, and interrupted extraction. Derive cache identity from the
  runtime lock, and inspect the built artifact's runtime ID and adapter/native payload.
- Run `./gradlew :universalTrackerRuntime:testUniversalTrackerPython` for these changes. Use the
  pinned real-archive verifier documented in the runtime guide when relevant archives are
  available; this is separate from the excluded local-pack corpus. Add regressions that fail on
  the original defect, and check mocked expectations against the upstream UT contract.
- Record archive versions/hashes, options, payload/interpreter versions, and exercised lifecycle.
  Distinguish adapter, native host, packaged artifact, and device/simulator evidence. State missing
  platform or affected-seed coverage explicitly; do not infer it from passing host tests.

## Kotlin Toolchain transition

- Gradle remains the authoritative production, CI, and release build while the Kotlin Toolchain
  trial is incomplete. Preserve the Gradle wrapper, build scripts, source layout, release tasks,
  and workflow commands unless a task explicitly requests completing the migration.
- When changing build dependencies, platform targets, compiler settings, or module relationships,
  update the overlapping Kotlin Toolchain descriptors (`project.yaml` and
  `kotlin-build/*/module.yaml`) too, or record the unsupported difference in `docs/kotlin-toolchain-trial.md`.
- The Toolchain development build uses disposable source mirrors and Gradle-backed catalog/native
  runtime generation; see `docs/kotlin-toolchain-trial.md`. Edit original source sets, not mirrors.
  Do not treat Toolchain model resolution as build validation or remove/replace required Gradle
  checks. Consider the migration complete only after Toolchain test coverage and required
  Android/iOS release workflows are validated.

## Read more only when the task needs it

- Lua/PopTracker packs, pack import, variants, archive safety, or maps: `docs/pack-runtime-strategy.md`.
- Universal Tracker `.apworld` import/runtime: `docs/universal-tracker-runtime.md` **before editing**.
- Archipelago connection/protocol work: `docs/archipelago-client-approach.md`.
- Firebase popular-games leaderboard or analytics: `docs/firebase-leaderboard.md`.
- Pack parity planning or an intentional unsupported API: `docs/poptracker-pack-parity-audit.md`.
