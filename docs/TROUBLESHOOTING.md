# Troubleshooting

| Symptom | What to do |
| --- | --- |
| Setup asks for the primary Android user profile | Open the app in the phone owner’s main personal profile. The bundled Linux runtime expects a fixed app-private path. |
| Android refuses to install DogeShell alongside Termux | Both use `com.termux`. Use a separate test device. Removing an installed app erases its private files. |
| Package download reports an unexpected file size or checksum | Retry after the mirror finishes syncing. If needed, run `termux-change-repo`, select a different Main mirror and run `pkg update`. Keep repository signature and checksum checks enabled. |
| AAPT2 or zipalign reports a missing native symbol | Open **Tools → APK Studio → Install or repair tools**. Wait for a successful package refresh and runtime repair, then retry the original build or sign action. |
| The rebuilt app shows the original content | Save your edits, choose **Build edited project and sign**, then select the newest `rebuilt-` output. |
| Android refuses to update an installed test APK | Check that package name, signing key and version are compatible. Use the same project key for subsequent builds or use a spare device for a separately signed copy. |
| A shared URL stops responding | Open the site locally first. Check that the server and tunnel are running on the same port. Use the most recent HTTPS link after reconnecting. |
| AI edits fail | Check the full HTTPS endpoint, model ID, provider key and project selection. Inspect the provider error before retrying. |

For a reproducible report, include the device model, Android version, app version, exact action and error text. Remove API keys, VPN credentials and signing information before sharing logs. [Open an issue](https://github.com/dogeshell/DogeShell-Android/issues)
