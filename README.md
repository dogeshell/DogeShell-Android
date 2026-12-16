# DogeShell

![DogeShell on an illustrated phone with split Android terminal and file workspace](docs/dogeshell-hero.svg)

**An Android Linux terminal with a visual file manager, an APK editor and an on-device development workspace.**

Run Bash in one tab, edit the same project in **Files**, and watch its tests in a second terminal. DogeShell pairs the Termux terminal engine with touch controls for work that is awkward on a phone keyboard: navigating a project tree, comparing APK contents, replacing a resource or reviewing a proposed code change.

[![Download signed APK](https://img.shields.io/badge/Download_signed_APK-ARM64-34465a?style=for-the-badge)](https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1.apk)
[![DogeShell on Telegram](https://img.shields.io/badge/Community-Telegram-285b77?style=for-the-badge)](https://t.me/dogeshell)

**Compatibility** · Android 8.0 or later · ARM64 · Main personal profile

**Release** · Android 1.9.0 ARM64 test build · [Release notes and checksums](https://github.com/dogeshell/DogeShell-Android/releases/tag/v1)

Choose English, हिन्दी, اردو, Русский or 简体中文 on first launch. Change it later in **Style → Language**. Terminal commands, file contents and program output retain their original text.

The **Local HTTP inspector** in Tools displays the most recent 75 requests handled by your local DogeShell website. Edit a path and send GET or HEAD to test it. The history stays in memory and omits query strings, cookies and headers.

## Inside the workspace

![Illustrated DogeShell workflow: terminal, files, APK Studio, and language settings](docs/dogeshell-workspace.svg)

| Area | What you can do |
| --- | --- |
| Terminal | Run shell scripts, rename sessions and split the view to keep a build log beside a shell. Focus mode hides the app bars when the keyboard takes up most of the screen. |
| Files | Navigate by breadcrumb, select multiple files, copy or move them, edit text, and import or export through Android’s file picker. Files you edit here are available to your shell. |
| Projects and packages | Create Python and Node.js starter projects, install their runtimes and launch project tests in a terminal tab. The package catalog also includes Git, OpenSSH and curl. |
| Appearance and input | Choose a light Paper terminal or dark Graphite, Matrix, Neon and OLED themes. Set a font, customize the extra-key row and add your handle to a startup banner with `{name}`. |

With a hardware keyboard, **Ctrl+Shift+T** opens a session, **Ctrl+Shift+D** splits the terminal and **Ctrl+Shift+F** opens Files. [Terminal and project guide](docs/WORKSPACE.md)

## APK Studio

Inspect and modify a standalone Android APK you own or have permission to test. Import the APK as a project, then choose a full decode for resources and smali or a resources-only decode to preserve the original compiled DEX.

Open the decoded manifest, edit XML, change a visible string or replace a launcher icon. **Build edited project and sign** rebuilds your changes, aligns the package and signs a test APK. **Sign original APK** signs the imported file. Export the result through Android’s file picker or install it on a test device. Reuse the same project test key for subsequent builds. Split APK sets and apps that rely on the original publisher’s signature need additional handling. [APK Studio walkthrough](docs/APK-STUDIO.md)

## Developer Lab

The Lab includes **50 offline inspection and conversion actions**. Start from a selected file or directory and save the result as a report.

- **APK and archive inspection** — list DEX entries, bundled native libraries and large assets.
- **Binary inspection** — calculate SHA-256, examine ELF headers and inspect PNG chunks.
- **Text and conversion** — find merge markers or duplicate lines, convert timestamps and work with Base64, hex and URL encoding.
- **Project inventory** — locate build manifests, tests, repeated filenames and files taking up the most space.

## AI-assisted coding

Connect your own HTTPS Chat Completions endpoint, model and API key. Select a file or project folder, then choose **Build code**, **Write tests** or **Review code**. Review the files going to your provider before sending. DogeShell previews proposed replacements and new files before you choose **Write**. Folder requests include up to 32 supported text files and 96 KB of context. Provider charges may apply. [AI setup](docs/WORKSPACE.md#ai-assisted-coding)

## Local hosting and networking

Preview a static project on the phone through a loopback address. For a temporary public preview, start a Cloudflare Quick Tunnel and share its URL with a tester. Quick Tunnels require no Cloudflare account. The address may change after reconnecting.

SSH helpers support local and remote port forwarding. The OpenVPN integration uses the separately installed **OpenVPN for Android** client. Providers such as Portmap.io also require an inbound mapping on the provider side. [Hosting, tunnels and VPN setup](docs/HOSTING.md)

## Install and run your first command

1. Back up any existing DogeShell or Termux workspace first. This build uses the Android package ID `com.termux`. Android cannot install it alongside another app with that ID, and removing an app deletes its private files. An in-place update needs the same signing certificate. Do not uninstall Termux to install DogeShell.
2. Download the signed ARM64 APK above. Open it from your browser or file manager and allow installation from that source if prompted.
3. Launch DogeShell in the main personal profile and let it unpack the bundled Linux environment. In **Terminal**, run `pwd` to see your workspace path. Open **Files** to browse the same home directory.

The bundled shell, file editor, static preview and Developer Lab work locally after setup. Package downloads, AI requests and public tunnels need a network connection. [Setup and package troubleshooting](docs/TROUBLESHOOTING.md)

## Build, privacy and support

- **Build from source.** The complete source archive includes the ARM64 runtime assets. For a Git checkout, the build guide explains how to restore and verify them, run regression tests and assemble the Android app. [Source ZIP](https://github.com/dogeshell/DogeShell-Android/releases/download/v1/DogeShell-v1-source.zip) · [Build guide](docs/BUILD.md)
- **Ads and privacy.** The Tools screen supports a banner and an optional rewarded ad for three ad-free hours. An occasional interstitial can appear after a signed APK export. [Ad placements and privacy controls](docs/AD-PRIVACY.md)
- **Report a problem.** Include your Android version, device model, the action you selected and the exact error message. Remove API keys and private project contents from logs. [GitHub issues](https://github.com/dogeshell/DogeShell-Android/issues)
- **License and attribution.** DogeShell is independently maintained. Its original code is licensed under GPL-3.0-only. The repository includes the upstream Termux terminal engine and notices for bundled components. [License](LICENSE) · [Third-party credits](docs/CREDITS.md)

## File manager

Open **Files → Device storage** to choose a phone folder with the Android picker. Open a file there to copy it into the current workspace folder. Long-press workspace files to copy, move, rename, delete or create a ZIP. Tap a ZIP to extract into a new folder. Tap an APK to import it into APK Studio, decode, edit, rebuild and sign. Inside a workspace project, **Start local web here** previews that folder on this phone.
