# BootStick QA follow-up · 17 December 2026

This is the follow-up to the [original audit](bootstick-review.md). Tests used a Motorola ThinkPhone on Android 14, kernel 5.10.218, KernelSU and enforcing SELinux, connected to macOS. The UI tests ran in an isolated debug package. The original release remained installed.

## Physical device results

| Test | Observed result |
|---|---|
| Disposable images in ADB's temporary folder | The host enumerated drives but could not read them. Kernel logs showed SELinux read denials. Repeated from shared Downloads with no policy changes. |
| Read-only disk and optical drive together | macOS mounted a 64 MB FAT32 image and a 900 KiB ISO simultaneously over USB. Both reported read-only media and volumes. The ISO test file was readable. Both image hashes were unchanged after detach. |
| Drive search and mount sheet | Searching for the temporary folder isolated both test files. The sheet showed the source folder, disk mode choices and USB reconnect warning. |
| Writable FAT32 | Mounted via the QA app. macOS wrote and read a marker. The marker persisted in the backing image after safe eject and was readable after using Mount last image. |
| Computer eject | Reproduced stale Mounted status with an empty kernel LUN. After adding observation while USB is configured, the retest displayed Ejected by the computer and Re-insert now within the nine-second check window. |
| Catalog and download | Verified corrected UTF-8 display, searched for netboot.xyz and completed a 3,088,384-byte transfer. The app reported no published checksum. Tools produced the same SHA-256 as Android sha256sum. This establishes local digest consistency only. |
| Engine file operations | The scan listed both images, including the sub-MiB ISO. A temporary put and commit produced the expected five bytes. |
| Cleanup | Removed the separate QA package, fixtures and test download. Confirmed the original package remained, mass storage was unlinked and USB returned to ADB. |

## Regression coverage

Run `sh test-kind.sh`, `sh test-engine.sh` and `./gradlew test assembleDebug assembleRelease lintDebug`. Both shell suites and all 15 JVM tests passed. Lint reported 0 errors and 19 warnings. Release output is unsigned without release credentials.

The new tests exercise mode-write and eject failures, duplicate path representations, drive verification, optical signatures, unavailable device capabilities, filename-specific checksums, Content-Range validation and inconsistent resume offsets. The shell suites are included in CI and release workflows.

## Remaining coverage and tradeoffs

- Device tests exercised intermediate QA builds. The final download publication refactor, translated wording and Tools path adjustments received build and automated checks only.
- A strong ETag and matching byte ranges are required to resume. Existing partial files from version 1.0 use different filenames and may require manual cleanup. Completed images remain in place.
- Host eject checks run every five seconds while the app is visible and every thirty seconds in the background while USB is configured. Battery use has not been measured.
- The phone's configfs path was tested. Legacy android_usb, removable SD cards, different vendors, other Android versions, Windows/Linux hosts, actual firmware boot, cable replug and reboot recovery still need hardware testing.
- Live tests did not cover a deliberate bad checksum, simultaneous same-name transfers, forced termination, low storage or a server changing content during resume. Unit checks cover selected validation rules only. Images without a published checksum remain available with a warning.
