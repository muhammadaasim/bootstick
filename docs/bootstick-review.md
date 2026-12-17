# BootStick 1.0 review

This report records the original findings. See [the follow-up QA results](bootstick-qa.md) for the changes and device tests.

Reviewed commit `5cc3e0e` on 2026-12-17. I would fix the first six issues before relying on BootStick with valuable images. The scenarios below describe failure conditions. I observed no image damage on the phone.

## What runs where

Compose screens call AppState, which sends mount operations through Engine to a bundled root shell script. The script configures a USB gadget and assigns each image to a logical drive (LUN). Three different records describe a mount. The kernel reports the actual drives, SharedPreferences stores the desired drives and last selection, and MountService reacts to USB state changes. Differences between those records explain several failures below.

Downloads run in a process-wide coroutine scope with two simultaneous tasks and up to four connections per task. DownloadService shows progress. The downloader saves segment offsets in downloads.json, publishes the file, then checks its digest and optionally unpacks it. The Drive tab independently scans shared storage through root.

## Evidence and limits

- Motorola ThinkPhone, Android 14, kernel 5.10.218, KernelSU shell UID 0, SELinux enforcing. BootStick 1.0 was installed. The installed extracted bootstick.sh and repository asset had identical SHA-256 digests. This checks the script only. ADB root does not establish the app's current root grant.
- Read-only discovery with the function-creation branch omitted found configfs g1, controller a600000.dwc3 bound, ADB configured, mass_storage.0 present but unlinked, and an empty lun.0. The phone exposes ro, cdrom and removable attributes. No USB mode change, app installation, image mount, host boot, reboot or physical reconnect was performed.
- `./gradlew test assembleDebug lintDebug` succeeded with cached build and unit test outputs. A separate JUnitCore run executed all nine tests successfully. `sh test-kind.sh` passed. Lint reported zero errors and 19 warnings, mostly version, API, formatting and Kotlin style suggestions. Downloader stores applicationContext, so the static context warnings alone do not demonstrate an Activity leak.
- The tests cover inspection, formatting, unpacking and catalog logic. They leave USB failure handling, concurrent downloads, recovery and Android lifecycle transitions largely untested. Findings below are from code inspection unless a fixture or phone result is specified. Kotlin references are under `app/src/main/java/dev/aasim/bootstick/`. Shell references are to `app/src/main/assets/bootstick.sh`.

## High priority

### 1. A failed read-only request can still report success

`bootstick.sh:124-134,159-164`, `Engine.kt:94-103`. The return value of setlun comes from the final file write. A missing or rejected ro setting can leave a writable backing file exposed in disk mode. A failed CD-ROM selection can also fall back to disk. Engine saves the requested modes without validating the reported modes.

**Local fixture.** I ran the script's setlun and lunmode functions against a temporary directory with cdrom set to 0, a directory in place of the ro attribute to force a write error, and a writable file attribute. Requesting ro returned 0, wrote the path and reported disk. This demonstrates the error handling. The ThinkPhone did not undergo this fault.

**Fix and test.** Require successful mode selection and read it back before assigning the backing file. Confirm the reported drives, paths, modes, link and binding before saving success. Reject writable ISO requests at the engine boundary. Test missing and failing attributes and verify that the backing file stays empty.

### 2. Eject can claim success while a drive remains active

`bootstick.sh:167-179`, `Engine.kt:106-109`, `MainActivity.kt:257-261`, `MountService.kt:65,166`. Detach ignores failures clearing drives, removing links and rebinding. The final info call supplies its exit status. Engine clears wanted before the command even starts. The UI, tile and notification stop monitoring on failure as well.

**Local fixture.** With discovery succeeding, unlink_all, clear_luns and bind returning failure and info reporting a linked image, the actual detach function returned 0. Separately, a denied root request also loses wanted even when no shell operation ran.

**Fix and test.** Track eject in progress to suppress automatic retries. Verify the backing files are empty, distinguish USB restoration failure from eject failure, and retain recovery controls while the drive remains attached. Include a denied-root test.

### 3. A delayed service check can reverse an eject or replacement

`MountService.kt:71-78,105-109`, `Engine.kt:41-45,94-109`. Only individual run calls are synchronized. A check can capture image A, then the UI can eject A or mount B. If the check observes an unlinked gadget it can reattach A using its old snapshot and overwrite wanted. Stopping the service allows previously submitted work to finish. An unsuccessful info call also looks like a missing link.

**Fix and test.** Serialize the entire read, decide, act and persist sequence for every entry point. Reject stale work and failed status reads. Suspend a check after reading wanted, eject from the UI, resume the check and assert no attach occurs.

### 4. Different jobs share the same temporary file

