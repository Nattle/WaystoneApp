# Component sources and notices

Waystone's application code is distributed under [GPL version 3 only](LICENSE).
Dependencies retain their own terms. The application’s license screen includes runtime
notices. Keep the notices with redistributed builds.

| Component | Source and build inputs |
| --- | --- |
| PackSanity 0.2.1 | [Source and build scripts](https://github.com/Nattle/PackSanity/tree/v0.2.1), [artifact checksums](gradle/packsanity.lock.json) |
| PopTracker 0.36.0, luaglue and Lua | [PackSanity notices](https://github.com/Nattle/PackSanity/blob/v0.2.1/THIRD_PARTY_NOTICES.md) and [native modifications](https://github.com/Nattle/PackSanity/blob/v0.2.1/native/vendor/poptracker/README.md) |
| Archipelago 0.6.8 and bundled worlds | [Pinned source](https://github.com/ArchipelagoMW/Archipelago/tree/54803be064fc7e80c4628777ed0b46a9390f255f), [catalog assembly](universalTrackerRuntime/tools/stage_catalog.py) |
| Universal Tracker 0.3.10 | [Upstream release](https://github.com/FarisTheAncient/Archipelago/releases/tag/Tracker_v0.3.10) and [PackSanity integration](https://github.com/Nattle/PackSanity/tree/v0.2.1/python) |
| CPython and Python dependencies | [Mobile build inputs](https://github.com/Nattle/PackSanity/tree/v0.2.1/python), [desktop inputs](desktopApp/ut-python.lock.json) |
| Kotlin and Android dependencies | [Gradle catalog](gradle/libs.versions.toml), [shared build](shared/build.gradle.kts), [Android build](androidApp/build.gradle.kts) |

Catalog links to separately downloaded packs do not grant rights to redistribute
those packs. Check the license of each additional archive before bundling it.
