package dev.dogeshell;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

final class Linux {
  static final String PREFIX = "/data/data/com.termux/files/usr";
  static final String HOME = "/data/data/com.termux/files/home";
  static final String BASH = PREFIX + "/bin/bash";
  static final String DEFAULT_BANNER = "DogeShell  /  {name}";

  static String[] environment(Context context) {
    SharedPreferences p = context.getSharedPreferences("ui", 0);
    Map<String, String> vars = new LinkedHashMap<>(System.getenv());
    vars.put("HOME", HOME);
    vars.put("PREFIX", PREFIX);
    vars.put("PATH", PREFIX + "/bin:/system/bin");
    vars.put("TMPDIR", PREFIX + "/tmp");
    vars.put("SHELL", BASH);
    vars.put("TERM", "xterm-256color");
    vars.put("COLORTERM", "truecolor");
    vars.put("LANG", "en_US.UTF-8");
    vars.put("TERMUX_VERSION", "0.118.3");
    vars.put("TERMUX_APP_PACKAGE_MANAGER", "apt");
    vars.put("TERMUX_MAIN_PACKAGE_FORMAT", "debian");
    vars.put("LD_PRELOAD", PREFIX + "/lib/libtermux-exec-ld-preload.so");
    String handle = p.getString("handle", "coder");
    vars.put("DOGE_HANDLE", handle);
    vars.put("DOGE_BANNER", p.getString("banner", DEFAULT_BANNER).replace("{name}", handle));
    vars.put("DOGE_MOTD", p.getString("motd", "Welcome to your workspace."));
    vars.put("DOGE_PROMPT", p.getString("prompt", "handle"));
    List<String> env = new ArrayList<>();
    for (Map.Entry<String, String> e : vars.entrySet()) env.add(e.getKey() + "=" + e.getValue());
    return env.toArray(new String[0]);
  }

  interface Progress {
    void show(String message);
  }

  static void install(Context c, Progress progress) throws Exception {
    File base = c.getFilesDir(), done = new File(base, "linux.ready");
    Workspace.verifyRuntimeStorage(base.toPath(), Paths.get(PREFIX).getParent());
    Files.createDirectories(base.toPath().resolve("home"));
    if (!done.exists()) {
      File stage = new File(base, "usr.installing");
      // Rename within the same mount even if the runtime prefix is a bind-mounted alias.
      File prefix = new File(base, "usr");
      File transaction = new File(base, "linux.installing");
      if (prefix.exists() && !transaction.exists())
        throw new IOException("An existing Linux prefix was found. Setup stopped to preserve it.");
      Files.write(transaction.toPath(), new byte[0]);
      Workspace.remove(stage.toPath());
      Workspace.remove(prefix.toPath());
      Files.createDirectory(stage.toPath());
      progress.show("Unpacking the Linux environment…");
      List<String> links = new ArrayList<>();
      try (ZipInputStream zip = new ZipInputStream(c.getAssets().open("bootstrap.zip"))) {
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
          String name = entry.getName();
          if ("SYMLINKS.txt".equals(name)) {
            BufferedReader lines =
                new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
            String line;
            while ((line = lines.readLine()) != null) links.add(line);
            continue;
          }
          Path path = Workspace.below(stage.toPath(), name);
          if (entry.isDirectory()) {
            Files.createDirectories(path);
            continue;
          }
          Files.createDirectories(path.getParent());
          Files.copy(zip, path);
          if (name.startsWith("bin/")
              || name.startsWith("libexec/")
              || name.startsWith("lib/apt/")
              || name.endsWith("termux-bootstrap-second-stage.sh")) Os.chmod(path.toString(), 0700);
        }
      }
      if (links.isEmpty()) throw new IOException("Missing bootstrap link manifest");
      for (String line : links) {
        String[] parts = line.split("←", 2);
        if (parts.length != 2) throw new IOException("Invalid bootstrap link");
        Path dest = Workspace.below(stage.toPath(), parts[1]);
        Files.createDirectories(dest.getParent());
        Os.symlink(parts[0], dest.toString());
      }
      Files.move(stage.toPath(), prefix.toPath(), StandardCopyOption.ATOMIC_MOVE);
      Files.createDirectories(prefix.toPath().resolve("tmp"));
      progress.show("Configuring installed packages…");
      File log = new File(base, "setup.log");
      ProcessBuilder builder =
          new ProcessBuilder(
              BASH, PREFIX + "/etc/termux/bootstrap/termux-bootstrap-second-stage.sh");
      builder.directory(new File(HOME)).redirectErrorStream(true).redirectOutput(log);
      for (String pair : environment(c)) {
        int equals = pair.indexOf('=');
        builder.environment().put(pair.substring(0, equals), pair.substring(equals + 1));
      }
      if (builder.start().waitFor() != 0) {
        List<String> lines = Files.readAllLines(log.toPath(), StandardCharsets.UTF_8);
        throw new IOException(
            "Package configuration failed. "
                + String.join("\n", lines.subList(Math.max(0, lines.size() - 6), lines.size())));
      }
      Files.write(done.toPath(), new byte[0]);
      Files.deleteIfExists(transaction.toPath());
    }
    try (InputStream rc = c.getAssets().open("shell.rc")) {
      Files.copy(rc, new File(base, "shell.rc").toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    try (InputStream helper = c.getAssets().open("packages.sh")) {
      Files.copy(helper, base.toPath().resolve("packages.sh"), StandardCopyOption.REPLACE_EXISTING);
    }
    try (InputStream tool = c.getAssets().open("apk-studio.sh")) {
      Files.copy(tool, base.toPath().resolve("apk-studio.sh"), StandardCopyOption.REPLACE_EXISTING);
    }
    Path site = Paths.get(HOME, "site");
    if (!new File(base, "seeded").exists()) {
      Files.createDirectories(site);
      if (!Files.exists(site.resolve("index.html")))
        try (InputStream html = c.getAssets().open("index.html")) {
          Files.copy(html, site.resolve("index.html"));
        }
      Files.write(new File(base, "seeded").toPath(), new byte[0]);
    }
  }
}
