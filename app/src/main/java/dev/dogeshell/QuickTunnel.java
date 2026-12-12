package dev.dogeshell;

import android.content.SharedPreferences;
import java.io.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** One managed cloudflared process. The serial executor owns start, stop and retry. */
final class QuickTunnel {
  private static final Pattern ADDRESS =
      Pattern.compile("https://[a-z0-9-]+\\.trycloudflare\\.com\\b");
  private final ShellService svc;
  private final SharedPreferences preferences;
  private final ScheduledThreadPoolExecutor control = new ScheduledThreadPoolExecutor(1);
  private Process process;
  private long generation;
  private int failures;
  volatile int port;
  volatile String url = "", status = "";

  QuickTunnel(ShellService svc) {
    this.svc = svc;
    control.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    preferences = svc.getSharedPreferences("tunnel", 0);
  }

  boolean available() {
    return new File(binary()).canExecute();
  }

  String binary() {
    File pkg = new File(Linux.PREFIX + "/bin/cloudflared");
    return pkg.canExecute()
        ? pkg.toString()
        : new File(svc.getApplicationInfo().nativeLibraryDir, "libdogetunnel.so").toString();
  }

  void restore() {
    int saved = preferences.getInt("port", 0);
    if (saved > 0) start(saved);
  }

  void start(int chosen) {
    if (chosen < 1 || chosen > 65535) throw new IllegalArgumentException("Invalid local port");
    preferences.edit().putInt("port", chosen).apply();
    control.execute(
        () -> {
          cancelProcess();
          port = chosen;
          failures = 0;
          launch(generation);
        });
  }

  private void launch(long tag) {
    if (tag != generation || svc.closed) return;
    announce("Connecting…", "");
    try {
      ProcessBuilder b =
          new ProcessBuilder(
              binary(),
              "tunnel",
              "--no-autoupdate",
              "--url",
              "http://127.0.0.1:" + port,
              "--http-host-header",
              "localhost:" + port);
      b.directory(new File(Linux.HOME)).redirectErrorStream(true);
      for (String pair : Linux.environment(svc)) {
        int i = pair.indexOf('=');
        b.environment().put(pair.substring(0, i), pair.substring(i + 1));
      }
      // Quick Tunnels must not inherit a named tunnel config from the user's home.
      File home = new File(svc.getFilesDir(), "quick-tunnel");
      if (!home.isDirectory() && !home.mkdirs())
        throw new IOException("Could not open tunnel settings");
      b.environment().put("HOME", home.toString());
      Process child = b.start();
      process = child;
      Thread reader = new Thread(() -> read(tag, child), "QuickTunnel output");
      reader.setDaemon(true);
      reader.start();
    } catch (IOException e) {
      retry(tag, "Could not launch cloudflared");
    }
  }

  private void read(long tag, Process child) {
    try (BufferedReader in = new BufferedReader(new InputStreamReader(child.getInputStream()))) {
      String line;
      while ((line = in.readLine()) != null) {
        Matcher match = ADDRESS.matcher(line);
        if (match.find()) {
          String address = match.group();
          post(
              () -> {
                if (tag == generation) {
                  failures = 0;
                  announce("Sharing port " + port, address);
                }
              });
        }
      }
      int exit = child.waitFor();
      post(() -> retry(tag, "Tunnel exited (" + exit + ")"));
    } catch (Exception e) {
      post(() -> retry(tag, "Connection closed"));
    }
  }

  private void post(Runnable run) {
    try {
      control.execute(run);
    } catch (RejectedExecutionException ignored) {
    }
  }

  private void retry(long tag, String reason) {
    if (tag != generation || svc.closed) return;
    if (process != null) process.destroy();
    process = null;
    int delay = Math.min(60, 2 << Math.min(5, failures++));
    announce(reason + " · retrying in " + delay + " s", "");
    control.schedule(() -> launch(tag), delay, TimeUnit.SECONDS);
  }

  private void announce(String message, String address) {
    status = message;
    url = address;
    svc.main.post(svc::changed);
  }

  private void cancelProcess() {
    generation++;
    if (process != null) process.destroy();
    process = null;
    port = 0;
    url = "";
    status = "";
  }

  void stop() {
    preferences.edit().remove("port").apply();
    control.execute(
        () -> {
          cancelProcess();
          svc.main.post(svc::changed);
        });
  }

  void close() {
    control.execute(this::cancelProcess);
    control.shutdown();
  }
}