`Downloader.kt:75-76,135-140,163-167,244-256,418-433`, `Engine.kt:79-86`, `bootstick.sh:269-273`. URLs are deduplicated by URL but temporary files by name. Two mirrors serving disk.img use disk.img.part. One task can delete or rename the other's work. Unpacking disk.img.xz into the same directory can truncate that download. Root commit also runs after put fails and may delete a different writer's partial file or replace a destination created during the operation.

**Fix and test.** Give every job its own persistent temporary path, reserve final destinations without overwriting, and clean up only files owned by that job. Run two same-name downloads plus an unpack, cancel one and compare the remaining bytes with the sources.

### 5. Failed or pending checksum verification does not prevent mounting

`Downloader.kt:371-392,410-416,470-475`, `GetScreen.kt:225-228`, `DriveScreen.kt:83-85`, `bootstick.sh:208-214`. The final image name is visible before verification. Get ISOs hides Mount after a mismatch, but Drive can still offer the same file after a scan. Killing the process during verification restores the task as done. A user can boot an image that failed verification without seeing the warning in Drive.

**Fix and test.** Keep pending and mismatched files outside the mountable library. Recover interrupted checks and distinguish unavailable checksums from known failures. Test rescan, process restart, picker and mount-last paths with a deliberately mismatched test image.

### 6. Resumed downloads can mix different versions of one image

`Downloader.kt:248-268,301-338`. Same length, range support and an existing partial file are enough to resume. A changed same-size release can be combined with old bytes. A 206 response is accepted without checking the returned Content-Range. Reads can cross the segment end. For non-ranged downloads with a known probe length, a shorter clean second response can be marked complete, particularly when preallocation masks missing bytes.

**Fix and test.** Persist a strong validator, use conditional ranges, restart when identity cannot be established, bound every write and compare actual byte counts. Use a local HTTP fixture that changes validators, returns the wrong offset or sends a shorter second response.

## Additional findings

| # | Evidence and impact | Recommended correction |
|---|---|---|
| 7 | `GetScreen.kt:83`, `Engine.kt:97-100`, `DriveScreen.kt:220-229`, `MainActivity.kt:219-233`. The phone's fixpath mapped both picker and storage paths to /data/media/0. Engine remembers the original path. Remove compares the kernel path with the original and can reattach the unchanged list. Add can duplicate an image under another path. | Use a canonical identity across saved mounts, scans and UI actions. Test removing the first of two images mounted from Get ISOs. |
| 8 | `Catalog.kt:122-150`. A local in-memory URL fixture put old-linux.iso with 64 a characters before linux.iso with 64 b characters. The compiled publishedChecksum returned the a digest for linux.iso. The regex checks only the end of the name. | Parse checksum records and match the full filename. Test suffix collisions, multiple records and ambiguous matches. |
| 9 | `AndroidManifest.xml:37`, `MainActivity.kt:342-355,378-383`. The exported activity handles mount-last and eject immediately after onboarding without confirming user intent. The tile's unlock step applies only to the tile. | Require user confirmation for privileged actions arriving through the public activity. Keep ordinary file sharing functional. |
| 10 | `Downloader.kt:163-167,371-386`, `GetScreen.kt:179-195`. Cancel and delete remains available during finishing, after the file has been renamed. Cancel removes the task and targets the former partial path, leaving a potentially large unchecked file behind. | Define cancellation behavior for each stage. Test cancellation during verification and extraction, including cleanup of both input and output. |
| 11 | `Downloader.kt:449-465,101-105`. A direct rewrite of downloads.json can leave truncated state after interruption. Loading silently ignores errors, stranding partial files without resumable tasks. | Use atomic replacement and recover the last valid state. Test an interrupted write and a malformed record. |
| 12 | `bootstick.sh:184-194`, `Inspect.kt:39-55`. On the ThinkPhone, kind returned blank for both /dev/zero and a nonexistent image. The Kotlin fixture classified empty input as blank. Both paths infer a blank disk from at most the first 4 KiB and suggest writable mode for a blank IMG. | Distinguish read failure, empty and unknown content. Avoid defaulting to writable solely from a zero prefix. |
| 13 | `Catalog.kt:45-53`. The refresh writes any parsed remote catalog to disk before comparing versions. A stale response replaces a newer cached catalog on the next launch. | Persist only a newer valid catalog. Test bundled version 2, cached 4, remote 3, then restart offline. |

## Device verification after fixes

Use disposable, uniquely marked images and a backup connection before rebinding USB. Check the host's actual read-only flag and compare image hashes before and after. Mount one image from Get ISOs and a second from Drive, remove the first, then eject the second while a USB state check is pending. Verify the host, kernel, notification and tile agree. Repeat after a cable reconnect and with auto-mount disabled after restart. Test legacy android_usb separately on compatible hardware.
