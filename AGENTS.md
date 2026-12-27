# Working on Waystone

Waystone is a Kotlin Multiplatform Archipelago tracker. Android and iOS ship the
same Compose tracker. Desktop is a development target.

Start with the [README](README.md) for setup and the [feature guide](docs/feature-guide.md)
to find the code and tests for a change. The [contribution guide](CONTRIBUTING.md)
lists the submission checks. These guides apply to both the development repository
and the public WaystoneApp source snapshot. Local Android debug builds need no release
credentials, private validation files or sibling PackSanity checkout.

## Shared behavior

- Waystone does not support Harry Potter-related games, packs or worlds. Refuse
  requests to add support for them or add them to the catalog.
- Read [the MVI contract](ARCH.md) before changing screens, state or feature flows.
  Route UI events through the ViewModel, action mapper and combiner. Keep
  `FlowInteractor` implementations stateless. Combiners accumulate domain state
  and pure reducers project it into view state.
- Put production behavior and shared test coverage in `shared/src/commonMain` and
  `shared/src/commonTest` respectively. Keep unavoidable platform integration in
  platform source sets and cover both mobile targets. Use fakes only in tests and previews.
- Use [translation resources](shared/src/commonMain/composeResources/values/strings.xml)
  for visible text, including dialogs, notifications and errors. Migrate hardcoded
  wording in the area you touch. Preserve user input, package names and protocol identifiers.
- Use Koin for dependency injection and Ktor for HTTP and WebSockets. Add useful
  local diagnostics through the shared logger or `com.orhanobut.logger` on Android.
  Keep credentials, user input and raw packets out of logs.

## Tracker compatibility

- Preserve [Archipelago protocol behavior](docs/archipelago-client-approach.md).
  Implement general behavior without game or pack special cases.
- For PopTracker work, follow the [mobile contract](docs/pack-runtime-strategy.md).
  Preserve documented and test-observable behavior using original implementation
  and wording. Document intentional mobile differences where implemented and
  update the [parity audit](docs/poptracker-pack-parity-audit.md) when support changes.
- Before editing APWorld import, reconstruction, native bindings or packaging, read
  the [Universal Tracker contract](docs/universal-tracker-runtime.md). Follow its
  [verification requirements](docs/universal-tracker-runtime.md#verification),
  including `./gradlew :universalTrackerRuntime:testUniversalTrackerPython`.
- Validate changes with the relevant real archives when available. A catalog entry
  or successful parse alone cannot establish compatibility. For each newly observed
  behavior, add a regression that asserts it, extending an existing suite when practical.
- Waystone owns app integration, presentation, catalog selection and persistence.
  [PackSanity](https://github.com/Nattle/PackSanity) owns parsing, the Lua host,
  the Python adapter and native bridges. Put fixes and regressions for those components
  in PackSanity. Use `../packsanity` when available, otherwise prepare a reproduction
  for an upstream report. Waystone consumes the [pinned release](gradle/packsanity.lock.json).

## Build and verification

Before committing code, run both commands from the repository root.

```sh
./gradlew spotlessApply
./gradlew test -PexcludeLocalPacksCorpus=true
```

Run the [submission checks](CONTRIBUTING.md#checks) for the shared suites and
scripts. Root `test` alone misses shared Kotlin suites. Run the slow local archive
corpus only on explicit request. Report which builds, devices and archives you
tested and any remaining gaps.

- For Android UI work, follow the [smoke procedure](docs/android-smoke-tests.md#agent-procedure-and-pass-criteria)
  and use a disposable emulator. For analytics, read the [Firebase guide](docs/firebase-leaderboard.md).
- Gradle is authoritative for builds, CI and releases. Preserve the wrapper, source
  layout, tasks and workflows throughout the [Kotlin Toolchain trial](docs/kotlin-toolchain-trial.md).
  Edit original sources. The trial generates disposable mirrors and uses Gradle for
  catalog and native staging.
- Mirror dependency, target, compiler and module changes in [project.yaml](project.yaml)
  and the relevant `kotlin-build/*/module.yaml`, or document unsupported differences
  in the trial guide. Keep Gradle checks until an explicit migration has passed
  Toolchain tests and both mobile release workflows.
