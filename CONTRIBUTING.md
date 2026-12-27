# Contributing to Waystone

Use the Gradle wrapper, a JDK, Python 3.13 and the Android SDK. iOS builds need
macOS and Xcode. See the [README](README.md) for launch commands and the
[feature guide](docs/feature-guide.md) to locate a change.

Keep shared behavior in `shared/src/commonMain`. Follow [the MVI contract](ARCH.md)
and use translation resources for visible text. Put platform integration in the
corresponding platform source set. Add a regression test with an original minimal
fixture. Avoid committing player data, downloaded packs or service configuration.

Report parser, Lua host and Python adapter defects to
[PackSanity](https://github.com/Nattle/PackSanity). Include versions, archive hashes
and steps to reproduce. Keep application integration and presentation tests here.

Before submitting, run the following checks.

```sh
./gradlew spotlessApply
./gradlew test :shared:jvmTest :shared:testAndroidHostTest -PexcludeLocalPacksCorpus=true
python3 -m unittest discover -s scripts -p 'test_*.py'
python3 scripts/check-public-source.py
```

For APWorld changes follow the [runtime checks](docs/universal-tracker-runtime.md#verification).
For pack changes check [the supported mobile behavior](docs/pack-runtime-strategy.md).
Describe the devices and archive versions exercised and list any checks you could not run.
