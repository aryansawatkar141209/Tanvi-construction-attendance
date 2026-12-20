# GitHub Actions Workflow (Tanvi Construction)

The workflow file is ready at `.github/workflows/android-build.yml`.

To run it on GitHub:
1. Push/sync this project from AI Studio to your GitHub repo (`aryansawatkar141209/Tanvi-construction-attendance`).
2. If AI Studio rejects pushing `.github/workflows/android-build.yml` due to missing `workflow` permission, open `.github/workflows/android-build.yml` directly on GitHub, tap **Edit**, replace its contents with the YAML below, and tap **Commit changes**.
3. Open the **Actions** tab on GitHub, wait for the green checkmark, and download **`tanvi-construction-debug-apk`** from **Artifacts**.

```yaml
name: Build Android APK
on: { push: { branches: [main, master] }, workflow_dispatch: {} }
permissions:
  contents: read
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "21"
      - name: Accept SDK licenses
        run: |
          SDKMGR="$(command -v sdkmanager || echo "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager")"
          if [ -x "$SDKMGR" ]; then yes | "$SDKMGR" --licenses || true; fi
      - name: Prepare debug keystore
        run: |
          if [ ! -f debug.keystore ] && [ -f debug.keystore.base64 ]; then
            base64 -d debug.keystore.base64 > debug.keystore
          fi
      - uses: gradle/actions/setup-gradle@v4
      - name: Build Debug APK
        run: |
          chmod +x gradlew
          ./gradlew :app:assembleDebug --stacktrace
      - uses: actions/upload-artifact@v4
        with:
          name: tanvi-construction-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
```
