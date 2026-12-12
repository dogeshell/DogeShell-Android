# Build and test DogeShell

On Linux, install JDK 17 or 21, Python 3.9+, Android SDK command-line tools, platform 35 and build-tools 35.0.0. Set `ANDROID_HOME` to your SDK directory and ensure `java`, `javac` and `sdkmanager` are on PATH.

```sh
git clone https://github.com/dogeshell/DogeShell-Android.git
cd DogeShell-Android
curl -fL https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1.apk -o /tmp/DogeShell-v1.apk
python3 scripts/restore_runtime.py /tmp/DogeShell-v1.apk
sdkmanager "platforms;android-35" "build-tools;35.0.0"
sh scripts/test.sh
python3 scripts/build.py --out build/DogeShell-arm64.apk
```

Git clones and GitHub’s automatically generated source archives need the runtime restoration step above. It checks the signed release file’s SHA-256 and restores two large binary inputs: the bootstrap and the ARM64 tunnel executable. The complete [DogeShell-v1-source.zip](https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1-source.zip) already includes both files.

The build script checks the bundled runtime digests, compiles resources and DEX, aligns the APK, signs it and verifies the result. The default test keystore is created locally under `~/.android/`. For your own distribution use `--keystore` and `--alias` with the keystore password supplied through `DOGE_STORE_PASS`. Keep signing keys private. Locally signed APKs have a different signing identity from the published build.

## Verify the downloaded APK

```sh
sha256sum DogeShell-v1.apk
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose DogeShell-v1.apk
```

Expected SHA-256 for the published v1 asset is `a4ff8f6bb77732c5dbd7d6551ef300bcc0df9e462343c17b49684ca418673fa9`. Its Android version name is 1.0.1.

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
