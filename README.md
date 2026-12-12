# DogeShell for Android

Run Bash on your phone, preview a website in your browser, or edit and sign a test build of your own Android app. DogeShell combines a terminal, touch-friendly file manager and APK Studio in one workspace.

[![Download signed Android APK](https://img.shields.io/badge/Download%20APK-Android%20ARM64-196942?style=for-the-badge)](https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1.apk)  
[Release notes and download](https://github.com/dogeshell/DogeShell-Android/releases/tag/v1) · Android 8+ · ARM64 · app version 1.1.0

[![Join DogeShell on Telegram](https://img.shields.io/badge/Join_DogeShell-Telegram-1677A7?style=for-the-badge&logo=telegram&logoColor=white)](https://t.me/dogeshell)

## First five minutes

1. Download the APK above. Open it on your phone and tap **Install**. If Android asks, allow installation from the browser or file manager you used.
2. Open DogeShell in the **main personal profile**. Let the Linux workspace finish setup. If you already use Termux, use a spare phone for DogeShell. Both use the same Android package ID, and uninstalling an app removes its private data.
3. Tap **Tools → Local website**. Keep the starter folder `site` and port `8080`. Start the server and tap **Open local website**.
4. In **Files → site**, open `index.html`, choose **Edit text**, change the heading and save. Refresh the browser to see your change. Tap **Tools → Stop server** when finished.

## Pick a workflow

| What you want to do | Where to begin |
| --- | --- |
| Run Bash, split the screen, or customize the key row | [Terminal, files and style](docs/WORKSPACE.md#terminal-and-files) |
| Start a Python or Node.js project and run its tests | [Projects and packages](docs/WORKSPACE.md#projects-and-packages) |
| Preview HTML on your phone or share it with a tester | [Local hosting, tunnels and VPN](docs/HOSTING.md) |
| Ask an AI provider to edit selected project files | [AI-assisted coding](docs/WORKSPACE.md#ai-assisted-coding) |
| Decode, edit, rebuild and install a standalone APK | [APK Studio walkthrough](docs/APK-STUDIO.md) |
| Inspect archives, binaries, text or a project directory | [Developer Lab](docs/WORKSPACE.md#developer-lab) |
| Compile DogeShell or run the test suite | [Build and test](docs/BUILD.md) |
| Resolve a setup, package mirror or signing error | [Troubleshooting](docs/TROUBLESHOOTING.md) |

The terminal, editor, local site preview and Developer Lab work on-device after setup. Installing optional packages, using an AI provider and creating a public tunnel need internet access.

## Source and feedback

Download the [complete source ZIP](https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1-source.zip) for a copy with both large runtime assets included. For a Git checkout, follow the runtime restore step in [Build and test](docs/BUILD.md).

Android app code lives in [app](app/), build commands in [scripts](scripts/) and regression checks in [tests](tests/). DogeShell is independently maintained and includes upstream Termux components. See the [license](LICENSE) and [third-party credits](docs/CREDITS.md).

If a workflow fails, include your Android version, device model, the exact menu action and the error text in a [GitHub issue](https://github.com/dogeshell/DogeShell-Android/issues).

## Community and ads

Use **Join on Telegram** in the welcome invite or **Tools → Join DogeShell on Telegram**. **Later** dismisses the invite. Joining is optional. The Tools screen includes a banner and an optional rewarded ad for one ad-free hour. An occasional interstitial can appear after exporting a signed APK. Ad availability depends on connectivity, consent and AdMob. [Privacy details](docs/AD-PRIVACY.md)

### Terminal appearance

Choose **Style → Theme → Paper** for a light terminal or **Graphite** for a dark one. Tap **Focus** in the terminal tab strip to hide the title bar and bottom navigation. Tap **Exit focus** in the same strip to bring them back. Swipe the strip sideways if you have many sessions open.
