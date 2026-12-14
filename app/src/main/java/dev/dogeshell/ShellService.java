package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import com.termux.terminal.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ShellService extends Service implements TerminalSessionClient {
  final List<TerminalSession> sessions = new ArrayList<>();
  final Map<TerminalSession, Long> toolStarts = new WeakHashMap<>();
  final Map<TerminalSession, Long> toolEnds = new WeakHashMap<>();
  final Handler main = new Handler(Looper.getMainLooper());
  final ExecutorService worker = Executors.newSingleThreadExecutor();

  final class Link extends Binder {
    ShellService get() {
      return ShellService.this;
    }
  }

  interface Listener {
    void state();

    void frame(TerminalSession session);

    void clip(String value);

    void paste(TerminalSession session);
  }

  Listener listener;
  private final ExecutorService inboxWorker=Executors.newSingleThreadExecutor();
  private final Runnable inboxCheck = new Runnable() {
    @Override public void run() {
      if (closed) return;
      SharedPreferences prefs=getSharedPreferences("ui", MODE_PRIVATE);
      String token=prefs.getString("reportToken","");
      boolean appInFront=listener instanceof Workbench && ((Workbench)listener).hasWindowFocus();
      if (appInFront || !prefs.getBoolean("detailConsent",false) || token.isEmpty()
          || !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
        main.postDelayed(this,60000);
        return;
      }
      inboxWorker.execute(()->{
        org.json.JSONObject notice=UpdateNotifications.readInbox(token);
        main.post(()->{
          if(closed) return;
          if(notice!=null && token.equals(prefs.getString("reportToken",""))) {
            UpdateNotifications.post(ShellService.this, notice.optString("title"),notice.optString("link"),notice.optLong("time"));
          }
          main.postDelayed(this,60000);
        });
      });
    }
  };
  String status = "Opening workspace…", failure;
  boolean ready, installing, closed;
  SiteServer site, vpnSite;
  QuickTunnel tunnel;
  int sequence;

  @Override
  public IBinder onBind(Intent intent) {
    return new Link();
  }

  @Override
  public void onCreate() {
    super.onCreate();
    tunnel = new QuickTunnel(this);
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(
                "work", "Active workspace", NotificationManager.IMPORTANCE_LOW));
    startForeground(4, notification());
    main.postDelayed(inboxCheck,15000);
    setup();
  }

  Notification notification() {
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            0,
            new Intent(this, Workbench.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    PendingIntent stop =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, ShellService.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    String detail =
        ready
            ? sessions.size()
                + " terminal tab"
                + (sessions.size() == 1 ? "" : "s")
                + (site == null ? "" : " · Local site running")
                + (tunnel.port == 0 ? "" : " · Sharing port " + tunnel.port)
            : status;
    return new Notification.Builder(this, "work")
        .setSmallIcon(com.termux.R.drawable.doge_icon)
        .setContentTitle("DogeShell workspace")
        .setContentText(detail)
        .setContentIntent(open)
        .setOngoing(true)
        .addAction(new Notification.Action.Builder(null, "End workspace", stop).build())
        .build();
  }

  @Override
  public int onStartCommand(Intent i, int flags, int id) {
    if (i != null && "stop".equals(i.getAction())) {
      forgetNetworkJobs();
      if (listener instanceof Workbench) ((Workbench) listener).finish();
      stopSelf();
    }
    return START_STICKY;
  }

  void setup() {
    if (installing || ready) return;
    installing = true;
    failure = null;
    worker.execute(
        () -> {
          try {
            Linux.install(
                this,
                message ->
                    main.post(
                        () -> {
                          status = message;
                          changed();
                        }));
            main.post(
                () -> {
                  if (closed) return;
                  installing = false;
                  ready = true;
                  newShell(Paths.get(Linux.HOME));
                  restoreNetworkJobs();
                });
          } catch (Exception e) {
            Log.e("DogeShell", "Linux installation", e);
            main.post(
                () -> {
                  installing = false;
                  failure = String.valueOf(e.getMessage());
                  status = "Setup needs attention";
                  changed();
                });
          }
        });
  }

  void stopVpnSite() {
    if (vpnSite != null)
      try {
        vpnSite.close();
      } catch (IOException ignored) {
      } finally {
        vpnSite = null;
      }
  }

  void forgetNetworkJobs() {
    tunnel.stop();
    getSharedPreferences("ui", 0).edit().remove("siteActive").apply();
  }

  void restoreNetworkJobs() {
    SharedPreferences ui = getSharedPreferences("ui", 0);
    if (ui.getBoolean("siteActive", false)) {
      worker.execute(
          () -> {
            try {
              Path home = Paths.get(Linux.HOME);
              Path root = Workspace.below(home, ui.getString("site", "site"));
              Workspace.checked(home, root);
              SiteServer restored =
                  new SiteServer(root, Integer.parseInt(ui.getString("sitePort", "8080")));
              main.post(
                  () -> {
                    if (closed || site != null) {
                      try {
                        restored.close();
                      } catch (IOException ignored) {
                      }
                      return;
                    }
                    site = restored;
                    changed();
                  });
            } catch (Exception e) {
              ui.edit().remove("siteActive").apply();
              Log.w("DogeShell", "Could not restore local site", e);
            }
          });
    }
    tunnel.restore();
  }

  TerminalSession newShell(Path cwd) {
    return create(
        "Shell " + (++sequence),
        cwd,
        Linux.BASH,
        new String[] {"bash", "--rcfile", new File(getFilesDir(), "shell.rc").toString(), "-i"});
  }

  TerminalSession create(String name, Path cwd, String executable, String[] args) {
    if (sessions.size() >= 12)
      throw new IllegalStateException("Close a tab before opening another (12 tab limit)");
    TerminalSession s =
        new TerminalSession(executable, cwd.toString(), args, Linux.environment(this), 4000, this);
    s.mSessionName = name;
    sessions.add(s);
    if (!(args.length > 1 && "--rcfile".equals(args[1]))) toolStarts.put(s,System.nanoTime());
    changed();
    return s;
  }

  void closeTab(TerminalSession s) {
    if (s.getEmulator() != null) s.finishIfRunning();
    sessions.remove(s);
    if (sessions.isEmpty()) newShell(Paths.get(Linux.HOME));
    else changed();
  }

  void changed() {
    if (closed) return;
    if (listener != null) listener.state();
    getSystemService(NotificationManager.class).notify(4, notification());
  }

  @Override
  public void onDestroy() {
    closed = true;
    main.removeCallbacks(inboxCheck);
    inboxWorker.shutdownNow();
    listener = null;
    for (TerminalSession s : sessions) if (s.getEmulator() != null) s.finishIfRunning();
    if (site != null)
      try {
        site.close();
      } catch (IOException ignored) {
      }
    stopVpnSite();
    tunnel.close();
    worker.shutdown();
    super.onDestroy();
  }

  public void onTextChanged(TerminalSession s) {
    if (listener != null) listener.frame(s);
  }

  public void onTitleChanged(TerminalSession s) {}

  public void onSessionFinished(TerminalSession s) {
    toolEnds.put(s,System.nanoTime());
    changed();
  }

  public void onCopyTextToClipboard(TerminalSession s, String text) {
    if (listener != null) listener.clip(text);
  }

  public void onPasteTextFromClipboard(TerminalSession s) {
    if (listener != null) listener.paste(s);
  }

  public void onBell(TerminalSession s) {}

  public void onColorsChanged(TerminalSession s) {
    onTextChanged(s);
  }

  public void onTerminalCursorStateChange(boolean state) {}

  public Integer getTerminalCursorStyle() {
    return null;
  }

  public void logError(String t, String m) {
    Log.e(t, m);
  }

  public void logWarn(String t, String m) {
    Log.w(t, m);
  }

  public void logInfo(String t, String m) {
    Log.i(t, m);
  }

  public void logDebug(String t, String m) {
    Log.d(t, m);
  }

  public void logVerbose(String t, String m) {
    Log.v(t, m);
  }

  public void logStackTraceWithMessage(String t, String m, Exception e) {
    Log.e(t, m, e);
  }

  public void logStackTrace(String t, Exception e) {
    Log.e(t, "Terminal", e);
  }
}
