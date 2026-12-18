# BootStick agent guide

BootStick is a single-module Android app in `app/` using Kotlin, Jetpack Compose and Material 3. It presents an image file to a USB host as a disk or CD-ROM through a root shell engine. Downloads, image inspection, manual checksums, unpacking through the system file picker and blank image creation work without root.

## Feature map

| Feature | Implementation guide |
| --- | --- |
| Drive library, search, system file picker, check, rename, delete and unpack | [Drive library and file actions](docs/features/drive.md#drive-library-and-file-actions) |
| Mount modes, multiple drives, host-visible naming, eject, and USB gadget backends | [Mounting and the USB engine](docs/features/drive.md#mounting-and-the-usb-engine) |
| USB mode changes, host eject, reinsert, reboot, notifications, Quick Settings and launcher shortcuts | [Mount state and recovery](docs/features/drive.md#mount-state-and-recovery) |
| Get ISOs catalog, search, group filters, release resolution and HTTPS links | [Catalog and download entry points](docs/features/downloads.md#catalog-and-download-entry-points) |
| Download queue, progress, pause, cancel, retry, resume, Wi-Fi and SD card settings | [Transfer, settings and recovery](docs/features/downloads.md#transfer-settings-and-recovery) |
| Published checksum discovery, automatic unpacking, finished files and notifications | [Verification and publication](docs/features/downloads.md#verification-and-publication) |
| Check an image, format detection, BIOS warning, manual checksums and unpacking | [Image inspection and unpacking](docs/features/app-and-tools.md#image-inspection-and-unpacking) |
| Blank raw and FAT32 images | [Blank image creation](docs/features/app-and-tools.md#blank-image-creation) |
| App startup, navigation, onboarding, root detection and Android intents | [App entry points and onboarding](docs/features/app-and-tools.md#app-entry-points-and-onboarding) |
| Boot guide, diagnostics, About, theme and translations | [Help and presentation](docs/features/app-and-tools.md#help-and-presentation) |

## Working in the repository

- Compose screens share `AppState`. USB and root operations go through `Engine` and `bootstick.sh`. `Downloader` owns transfer state. Follow the existing state and service boundaries. [AppState](app/src/main/java/dev/aasim/bootstick/MainActivity.kt), [Engine](app/src/main/java/dev/aasim/bootstick/Engine.kt), [Downloader](app/src/main/java/dev/aasim/bootstick/Downloader.kt)
- Image formats and BIOS detection have shell and Kotlin implementations. Update both and check their shared fixtures when those rules change. New UI strings belong in the base resources and all translations. [Image rules](docs/features/app-and-tools.md#image-inspection-and-unpacking), [Contribution guide](CONTRIBUTING.md#how-we-keep-things)
- The app supports Android 8 and newer (`minSdk 26`). The build uses JDK 26 and Android SDK platform 37. CI runs the two shell suites, JVM unit tests and the debug build. The tag-triggered release workflow verifies the version, runs the tests and publishes the signed APK and its checksum. [Build configuration](app/build.gradle.kts), [CI](.github/workflows/ci.yml), [Release workflow](.github/workflows/release.yml)

Run the relevant checks from the repository root.

```sh
sh test-kind.sh
sh test-engine.sh
./gradlew testDebugUnitTest assembleDebug
```

Real USB enumeration, host eject, replug, reboot recovery and firmware boot need a supported rooted phone and a USB host to verify. Record the phone, Android version, kernel and host when reporting device results. [Device QA and remaining coverage](docs/bootstick-qa.md)
