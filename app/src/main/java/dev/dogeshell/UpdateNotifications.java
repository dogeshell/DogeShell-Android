package dev.dogeshell;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.termux.R;

public final class UpdateNotifications extends FirebaseMessagingService {
  static final String CHANNEL = "doge_updates";
  static final int NOTICE_ID = 2801;
  static Uri destination(String text) {
    if (text == null || text.length() > 1800 || text.indexOf('\\') >= 0) return null;
    try {
      java.net.URI url = new java.net.URI(text);
      if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null || url.getRawUserInfo() != null) return null;
      return Uri.parse(url.toASCIIString());
    } catch (java.net.URISyntaxException invalid) { return null; }
  }

  static Intent browser(Context context, Uri url) {
    Intent view = new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE);
    Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")).addCategory(Intent.CATEGORY_BROWSABLE);
    android.content.pm.ResolveInfo handler=context.getPackageManager().resolveActivity(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
    if (handler != null && handler.activityInfo != null && !"android".equals(handler.activityInfo.packageName)) {
      view.setPackage(handler.activityInfo.packageName);
      if (view.resolveActivity(context.getPackageManager()) == null) view.setPackage(null);
    }
    return view;
  }

  static NotificationChannel channel(Context context) {
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel(
        CHANNEL, UiLanguage.text("DogeShell updates"), NotificationManager.IMPORTANCE_DEFAULT));
    return manager.getNotificationChannel(CHANNEL);
  }

  static synchronized boolean post(Context context, String body, String link, long time) {
    SharedPreferences prefs = context.getSharedPreferences("ui", MODE_PRIVATE);
    if (!prefs.getBoolean("detailConsent", false) || prefs.getString("reportToken", "").isEmpty()
        || body == null || body.trim().isEmpty() || time <= 0) return false;
    if (time <= prefs.getLong("noticeSeen", 0)) return true;
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (!manager.areNotificationsEnabled() || channel(context).getImportance() == NotificationManager.IMPORTANCE_NONE) return false;

    Uri url=destination(link);
    Intent open=url==null ? new Intent(context, Workbench.class) : browser(context,url);
    PendingIntent launch=PendingIntent.getActivity(context,NOTICE_ID,open,PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder notification=new Notification.Builder(context,CHANNEL)
        .setSmallIcon(R.drawable.doge_icon).setContentTitle(UiLanguage.text("DogeShell update")).setContentText(body)
        .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true)
        .setContentIntent(launch).setVisibility(Notification.VISIBILITY_PRIVATE);
    if(url!=null){
      notification.setSubText(url.getHost());
      notification.addAction(new Notification.Action.Builder(null,UiLanguage.text("Open link"),launch).build());
    }
    try {
      manager.notify(NOTICE_ID, notification.build());
    } catch (SecurityException denied) {
      return false;
    }
    prefs.edit().putLong("noticeSeen", time).apply();
    return true;
  }

  // Android batches background polls. This reads queued notices without recording usage.
  static void scheduleInbox(Context context) {
    JobScheduler jobs = context.getSystemService(JobScheduler.class);
    JobInfo previous=jobs.getPendingJob(NOTICE_ID);
    if (previous == null || !previous.isPersisted()) {
      jobs.schedule(new JobInfo.Builder(NOTICE_ID, new ComponentName(context, InboxJob.class))
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
          .setPersisted(true).setPeriodic(15 * 60 * 1000L).build());
    }
  }

  static JSONObject readInbox(String installation) {
        HttpsURLConnection connection = null;
        JSONObject latest = null;
        try {
          connection = (HttpsURLConnection) new URL("https://dogeshellpanel.xyz/doge/api/inbox").openConnection();
          connection.setInstanceFollowRedirects(false);
          connection.setConnectTimeout(10000);
          connection.setReadTimeout(10000);
          connection.setRequestProperty("Authorization", "Bearer " + installation);
          if (connection.getResponseCode() == 200) {
            try (InputStream input = connection.getInputStream()) {
              ByteArrayOutputStream bytes = new ByteArrayOutputStream();
              byte[] chunk = new byte[512];
              for (int n; (n = input.read(chunk)) != -1;) {
                if (bytes.size() + n > 4096) throw new java.io.IOException("Oversize inbox");
                bytes.write(chunk, 0, n);
              }
              latest = new JSONObject(bytes.toString("UTF-8")).optJSONObject("notice");
            }
          }
        } catch (Exception unavailable) {
          // Android will schedule the next periodic check when network is available.
        } finally {
          if (connection != null) connection.disconnect();
        }
        return latest;
  }

  public static final class InboxJob extends JobService {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> operation;
    private int generation;

    @Override public boolean onStartJob(JobParameters params) {
      SharedPreferences prefs = getSharedPreferences("ui", MODE_PRIVATE);
      String installation = prefs.getString("reportToken", "");
      if (installation.isEmpty() || !prefs.getBoolean("detailConsent", false)) return false;
      int current = ++generation;
      operation = io.submit(() -> {
        final JSONObject notice = readInbox(installation);
        main.post(() -> {
          if (current != generation) return;
          if (notice != null && installation.equals(prefs.getString("reportToken", ""))) {
            post(this, notice.optString("title"), notice.optString("link"), notice.optLong("time"));
          }
          jobFinished(params, false);
        });
      });
      return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
      ++generation;
      if (operation != null) operation.cancel(true);
      return false;
    }

    @Override public void onDestroy() {
      ++generation;
      io.shutdownNow();
      super.onDestroy();
    }
  }

  @Override public void onMessageReceived(RemoteMessage message) {
    String text = message.getData().get("body");
    if (text == null && message.getNotification() != null) text = message.getNotification().getBody();
    long time = message.getSentTime();
    String noticeTime = message.getData().get("noticeTime");
    if (noticeTime != null) {
      try { time = Long.parseLong(noticeTime); } catch (NumberFormatException invalid) { return; }
    }
    post(this, text, message.getData().get("link"), time);
  }
}
