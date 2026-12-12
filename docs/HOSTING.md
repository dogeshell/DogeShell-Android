# Host and share a test website

## Preview on this phone

Open **Tools → Local website** and enter a folder relative to your DogeShell home directory. Start with `site` and port `8080`. Tap **Open local website**, or open `http://127.0.0.1:8080/` in your phone’s browser. Edit `site/index.html` in Files and refresh. **Stop server** closes the listener.

The built-in server serves static files. Use a project subfolder containing only the files you want to serve. For a different site, create a **Static website** starter in **Tools → New project** and select that folder when starting the server.

## Share with a tester

1. Confirm the site opens locally.
2. Open **Tools → Share a local port**, enter the same port and confirm public access.
3. Copy the temporary HTTPS link and open it on a second device. Anyone with that link can access the site.
4. Tap **Stop tunnel** to withdraw the public link. Stop the local server separately when finished.

Cloudflare Quick Tunnels work without a Cloudflare login. The public URL can change after reconnecting. Android can interrupt a running session when the app is force-stopped or the device shuts down.

## SSH and VPN

For an SSH tunnel, install **OpenSSH** in the package catalog, select local or remote forwarding under Tools, review the server, user and ports, then authenticate in the shell. Close the tunnel session to disconnect.

For OpenVPN, install **OpenVPN for Android** by Arne Schwabe. In **Tools → OpenVPN**, authorize the connection and import a unified `.ovpn` profile or choose an existing profile. Import profiles with separate certificates in the VPN client. For a provider such as Portmap.io, configure the inbound mapping with the provider first. To expose the static site, start it locally, choose **Serve site on VPN**, select the VPN address and match the port to the provider’s rule. A VPN connection alone does not create an inbound mapping.
