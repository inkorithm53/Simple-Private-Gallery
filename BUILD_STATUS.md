# Build and verification record

- SDK Platform 35 and Build Tools 35.0.0 acquired; Gradle 8.9 acquired and wrapper generated.
- Source Android manifest privacy allowlist: passed. No INTERNET, ACCESS_NETWORK_STATE, or MANAGE_EXTERNAL_STORAGE permission. Backup disabled, content provider private.
- Android resources: AAPT2 compile passed.
- Core source: compiled against Android API 35 and actual Room, DocumentFile, ExifInterface and AndroidSVG libraries using Kotlin 1.9.23.
- All main Kotlin source including Compose UI: standalone Kotlin/Compose compilation passed with Kotlin 1.9.23 and Compose compiler 1.5.13, against downloaded Android API and library classes. Two nonblocking deprecation warnings for ArrowBack icons.
- TIFF/ICO smoke tests: passed both TIFF byte orders, grayscale inversion, unsupported compression, malformed/truncated inputs, ICO DIB pixels and bounds checking.
- Six JUnit tests passed in a standalone JVM run: image-extension recognition/rejection, RAW subset, TIFF endian/grayscale/invalid inputs, and ICO pixels/bounds.
- Full Gradle build: initial plugin resolution failed in the environment. A later attempt was able to fetch dependencies but was stopped during prolonged build-plugin dependency resolution; it never reached APK packaging. Standalone compilation is not a replacement for a full build, including Room code generation, final resource linking, merged manifest inspection, signing and packaging.
- No APK produced. No emulator or physical Android device was available for instrumentation, installation tests or real codec testing. The included workflow is intended to perform the complete Gradle build and final APK permission check on GitHub; its run has not been observed here.

Build versions in the distributable project: Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, compile/target API 35, minimum API 26. The standalone compiler check used a different compiler version as described above.
