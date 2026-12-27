# Compose screenshot testing

Waystone uses Android's experimental Compose Preview Screenshot Testing plugin for visual
regression coverage of major Android UI changes. The plugin renders previews on the host JVM;
it does not need an emulator or a connected device.

This is intentionally an Android-only test layer. The tool does not support KMP's iOS or desktop
targets, so shared UI behavior still needs its normal shared tests and platform validation.

## What is covered

`androidApp/src/screenshotTest/kotlin/dev/nattle/waystone/WaystoneScreenshotTests.kt` contains
the deliberately stable, major-surface snapshots:

- the game catalog with five mocked games;
- out-of-game settings, pack setup, and server connection;
- the Google approval-test map, checks, items, and pack-settings views.

The Google approval fixture supplies the map asset, locations, items, and pack setting used by the
in-game captures. Keep that fixture small and deterministic; it is a visual-test fixture, not a
game-specific production behavior.

## Run the suite

Generate or intentionally replace the approved reference images:

```shell
./gradlew :androidApp:updateDebugScreenshotTest
```

Validate current rendering against committed references:

```shell
./gradlew :androidApp:validateDebugScreenshotTest
```

References are written to `androidApp/src/screenshotTestDebug/reference`. Commit the generated
PNGs whenever an intended UI change is approved. A failed validation writes an HTML comparison
report under `androidApp/build/reports/screenshotTest/preview/debug/index.html`.

## Adding a screenshot

Add a deterministic `@PreviewTest` + `@Preview` composable under
`androidApp/src/screenshotTest/kotlin`. Use fixed mock state and explicit preview dimensions; do
not depend on network calls, system time, device storage, or an Archipelago server. Run the update
task, inspect the new image, commit it with the composable, then use the validation task in local
development and CI.

Compose Preview Screenshot Testing is experimental and currently configured with
`com.android.compose.screenshot` `0.0.1-alpha15`. Check the Android documentation when updating
AGP, Kotlin, Compose, or the screenshot plugin.
