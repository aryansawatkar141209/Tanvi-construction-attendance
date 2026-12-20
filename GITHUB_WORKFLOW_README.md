# GitHub Actions Workflow (Tanvi Construction)

The updated workflow is at `.github/workflows/android-build.yml`. It automatically:
- Sets up JDK 21 and Gradle 9.3.1 (even if `gradle-wrapper.jar` is omitted by GitHub sync).
- Accepts Android SDK licenses and installs `platforms;android-37.0` and `build-tools;37.0.0`.
- Decodes `debug.keystore.base64` so Google Sign-In works in the built APK.
- Builds `app/build/outputs/apk/debug/app-debug.apk` and uploads it as **`tanvi-construction-debug-apk`**.

Push/sync from AI Studio to GitHub, wait for the green checkmark under **Actions**, and download **`tanvi-construction-debug-apk`** from **Artifacts**.
