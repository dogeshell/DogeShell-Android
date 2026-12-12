# Build and test DogeShell

Use Linux with JDK 17, Gradle 8.9, Android SDK platform 35 and build-tools 35.0.0. The Gradle build resolves Google Mobile Ads, UMP and their Android resources.

```sh
git clone https://github.com/dogeshell/DogeShell-Android.git
cd DogeShell-Android
curl -fL https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1.apk -o /tmp/DogeShell-v1.apk
python3 scripts/restore_runtime.py /tmp/DogeShell-v1.apk
sh scripts/test.sh
gradle :app:assembleDebug :app:assembleRelease
```

The complete source release ZIP already includes the two large runtime assets. Debug builds use Google’s test ad unit IDs. The release build uses production unit IDs and produces an unsigned APK under `app/build/outputs/apk/release/`. Align and sign it with your own Android signing key. Verify the published APK with `apksigner verify --verbose --print-certs DogeShell-v1.apk`. GitHub displays the SHA-256 of each release download.

## Test coverage

`sh scripts/test.sh` checks workspace boundaries, file edits, project scaffolding, the static server, 50 Developer Lab actions, package-index fallback and native-tool repair. For a decoded APK round trip, install Apktool 3.x and Android build tools on PATH, set `ANDROID_JAR` to the platform’s android.jar and run `bash tests/apk-editor-integration.sh`. Set `ANDROID_SERIAL` to an attached test device for the install-and-launch check.

## Source layout

| Directory | Contents |
| --- | --- |
| `app/src/main/java/dev/dogeshell/` | Android UI, terminal sessions, hosting, AI provider integration, APK Studio and inspection tools |
| `app/src/main/assets/` | Bundled Linux bootstrap, fonts and scripts |
| `app/src/main/jniLibs/` | ARM64 native runtime and tunnel executable |
| `vendor/` | Terminal emulator and view components, native PTY source and notices |
| `scripts/` and `tests/` | Build commands and regression tests |
