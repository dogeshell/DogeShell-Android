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
  void resume(){active=true;started=SystemClock.elapsedRealtime();tick.run();}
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
  void settings(LinearLayout parent){
    a.card(parent,"Usage reports and notices",token().isEmpty()?"Off · Choose what to share":"On · Manage reporting",()->{
      boolean enabled=!token().isEmpty();
      new AlertDialog.Builder(a).setTitle("Optional usage reports")
        .setMessage("While DogeShell is open, send a random installation ID, Android API level, theme, foreground time, tool-launch count and recent crash count to dogeshellpanel.xyz. The server sees your network address. Reports expire after 30 days. Receive update and community messages here.")
        .setNegativeButton("Close",null).setPositiveButton(enabled?"Turn off":"Enable",(d,i)->{
          if(enabled){send(true);a.prefs.edit().remove("reportToken").remove("reportMs").remove("noticeSeen").remove("toolLaunches").remove("reportSince").apply();}
          else{a.prefs.edit().putString("reportToken",UUID.randomUUID().toString()).putLong("reportSince",System.currentTimeMillis()).apply();started=SystemClock.elapsedRealtime();send(false);}
          a.render();
        }).show();
    });
  }
  private void send(boolean forget){
    final String id=token();
    if(id.isEmpty()||(!forget&&busy))return;
    if(!forget)busy=true;
    final String theme=a.style.theme()[0];final long seconds=a.prefs.getLong("reportMs",0)/1000;
    long launches=a.prefs.getLong("toolLaunches",0);
    IO.execute(()->{
      HttpsURLConnection c=null;
      try{
        c=(HttpsURLConnection)new URL(API+(forget?"forget":"report")).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);
        c.setRequestMethod("POST");c.setRequestProperty("Authorization","Bearer "+id);
        c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);
        JSONObject p=new JSONObject().put("seconds",seconds).put("sdk",android.os.Build.VERSION.SDK_INT).put("theme",theme).put("launches",launches).put("crashes",forget?-1:recentCrashes());
        try(OutputStream out=c.getOutputStream()){out.write(p.toString().getBytes(StandardCharsets.UTF_8));}
        if(c.getResponseCode()!=200||forget)return;
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(InputStream in=c.getInputStream()){byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(buf.size()+n>4096)return;buf.write(b,0,n);}}
        JSONObject notice=new JSONObject(buf.toString("UTF-8")).optJSONObject("notice");
        if(notice!=null)handler.post(()->display(id,notice));
      }catch(Exception ignored){/* Retry on the next foreground report. */}
      finally{if(c!=null)c.disconnect();if(!forget)handler.post(()->busy=false);}
    });
  }
  private void display(String id,JSONObject notice){
    String link=notice.optString("link");long time=notice.optLong("time");
    if(!active||a.isFinishing()||!a.hasWindowFocus()||!id.equals(token())||time<=a.prefs.getLong("noticeSeen",0))return;
    if(!link.equals("https://t.me/dogeshell")&&!link.equals("https://github.com/dogeshell/DogeShell-Android/releases/latest"))return;
    a.prefs.edit().putLong("noticeSeen",time).apply();
    new AlertDialog.Builder(a).setTitle("DogeShell notice").setMessage(notice.optString("title")+"\n\n"+link)
      .setNegativeButton("Dismiss",null).setPositiveButton("Open link",(d,i)->{try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(link)));}catch(android.content.ActivityNotFoundException e){a.toast("No browser available");}}).show();
  }
}
