# DogeShell admin panel
Use Node.js 22+, one server process and a persistent local disk. Set ADMIN_ID and a random ADMIN_PASSWORD (at least 16 characters) using your service manager’s private environment. Set DATA_DIR outside the public web root. Run node backend/server.mjs. Terminate HTTPS at your reverse proxy for dogeshellpanel.xyz and proxy /doge/ to 127.0.0.1:8787. Disable proxy access logging for the mobile API if IP retention is unnecessary. Rate limits use the socket peer and will be shared behind a proxy. Protect and back up the data directory. Do not run multiple writers against this JSON store.

Open https://dogeshellpanel.xyz/doge/login/admin and authenticate in the browser prompt. Downloads count requests for the current GitHub APK asset. Installations are pseudonymous, voluntary and expire after 30 days without a report. Foreground usage is cumulative since opt-in. Last report is not a live connection indicator. Notices expire after seven days and are retrieved while the app is open. Recipients choose whether to open a link. No device-owner identification or legal evidence certification is implied.

Tool launches count commands started by the app runner. Interactive shell input stays local. On Android 11 and later, crash count covers crash exits among the last 32 OS records within 24 hours since opt-in. No stack traces or terminal contents are sent.

## Start on a Linux server

From the repository root, use a dedicated unprivileged service account. For a local smoke test, set the login interactively in Bash:

```bash
export ADMIN_ID=admin
read -rsp 'Admin password: ' ADMIN_PASSWORD
echo
export ADMIN_PASSWORD
export DATA_DIR="$PWD/dogeshell-data"
node backend/server.mjs
```

For production, supervise this process with your service manager, set its working directory to the checkout and store the credentials privately outside the checkout. Point the domain's DNS at that server. A minimal Caddy site block for a dedicated domain is:

```caddyfile
dogeshellpanel.xyz {
    handle /doge/* {
        reverse_proxy 127.0.0.1:8787
    }
    respond 404
}
```

Check that an unauthenticated GET to /doge/login/admin returns 401 over HTTPS. On Android, open Style → Usage reports and notices, read the disclosure and tap Enable. Compare the first report with the chosen theme and Android API. Send one notice to that installation, keep the app open for a minute and check that the recipient can dismiss it. Turning off reporting immediately stops future reports and attempts to remove the server record. If offline, the previous record expires through retention.

Reports are client-supplied. Reinstalls and cleared app data may create new IDs. The JSON file contains operational metrics and cannot authenticate a person's identity or establish who ran a command.
