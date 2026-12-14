package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import de.blinkt.openvpn.api.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class VpnPanel {
  static final String ENGINE = "de.blinkt.openvpn";
  final Workbench a;
  IOpenVPNAPIService api;
  boolean bound, subscribed;
  Runnable pending, afterVpnPermission;
  String status = "Status unavailable";
  final IOpenVPNStatusCallback callback =
      new IOpenVPNStatusCallback.Stub() {
        public void newStatus(String uuid, String state, String message, String level) {
          a.runOnUiThread(
              () -> {
                status = state;
              });
        }
      };
  final ServiceConnection connection =
      new ServiceConnection() {
        public void onServiceConnected(ComponentName name, IBinder binder) {
          api = IOpenVPNAPIService.Stub.asInterface(binder);
          authorize();
        }

        public void onServiceDisconnected(ComponentName name) {
          api = null;
          subscribed = false;
          status = "VPN client disconnected";
        }
      };

  VpnPanel(Workbench a) {
    this.a = a;
  }

  void show() {
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("OpenVPN"))
        .setItems(
            UiLanguage.choices(new String[] {
              "Import .ovpn and connect",
              "Connect a saved profile",
              "Connection status",
              "Disconnect VPN",
              "Portmap.io configuration and rules",
              "Open VPN client"
            }),
            (d, i) -> {
              switch (i) {
                case 0:
                  withApi(
                      () ->
                          a.startActivityForResult(
                              new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                  .addCategory(Intent.CATEGORY_OPENABLE)
                                  .setType("*/*"),
                              83));
                  break;
                case 1:
                  withApi(this::profiles);
                  break;
                case 2:
                  withApi(
                      () ->
                          new AlertDialog.Builder(a)
                              .setTitle(UiLanguage.text("OpenVPN status"))
                              .setMessage(status)
                              .setPositiveButton(UiLanguage.text("Close"), null)
                              .show());
                  break;
                case 3:
                  a.confirm(
                      UiLanguage.text("Disconnect OpenVPN?"),
                      "This closes the active OpenVPN for Android connection.",
                      () ->
                          withApi(
                              () -> {
                                try {
                                  api.disconnect();
                                } catch (Exception e) {
                                  a.error(e.toString());
                                }
                              }));
                  break;
                case 4:
                  browser("https://portmap.io/support");
                  break;
                default:
                  Intent launch = a.getPackageManager().getLaunchIntentForPackage(ENGINE);
                  if (launch != null) a.startActivity(launch);
                  else install();
              }
            })
        .show();
  }

  void install() {
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Install OpenVPN for Android"))
        .setMessage(
            UiLanguage.text("DogeShell uses this VPN client to import profiles, handle authentication and connect"
                + " through Android’s VPN service."))
        .setNegativeButton(UiLanguage.text("Cancel"), null)
        .setPositiveButton(
            UiLanguage.text("Open store"),
            (d, w) -> browser("https://play.google.com/store/apps/details?id=" + ENGINE))
        .show();
  }

  void browser(String url) {
    try {
      a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (ActivityNotFoundException e) {
      a.copy(url);
      a.toast(UiLanguage.text("Link copied"));
    }
  }

  void withApi(Runnable run) {
    pending = run;
    if (api != null) {
      authorize();
      return;
    }
    if (bound) return;
    try {
      bound =
          a.bindService(
              new Intent(IOpenVPNAPIService.class.getName()).setPackage(ENGINE),
              connection,
              Context.BIND_AUTO_CREATE);
    } catch (SecurityException e) {
      a.error(e.getMessage());
      return;
    }
    if (!bound) {
      pending = null;
      install();
    }
  }

  void authorize() {
    try {
      Intent ask = api.prepare(a.getPackageName());
      if (ask != null) a.startActivityForResult(ask, 81);
      else authorized();
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void authorized() {
    try {
      if (!subscribed) {
        api.registerStatusCallback(callback);
        subscribed = true;
      }
      Runnable run = pending;
      pending = null;
      if (run != null) run.run();
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void profiles() {
    try {
      List<APIVpnProfile> ps = api.getProfiles();
      if (ps == null || ps.isEmpty()) {
        a.toast(UiLanguage.text("Import a profile first"));
        return;
      }
      String[] names = new String[ps.size()];
      for (int i = 0; i < ps.size(); i++) names[i] = ps.get(i).mName;
      new AlertDialog.Builder(a)
          .setTitle(UiLanguage.text("Connect a VPN profile"))
          .setItems(names, (d, i) -> connect(ps.get(i).mUUID))
          .show();
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void connect(String uuid) {
    try {
      afterVpnPermission =
          () -> {
            try {
              api.startProfile(uuid);
              a.toast(UiLanguage.text("OpenVPN connection requested"));
            } catch (Exception e) {
              a.error(e.toString());
            }
          };
      Intent prompt = api.prepareVPNService();
      if (prompt == null) startApproved();
      else a.startActivityForResult(prompt, 82);
    } catch (Exception e) {
      a.error(e.toString());
    }
  }

  void startApproved() {
    Runnable run = afterVpnPermission;
    afterVpnPermission = null;
    if (run != null) run.run();
  }

  void result(int request, int result, Intent data) {
    if (result != Activity.RESULT_OK) {
      pending = null;
      afterVpnPermission = null;
      return;
    }
    if (request == 81) {
      if (api != null) authorized();
      return;
    }
    if (request == 82) {
      startApproved();
      return;
    }
    if (data == null || data.getData() == null) return;
    Uri selected = data.getData();
    a.work(
        () -> {
          try (InputStream in = a.getContentResolver().openInputStream(selected)) {
            return new String(Streams.read(in, 384 * 1024), StandardCharsets.UTF_8);
          }
        },
        cfg ->
            a.input(
                UiLanguage.text("VPN profile name"),
                "My VPN",
                name ->
                    withApi(
                        () -> {
                          try {
                            if (name.trim().isEmpty())
                              throw new IOException("Enter a profile name");
                            APIVpnProfile p = api.addNewVPNProfile(name.trim(), true, cfg);
                            if (p == null)
                              throw new IOException(
                                  "Import failed. Use a unified .ovpn with its certificates"
                                      + " embedded, or import companion files in the VPN client.");
                            connect(p.mUUID);
                          } catch (Exception e) {
                            a.error(e.getMessage());
                          }
                        })));
  }

  void serve() {
    android.net.ConnectivityManager cm = a.getSystemService(android.net.ConnectivityManager.class);
    List<java.net.InetAddress> addresses = new ArrayList<>();
    for (android.net.Network n : cm.getAllNetworks()) {
      android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(n);
      android.net.LinkProperties props = cm.getLinkProperties(n);
      if (caps == null
          || props == null
          || !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) continue;
      for (android.net.LinkAddress link : props.getLinkAddresses())
        if (link.getAddress() instanceof java.net.Inet4Address) addresses.add(link.getAddress());
    }
    if (addresses.isEmpty()) {
      a.error(UiLanguage.text("Connect an IPv4 VPN that includes DogeShell first."));
      return;
    }
    String[] choices = new String[addresses.size()];
    for (int i = 0; i < choices.length; i++) choices[i] = addresses.get(i).getHostAddress();
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Serve on VPN address"))
        .setItems(
            choices,
            (dialog, i) ->
                a.input(
                    UiLanguage.text("Public mapping hostname (optional)"),
                    "",
                    name -> {
                      String host = name.trim();
                      if (!host.isEmpty() && !host.matches("[A-Za-z0-9][A-Za-z0-9.-]{0,252}")) {
                        a.error(UiLanguage.text("Enter a hostname without scheme or port"));
                        return;
                      }
                      ShellService svc = a.service;
                      SiteServer original = svc.site;
                      if (original == null) return;
                      int port = java.net.URI.create(original.url()).getPort();
                      java.net.InetAddress address = addresses.get(i);
                      a.confirm(
                          UiLanguage.text("Expose this site through the VPN?"),
                          "Serve "
                              + a.files.display(original.root)
                              + " on "
                              + address.getHostAddress()
                              + ":"
                              + port
                              + ". In your provider dashboard, map incoming TCP traffic to this"
                              + " port.",
                          () ->
                              svc.worker.execute(
                                  () -> {
                                    try {
                                      SiteServer server =
                                          new SiteServer(original.root, port, address, host);
                                      svc.main.post(
                                          () -> {
                                            if (svc.closed
                                                || svc.site != original
                                                || svc.vpnSite != null) {
                                              try {
                                                server.close();
                                              } catch (IOException ignored) {
                                              }
                                              return;
                                            }
                                            svc.vpnSite = server;
                                            svc.changed();
                                          });
                                    } catch (Exception ex) {
                                      svc.main.post(() -> a.error(ex.getMessage()));
                                    }
                                  }));
                    }))
        .show();
  }

  void close() {
    if (subscribed && api != null)
      try {
        api.unregisterStatusCallback(callback);
      } catch (Exception ignored) {
      }
    if (bound) a.unbindService(connection);
    bound = false;
    api = null;
  }
}
