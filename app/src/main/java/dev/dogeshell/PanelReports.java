package dev.dogeshell;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.LinearLayout;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class PanelReports {
  private static final String API="https://dogeshellpanel.xyz/doge/api/";
  private static final ExecutorService IO=Executors.newSingleThreadExecutor();
  private final Workbench a;
  private final Handler handler=new Handler(Looper.getMainLooper());
  private boolean active, busy;
  private long started;
  PanelReports(Workbench a){this.a=a;}
  private String token(){return a.prefs.getString("reportToken","");}
  private void account(){
    long now=SystemClock.elapsedRealtime();
    if(started!=0 && !token().isEmpty())a.prefs.edit().putLong("reportMs",a.prefs.getLong("reportMs",0)+now-started).apply();
    started=now;
  }
  void resume(){if(a.prefs.getBoolean("detailConsent",false) && !token().isEmpty())preparePush();active=true;started=SystemClock.elapsedRealtime();tick.run();}
  void pause(){account();active=false;started=0;handler.removeCallbacks(tick);}
  private final Runnable tick=new Runnable(){public void run(){
    if(!active)return;
    if(!token().isEmpty()){account();send(false);}
    handler.postDelayed(this,60000);
  }};
  void recordToolLaunch(){
    if(!token().isEmpty())a.prefs.edit().putLong("toolLaunches",a.prefs.getLong("toolLaunches",0)+1).apply();
  }
  private int recentCrashes(){
    if(android.os.Build.VERSION.SDK_INT<30)return -1;
    long since=Math.max(a.prefs.getLong("reportSince",System.currentTimeMillis()),System.currentTimeMillis()-86400000L);
    int count=0;
    try{
      android.app.ActivityManager manager=a.getSystemService(android.app.ActivityManager.class);
      for(android.app.ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(null,0,32)){
        if(exit.getTimestamp()<since)continue;
        int why=exit.getReason();
        if(why==android.app.ApplicationExitInfo.REASON_CRASH || why==android.app.ApplicationExitInfo.REASON_CRASH_NATIVE)count++;
      }
      return count;
    }catch(RuntimeException unavailable){return -1;}
  }
  private String status="Waiting for a check-in";
  void offerConnection(){
    if(a.prefs.getBoolean("panelOfferSeen",false))return;
    a.prefs.edit().putBoolean("panelOfferSeen",true).apply();
    if (!token().isEmpty()) return;
    new AlertDialog.Builder(a)
      .setTitle(UiLanguage.text("Permissions and device reports"))
      .setMessage(UiLanguage.text("Android controls notification permission. DogeShell uses the file picker when you choose files and asks separately if you connect a VPN or install an APK.\n\n")+disclosure())
      .setNegativeButton(UiLanguage.text("Continue without sharing"), null)
      .setPositiveButton(UiLanguage.text("Enable reports"), (dialog, which) -> enableReports())
      .show();
  }
  private String disclosure(){
    return UiLanguage.text("DogeShell will send the admin at dogeshellpanel.xyz a random installation ID, model, installation date, Android API level, battery and charging status, connection type, theme, foreground time, tool-launch count and recent crash count while the app is open. The server sees your network address. Reports expire after 30 days. Firebase registers this installation for push updates. Android can also check the notice inbox in the background. You can turn sharing off in Style.");
  }
  private void enableReports(){
    android.content.SharedPreferences.Editor edit=a.prefs.edit().putBoolean("detailConsent",true);
    if(token().isEmpty()){
      edit.putString("reportToken",UUID.randomUUID().toString()).putLong("reportSince",System.currentTimeMillis());
      started=SystemClock.elapsedRealtime();
    }
    edit.apply();
    preparePush();
    send(false);
    a.render();
  }
  void settings(LinearLayout parent){
    android.app.NotificationManager manager = a.getSystemService(android.app.NotificationManager.class);
    android.app.NotificationChannel channel = manager.getNotificationChannel(UpdateNotifications.CHANNEL);
    boolean allowed = manager.areNotificationsEnabled() &&
        (channel == null || channel.getImportance() != android.app.NotificationManager.IMPORTANCE_NONE);
    a.card(parent, "Android notifications", allowed ? UiLanguage.text("Allowed · Review notification settings") : UiLanguage.text("Blocked · Open notification settings"), () -> {
      Intent settings = channel == null || !manager.areNotificationsEnabled()
          ? new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
          : new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
              .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, UpdateNotifications.CHANNEL);
      settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName());
      a.startActivity(settings);
    });
    a.card(parent,"Usage reports and notices",token().isEmpty()?"Off · Choose what to share":UiLanguage.text("On")+" · "+UiLanguage.text(status),this::consent);
  }
  private String pushToken="";
  private boolean pushChanged;
  private void preparePush(){
    String installation=token();
    if(installation.isEmpty())return;
    UpdateNotifications.channel(a);
    UpdateNotifications.scheduleInbox(a);
    com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnSuccessListener(value->{
      if(installation.equals(token()) && a.prefs.getBoolean("detailConsent",false)){if(!value.equals(pushToken)){ pushToken=value;pushChanged=true;if(active && !busy)send(false); }}
    }).addOnFailureListener(e -> feedback(installation,UiLanguage.text("Push registration failed. Check Google Play services and sync again.")));
  }
  private void consent(){
      boolean enabled=!token().isEmpty();
      boolean detailed=a.prefs.getBoolean("detailConsent",false);
      AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle(UiLanguage.text("Usage reports and notices"))
        .setMessage(disclosure()).setNegativeButton(UiLanguage.text("Close"),null);
      if(enabled){
        if(detailed)dialog.setNeutralButton(UiLanguage.text("Sync now"),(d,i)->{preparePush();send(false);});
        else dialog.setNeutralButton(UiLanguage.text("Enable device details"),(d,i)->enableReports());
        dialog.setPositiveButton(UiLanguage.text("Turn off"),(d,i)->{
          pushToken="";
          a.getSystemService(android.app.job.JobScheduler.class).cancel(UpdateNotifications.NOTICE_ID);
          a.getSystemService(android.app.NotificationManager.class).cancel(UpdateNotifications.NOTICE_ID);
          if(detailed)com.google.firebase.messaging.FirebaseMessaging.getInstance().deleteToken();
          send(true);
          a.prefs.edit().remove("detailConsent").remove("reportToken").remove("reportMs")
            .remove("noticeSeen").remove("toolLaunches").remove("reportSince").apply();
          a.render();
        });
      }else dialog.setPositiveButton(UiLanguage.text("Enable reports"),(d,i)->enableReports());
      dialog.show();
  }
  private void addDetails(JSONObject payload) throws Exception {
    payload.put("model",android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL);
    payload.put("installed",a.getPackageManager().getPackageInfo(a.getPackageName(),0).firstInstallTime);
    Intent battery=a.registerReceiver(null,new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    if(battery!=null){
      int level=battery.getIntExtra("level",-1),scale=battery.getIntExtra("scale",-1);
      if(level>=0 && scale>0)payload.put("battery",Math.round(100f*level/scale));
      payload.put("plugged",battery.getIntExtra("plugged",0)!=0);
    }
    android.net.ConnectivityManager cm=a.getSystemService(android.net.ConnectivityManager.class);
    android.net.NetworkCapabilities net=cm.getNetworkCapabilities(cm.getActiveNetwork());
    payload.put("network",net==null?"Unavailable":net.hasTransport(4)?"VPN":net.hasTransport(1)?"Wi-Fi":net.hasTransport(0)?"Cellular":"Other");
  }
  private void feedback(String id,String message){
    handler.post(()->{if(id.equals(token())){status=message;if(active && a.page==3)a.render();}});
  }
  private void send(boolean forget){
    final String id=token();
    if(id.isEmpty()||(!forget&&busy))return;
    if(!forget){busy=true;status="Checking in…";}
    final String theme=a.style.theme()[0];final long seconds=a.prefs.getLong("reportMs",0)/1000;
    final String push=pushToken;
    pushChanged=false;
    long launches=a.prefs.getLong("toolLaunches",0);
    IO.execute(()->{
      HttpsURLConnection c=null;
      try{
        c=(HttpsURLConnection)new URL(API+(forget?"forget":"report")).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);
        c.setRequestMethod("POST");c.setRequestProperty("Authorization","Bearer "+id);
        c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);
        JSONObject p=new JSONObject().put("seconds",seconds).put("sdk",android.os.Build.VERSION.SDK_INT).put("theme",theme).put("launches",launches).put("crashes",forget?-1:recentCrashes());
        if(!forget && a.prefs.getBoolean("detailConsent",false)){addDetails(p);if(!push.isEmpty())p.put("pushToken",push).put("pushFormat",2);}
        try(OutputStream out=c.getOutputStream()){out.write(p.toString().getBytes(StandardCharsets.UTF_8));}
        int code=c.getResponseCode();
        if(forget)return;
        if(code!=200){feedback(id,UiLanguage.text("Check-in failed")+" (HTTP "+code+")");return;}
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(InputStream in=c.getInputStream()){byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(buf.size()+n>4096)return;buf.write(b,0,n);}}
        JSONObject notice=new JSONObject(buf.toString("UTF-8")).optJSONObject("notice");
        feedback(id,UiLanguage.text("Last check-in")+" "+java.text.DateFormat.getTimeInstance().format(new java.util.Date()));
        if(notice!=null)handler.post(()->display(id,notice));
      }catch(Exception ignored){if(!forget)feedback(id,"Could not reach panel · retry in one minute");}
      finally{if(c!=null)c.disconnect();if(!forget)handler.post(()->{busy=false;if(active && pushChanged && !token().isEmpty())send(false);});}
    });
  }
  private void display(String id,JSONObject notice){
    String link=notice.optString("link");long time=notice.optLong("time");
    if(!active||a.isFinishing()||!a.hasWindowFocus()||!id.equals(token())||time<=a.prefs.getLong("noticeSeen",0))return;
    Uri url = UpdateNotifications.destination(link);
    if(url==null)return;
    if (a.prefs.getBoolean("detailConsent",false) &&
        UpdateNotifications.post(a, notice.optString("title"), link, time)) return;
    a.prefs.edit().putLong("noticeSeen",time).apply();
    new AlertDialog.Builder(a).setTitle(UiLanguage.text("DogeShell notice")).setMessage(notice.optString("title")+"\n\n"+link)
      .setNegativeButton(UiLanguage.text("Dismiss"),null).setPositiveButton(UiLanguage.text("Open link"),(d,i)->{try{a.startActivity(UpdateNotifications.browser(a,url));}catch(android.content.ActivityNotFoundException e){a.toast(UiLanguage.text("No browser available"));}}).show();
  }
}
