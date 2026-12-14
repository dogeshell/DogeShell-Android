package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class ToolPanel {
  final Workbench a;
  boolean starting;
  final String[][] packages = {
    {"Python", "python", "python", "Interpreter, pip and test scripts"},
    {"Node.js", "nodejs-lts", "node", "JavaScript runtime and npm"},
    {"PHP", "php", "php", "CLI and PHP development server"},
    {"Ruby", "ruby", "ruby", "Interpreter and gems"},
    {"Go", "golang", "go", "Compiler and module tooling"},
    {"Rust", "rust", "rustc", "Compiler and Cargo"},
    {"Clang", "clang", "clang", "C and C++ compiler"},
    {"Git", "git", "git", "Source control"},
    {"OpenSSH", "openssh", "ssh", "SSH, SFTP and port forwarding"},
    {"rsync", "rsync", "rsync", "Synchronize files"},
    {"curl", "curl", "curl", "HTTP client"},
    {"wget", "wget", "wget", "Download files"},
    {"SQLite", "sqlite", "sqlite3", "Local SQL database"},
    {"Make", "make", "make", "Build automation"},
    {"Neovim", "neovim", "nvim", "Terminal editor"},
    {"tmux", "tmux", "tmux", "Terminal multiplexer"},
    {"jq", "jq", "jq", "Query JSON"},
    {"ripgrep", "ripgrep", "rg", "Search source trees"}
  };

  ToolPanel(Workbench a) {
    this.a = a;
  }

  void show() {
    LinearLayout l = a.scrolling();
    a.title(l, "Developer tools", "Choose a tool for the current workspace.");
    a.card(
        l,
        "Developer lab",
        "50 offline tools · APKs, binaries, text, data and projects",
        () -> new LabPanel(a).groups(a.files.dir, false));
    a.card(l, "APK Studio", "Import an APK, edit its resources and install your signed build", a.studio::show);
    section(l, "Hosting and connections");
    a.card(l, "Local HTTP inspector", "Inspect requests to your local website", () -> LocalInspector.open(a));
    SiteServer site = a.service.site;
    if (site == null)
      a.card(
          l,
          "Local website",
          starting ? "Starting…" : "Serve a folder and preview it on this phone",
          this::hostDialog);
    else {
      a.card(
          l,
          "Open local website",
          site.url() + "  ·  " + a.files.display(site.root),
          () -> {
            try {
              a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(site.url())));
            } catch (ActivityNotFoundException e) {
              a.copy(site.url());
              a.toast(UiLanguage.text("URL copied"));
            }
          });
      LinearLayout row = a.box(false);
      l.addView(row);
      a.action(
          row,
          "Copy URL",
          () -> {
            a.copy(site.url());
            a.toast(UiLanguage.text("URL copied"));
          });
      a.action(row, "Stop server", () -> stopSite(site));
    }
    if (site != null) {
      if (a.service.vpnSite == null)
        a.card(
            l,
            "Serve site on VPN",
            "Use the active VPN address for a Portmap or provider mapping",
            a.vpn::serve);
      else
        a.card(
            l,
            "Stop serving on VPN",
            a.service.vpnSite.url(),
            () -> {
              a.service.stopVpnSite();
              a.service.changed();
            });
    }
    QuickTunnel quick = a.service.tunnel;
    if (quick.port == 0)
      a.card(l, "Share a local port", "Create a public Cloudflare testing URL", this::quickTunnel);
    else {
      a.card(
          l,
          "Cloudflare tunnel · " + quick.port,
          quick.url.isEmpty() ? quick.status : quick.url,
          () -> {
            if (!quick.url.isEmpty()) {
              a.copy(quick.url);
              a.toast(UiLanguage.text("Public URL copied"));
            } else a.toast(quick.status);
          });
      LinearLayout controls = a.box(false);
      l.addView(controls);
      a.action(controls, "Stop tunnel", quick::stop);
    }
    a.card(l, "OpenVPN", "Import a profile, connect and manage your VPN", a.vpn::show);
    a.card(
        l,
        "SSH port forwarding",
        "Forward a local or remote port through your SSH server",
        this::tunnel);
    section(l, "Coding and projects");
    a.card(
        l,
        "AI workspace agent",
        "Generate code, write tests or review files in " + a.files.display(a.files.dir),
        () -> a.ai.choose(a.files.dir));
    a.card(l, "AI provider", "Manage your endpoint, model and encrypted API key", a.ai::configure);

    a.card(
        l,
        "New project",
        "Start with a website, Python, Node.js or a shell script",
        this::newProject);
    a.card(
        l,
        "Run project tests",
        "Run a Python or Node.js test suite from a workspace folder",
        this::tests);
    section(l, "Packages and environment");
    a.card(
        l, "Package catalog", "Install languages, compilers and command-line tools", this::catalog);
    a.card(l, "Run a script", "Choose a .sh, .py, .js, .mjs, .php or .rb file", () -> a.go(1));
    a.card(
        l,
        "Package inventory",
        "Installed package names and versions",
        () -> a.run("Packages", a.home, Linux.PREFIX + "/bin/dpkg-query", "-W"));
    a.card(
        l,
        "Environment",
        "Kernel, CPU architecture and disk use",
        () ->
            a.run(
                "Environment",
                a.home,
                Linux.BASH,
                "-c",
                "uname -smr; printf '\\n"
                    + "Workspace storage\\n"
                    + "'; df -h \"$HOME\"; printf '\\n"
                    + "Shell  %s\\n"
                    + "Prefix %s\\n"
                    + "' \"$BASH_VERSION\" \"$PREFIX\""));
    section(l, "Community");
    a.card(l, "Join DogeShell on Telegram", "Release announcements and coding tutorials", a::openChannel);
    a.ads.panel(l);
  }

  void section(LinearLayout list, String text) {
    TextView heading = a.label(UiLanguage.text(text).toUpperCase(java.util.Locale.ROOT), 12, Workbench.MUTED, true);
    a.pad(heading, 2, 12);
    list.addView(heading);
  }

  void packages(String title, String... args) {
    String[] command = new String[args.length + 1];
    command[0] = new File(a.getFilesDir(), "packages.sh").toString();
    System.arraycopy(args, 0, command, 1, args.length);
    a.run(title, a.home, Linux.BASH, command);
  }

  void quickTunnel() {
    QuickTunnel quick = a.service.tunnel;
    if (!quick.available()) {
      install(
          new String[] {
            "Cloudflared", "cloudflared", "cloudflared", "Cloudflare Quick Tunnel client"
          });
      return;
    }
    String port =
        a.service.site == null
            ? "8080"
            : String.valueOf(java.net.URI.create(a.service.site.url()).getPort());
    a.input(
        UiLanguage.text("Local HTTP port"),
        port,
        s -> {
          try {
            int n = port(s.trim());
            a.confirm(
                UiLanguage.text("Share port ") + n + " publicly?",
                "Anyone with the temporary URL can access this HTTP service. The tunnel runs in the"
                    + " workspace until stopped. A reconnect can issue a different URL.",
                () -> quick.start(n));
          } catch (IOException e) {
            a.error(e.getMessage());
          }
        });
  }

  void newProject() {
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Project template"))
        .setItems(
            Projects.TYPES,
            (d, kind) ->
                a.input(
                    UiLanguage.text("Project folder"),
                    Projects.FOLDERS[kind],
                    name ->
                        a.work(
                            () -> Projects.create(a.home, name, kind),
                            p -> {
                              a.files.enter(p);
                              a.toast(UiLanguage.text("Project created"));
                            })))
        .show();
  }

  void tests() {
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    Spinner type = new Spinner(a);
    type.setAdapter(
        new ArrayAdapter<>(
            a,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Python · unittest discovery", "Node.js · node --test"}));
    l.addView(type);
    EditText folder =
        field(l, "Folder relative to home", a.home.relativize(a.files.dir).toString(), false);
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Run project tests"))
        .setView(l)
        .setNegativeButton(UiLanguage.text("Cancel"), null)
        .setPositiveButton(
            UiLanguage.text("Review"),
            (d, w) -> {
              try {
                Path path = Workspace.below(a.home, folder.getText().toString().trim());
                Workspace.checked(a.home, path);
                if (!Files.isDirectory(path)) throw new IOException("Folder does not exist");
                boolean python = type.getSelectedItemPosition() == 0;
                a.confirm(
                    UiLanguage.text("Run tests in ") + a.files.display(path) + "?",
                    python ? "python -m unittest discover -v" : "node --test",
                    () -> {
                      if (python) execute("python", path, "-m", "unittest", "discover", "-v");
                      else execute("node", path, "--test");
                    });
              } catch (IOException e) {
                a.error(e.getMessage());
              }
            })
        .show();
  }

  EditText field(LinearLayout l, String label, String value, boolean number) {
    TextView title = a.label(UiLanguage.text(label), 13, Workbench.MUTED, false);
    l.addView(title);
    EditText e = new EditText(a);
    e.setSingleLine(true);
    if (number) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    e.setText(value);
    l.addView(e);
    return e;
  }

  void hostDialog() { hostDialog(a.prefs.getString("site", "site")); }

  void hostDialog(String saved) {
    if (starting) return;
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    EditText folder = field(l, "Folder relative to home", saved, false),
        port = field(l, "Phone port", a.prefs.getString("sitePort", "8080"), true);
    l.addView(
        a.label(
            UiLanguage.text("Only this phone can open the preview. Other apps on the phone can read files served"
                + " from this folder."),
            13,
            Workbench.MUTED,
            false));
    AlertDialog dlg =
        new AlertDialog.Builder(a)
            .setTitle(UiLanguage.text("Start local website"))
            .setView(l)
            .setNegativeButton(UiLanguage.text("Cancel"), null)
            .setPositiveButton(UiLanguage.text("Start"), null)
            .create();
    dlg.setOnShowListener(
        d ->
            dlg.getButton(-1)
                .setOnClickListener(
                    v -> {
                      try {
                        int value = port(port.getText().toString());
                        String name = folder.getText().toString().trim();
                        if (name.isEmpty() || name.equals("."))
                          throw new IOException("Choose a project folder inside home");
                        Path path = Workspace.below(a.home, name);
                        if (path.equals(a.home))
                          throw new IOException("Choose a folder inside home");
                        Workspace.checked(a.home, path);
                        if (!Files.isDirectory(path))
                          throw new IOException("Folder does not exist");
                        dlg.dismiss();
                        startSite(path, name, value);
                      } catch (Exception e) {
                        a.error(e.getMessage());
                      }
                    }));
    dlg.show();
  }

  void startSite(Path path, String name, int port) {
    starting = true;
    ShellService svc = a.service;
    svc.worker.execute(
        () -> {
          try {
            SiteServer site = new SiteServer(path, port);
            svc.main.post(
                () -> {
                  starting = false;
                  if (svc.closed) {
                    try {
                      site.close();
                    } catch (IOException ignored) {
                    }
                    return;
                  }
                  svc.site = site;
                  a.prefs
                      .edit()
                      .putBoolean("siteActive", true)
                      .putString("site", name)
                      .putString("sitePort", String.valueOf(port))
                      .apply();
                  svc.changed();
                });
          } catch (IOException e) {
            svc.main.post(
                () -> {
                  starting = false;
                  if (!a.isDestroyed()) a.error(e.getMessage());
                });
          }
        });
  }

  void stopSite(SiteServer site) {
    ShellService svc = a.service;
    svc.worker.execute(
        () -> {
          try {
            site.close();
          } catch (IOException ignored) {
          }
          svc.main.post(
              () -> {
                if (svc.site == site) {
                  svc.stopVpnSite();
                  svc.site = null;
                  a.prefs.edit().remove("siteActive").apply();
                }
                svc.changed();
              });
        });
  }

  static int port(String input) throws IOException {
    try {
      int n = Integer.parseInt(input);
      if (n >= 1 && n <= 65535) return n;
    } catch (NumberFormatException ignored) {
    }
    throw new IOException("Enter a port from 1 to 65535");
  }

  void catalog() {
    String[] options = new String[packages.length + 1];
    options[0] = UiLanguage.text("Refresh package index");
    for (int i = 0; i < packages.length; i++) {
      String[] p = packages[i];
      options[i + 1] = p[0] + (installed(p[2]) ? "  ·  installed" : "");
    }
    new AlertDialog.Builder(a)
        .setTitle(UiLanguage.text("Package catalog"))
        .setItems(
            options,
            (d, i) -> {
              if (i == 0) packages("Update index", "update");
              else install(packages[i - 1]);
            })
        .show();
  }

  boolean installed(String name) {
    return Files.isExecutable(Paths.get(Linux.PREFIX, "bin", name));
  }

  void install(String[] pkg) {
    a.confirm(
        UiLanguage.text("Install or update ") + pkg[0] + "?",
        pkg[3]
            + ". The package manager will contact the configured repositories and display the"
            + " transaction in a new tab.",
        () -> packages(pkg[0], "install", pkg[1]));
  }

  void execute(String name, Path cwd, String... args) {
    if (installed(name)) {
      a.run(name, cwd, Linux.PREFIX + "/bin/" + name, args);
      return;
    }
    for (String[] p : packages)
      if (p[2].equals(name)) {
        install(p);
        return;
      }
    a.error(UiLanguage.text("Interpreter unavailable: ") + name);
  }

  void tunnel() {
    if (!installed("ssh")) {
      install(packages[8]);
      return;
    }
    LinearLayout l = a.box(true);
    a.pad(l, 20, 10);
    ScrollView scroll = new ScrollView(a);
    scroll.addView(l);
    Spinner mode = new Spinner(a);
    mode.setAdapter(
        new ArrayAdapter<>(
            a,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"Local forward (−L)", "Remote forward (−R)"}));
    l.addView(mode);
    TextView detail = a.label("", 13, Workbench.MUTED, false);
    l.addView(detail);
    mode.setOnItemSelectedListener(
        new android.widget.AdapterView.OnItemSelectedListener() {
          public void onNothingSelected(AdapterView<?> p) {}

          public void onItemSelected(AdapterView<?> p, android.view.View v, int index, long id) {
            detail.setText(
                index == 0
                    ? "Listen on this phone and reach a service on the SSH server."
                    : "Listen on the SSH server and reach a service on this phone. The server"
                        + " controls the final bind policy.");
          }
        });
    EditText host =
        field(l, "SSH server (hostname or IPv4)", a.prefs.getString("sshHost", ""), false);
    EditText user = field(l, "SSH username", a.prefs.getString("sshUser", ""), false);
    EditText sshPort = field(l, "SSH server port", "22", true),
        listen = field(l, "Listening port", "8081", true),
        target = field(l, "Destination port on loopback", "8080", true);
    AlertDialog dlg =
        new AlertDialog.Builder(a)
            .setTitle(UiLanguage.text("SSH port forwarding"))
            .setView(scroll)
            .setNegativeButton(UiLanguage.text("Cancel"), null)
            .setPositiveButton(UiLanguage.text("Review"), null)
            .create();
    dlg.setOnShowListener(
        d ->
            dlg.getButton(-1)
                .setOnClickListener(
                    v -> {
                      try {
                        String h = host.getText().toString().trim(),
                            u = user.getText().toString().trim();
                        if (!h.matches("[A-Za-z0-9][A-Za-z0-9.-]{0,252}")
                            || !u.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{0,63}"))
                          throw new IOException("Enter a valid SSH user and host");
                        int sp = port(sshPort.getText().toString()),
                            lp = port(listen.getText().toString()),
                            tp = port(target.getText().toString());
                        String type = mode.getSelectedItemPosition() == 0 ? "-L" : "-R",
                            spec = "127.0.0.1:" + lp + ":127.0.0.1:" + tp;
                        dlg.dismiss();
                        a.confirm(
                            UiLanguage.text("Open SSH tunnel?"),
                            "ssh -N "
                                + type
                                + " "
                                + spec
                                + " -p "
                                + sp
                                + " "
                                + u
                                + "@"
                                + h
                                + "\n\n"
                                + "Verify the server fingerprint in the terminal. Close that tab to"
                                + " disconnect.",
                            () -> {
                              a.prefs
                                  .edit()
                                  .putString("sshHost", h)
                                  .putString("sshUser", u)
                                  .apply();
                              execute(
                                  "ssh",
                                  a.home,
                                  "-N",
                                  "-o",
                                  "ExitOnForwardFailure=yes",
                                  "-o",
                                  "StrictHostKeyChecking=ask",
                                  "-o",
                                  "ServerAliveInterval=30",
                                  type,
                                  spec,
                                  "-p",
                                  String.valueOf(sp),
                                  u + "@" + h);
                            });
                      } catch (Exception e) {
                        a.error(e.getMessage());
                      }
                    }));
    dlg.show();
  }
}
