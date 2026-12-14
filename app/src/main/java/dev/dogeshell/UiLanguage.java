package dev.dogeshell;

import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import org.json.JSONObject;

public final class UiLanguage extends Application {
  static final String[] TAGS = {"en", "hi", "ur", "ru", "zh-CN"};
  static final String[] NAMES = {"English", "हिन्दी", "اردو", "Русский", "简体中文"};
  private static volatile JSONObject catalog = new JSONObject();
  static String tag(Context c) {
    String saved = c.getSharedPreferences("ui", 0).getString("language", "en");
    return Arrays.asList(TAGS).contains(saved) ? saved : "en";
  }
  static Context localized(Context c) {
    Configuration cfg = new Configuration(c.getResources().getConfiguration());
    Locale language = Locale.forLanguageTag(tag(c));
    cfg.setLocale(language);
    cfg.setLayoutDirection(language);
    return c.createConfigurationContext(cfg);
  }
  @Override public void onCreate() {
    super.onCreate();
    load(this);
  }
  private static void load(Context c) {
    String lang = tag(c);
    JSONObject next = new JSONObject();
    if (!"en".equals(lang)) {
      try (InputStream input = c.getAssets().open("ui-" + lang + ".json")) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        for (int n; (n = input.read(chunk)) != -1;) buffer.write(chunk, 0, n);
        next = new JSONObject(buffer.toString("UTF-8"));
      } catch (Exception e) {
        android.util.Log.e("DogeShell", "Could not load language catalog", e);
      }
    }
    catalog = next;
  }
  static String text(String value) {
    if (value == null) return null;
    String key = value.trim();
    if (key.isEmpty() || !catalog.has(key)) return value;
    int start = value.indexOf(key);
    return value.substring(0,start) + catalog.optString(key,key) + value.substring(start+key.length());
  }
  static String[] choices(String[] english) {
    String[] translated = english.clone();
    for (int i=0;i<translated.length;i++) translated[i]=text(translated[i]);
    return translated;
  }
  static void choose(Workbench a, boolean first) {
    new AlertDialog.Builder(a).setTitle(first ? "Choose your language" : text("Language"))
        .setSingleChoiceItems(NAMES, first ? -1 : Arrays.asList(TAGS).indexOf(tag(a)), (d,i) -> {
          a.prefs.edit().putString("language", TAGS[i]).apply();
          load(a);
          d.dismiss();
          a.recreate();
        }).setCancelable(!first).show();
  }
}
