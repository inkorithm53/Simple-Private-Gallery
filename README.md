# Simple Private Gallery

Offline native Android photo gallery by **Sourabh Singh**.
Version 1.0.0 · GPL-3.0-only · Android 8.0+ (API 26–35 target).

## Features

- Photo grid, albums (device folders), favorites, filename search, five sorting modes and configurable grid.
- MediaStore and explicitly selected local folders (Storage Access Framework); partial photo access on Android 14+.
- Full-screen still image viewing, pinch zoom, next/previous navigation, slideshow and native animated GIF/WebP playback on supported Android versions.
- Rename, copy and move via local folder selection, and delete with Android's consent flow where required.
- EXIF details including date, camera and GPS (when available); optional share as a fresh PNG without EXIF.
- Rotate, horizontal flip and centered square crop. Export creates a separate PNG (up to 4096 pixels on the longest side).
- Local Room database for favorite and hidden album flags; light, dark and system themes.
- Optional 6–12 digit PIN and strong biometric unlock. Screenshots and task previews are blocked. The lock is an interface lock, not a vault, encryption of original files or protection against rooted devices.
- No INTERNET permission, ads, account system, analytics, network clients or cloud SDKs. App data backup is disabled.

## Format compatibility

| Format | Implementation |
|---|---|
| JPEG, PNG, BMP, static WebP | Native Android decoder |
| GIF, animated WebP | Native animation on API 28+ when supported; static preview otherwise |
| APNG | First frame/native platform dependent; dedicated APNG animation not included |
| HEIC/HEIF | Android device codec dependent, generally API 28+ |
| AVIF | Android native codec dependent, generally API 31+ |
| SVG | Bundled AndroidSVG; basic vectors, no external resolver; DTD/entities rejected |
| ICO | Embedded PNG or uncompressed 32-bit DIB fallback; other icon types may fail |
| TIFF | Baseline uncompressed 8-bit grayscale/RGB(A), contiguous strips, orientation 1, up to 8 megapixels; compressed, tiled, palette and multipage TIFF not supported by fallback |
| DNG, CR2/CR3, NEF/NRW, ARW/SR2, RAF/ORF/RW2 | Best-effort embedded EXIF thumbnail or native preview only; not a full RAW developer |
| Video | Not included in this image-only release |

A recognized file extension does not imply that every encoding within that format is supported. Unreadable files show a placeholder. Thumbnail caches are memory-only. Full still image decode and exported copies are bounded to 4096 pixels on the longest side. SVG input is limited to 4 MiB; TIFF/ICO fallback input 32 MiB. Animation is opt-in and may lose zoom while playing.

MediaStore may not index unusual formats; choose a local folder to find them. Folder access is limited to Android's local storage document providers and can be removed under Settings. Provider identity and Android permissions are checked; network-backed picker providers are rejected for direct open, import and export. An explicit share passes a URI to the app the user chooses; that recipient is outside this app's privacy boundary.

## Build

1. Install Android Studio with Android SDK Platform 35, Build Tools 35, and JDK 17.
2. Open the repository root and let Gradle sync. The first build requires internet access to download build dependencies; the installed app does not.
3. Run on Android 8+ or an emulator. To build a debug APK:
   ```sh
   ./gradlew testDebugUnitTest assembleDebug
   ```
   Windows: `gradlew.bat testDebugUnitTest assembleDebug`.
4. APK output: `app/build/outputs/apk/debug/app-debug.apk`.
5. Release: use Android Studio > Build > Generate Signed App Bundle / APK. Create and securely retain your own signing key; no production signing key is included.

## Verification

```sh
python3 scripts/check_privacy.py
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

The Android instrumentation tests require a connected device/emulator. See TESTING.md for the manual regression matrix. CI builds debug artifacts and verifies the merged manifest. The app intentionally does not request network or broad all-files access.

## Notes

- Copied images retain their original data and metadata. Sanitized sharing rasterizes the still frame to PNG and removes original EXIF, including GPS; it does not remove visible captions, watermarks or identifiable image content.
- Sharing may leave a temporary PNG in the private cache until cleared in Settings or aged out on subsequent shares. Copies are not sent automatically.
- Move first copies the file, then asks the user to confirm deleting the original. Originals are never deleted if the copy operation fails.
- Favorite and hidden status is keyed to file URI/folder; renaming or moving can change identity. Hidden albums are not hidden from other apps.
- A PIN is stored as a salted PBKDF2-HMAC-SHA256 hash. Failed unlocks are delayed within the current lock session; this is not hardware-backed brute-force protection. Clearing app data resets the app PIN and settings without deleting original media.
- System photo permission can be denied or restricted; selected local folders remain an alternative. Android and the selected destination provider control write consent.
- No app-store release or publisher signing is included.

## Author and support

Sourabh Singh  
GitHub: https://github.com/inkorithm53  
Buy Me a Coffee: https://buymeacoffee.com/inkorithm53

These links are documentation only, not network functionality inside the app.

## License

Copyright (C) 2026 Sourabh Singh. SPDX-License-Identifier: GPL-3.0-only.
See LICENSE. AndroidX, Kotlin, and AndroidSVG retain their upstream licenses. See THIRD_PARTY.md.

### GitHub APK workflow

Push the repository contents to a GitHub repository. Under **Actions → Android → Run workflow**, GitHub builds and checks a debug APK using its Android build environment. Download the `SimplePrivateGallery-debug` artifact from a successful workflow run. The debug APK is for testing, not publication; build your own signed release for distribution.
