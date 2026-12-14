package dev.dogeshell;

import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class LocalInspector {
  static void open(Workbench app) {
    SiteServer site = app.service.site;
    if (site == null) { app.toast(UiLanguage.text("Start a local website to inspect its requests.")); return; }
    LinearLayout box = app.box(true);
    app.pad(box,16,8);
    EditText path = app.tools.field(box, "Request path", "/", false);
    TextView log = app.label("", 13, Workbench.TEXT, true);
    log.setTextIsSelectable(true);
    Runnable refresh = () -> {
      String history = site.history();
      log.setText(history.isEmpty() ? UiLanguage.text("No requests yet") : history);
    };
    LinearLayout row = app.horizontal(box);
    for (String method : new String[]{"GET","HEAD"}) {
      app.action(row, "Send " + method, () -> {
        String target = path.getText().toString().trim();
        app.work(() -> site.preview(method, target), code -> refresh.run());
      });
    }
    app.action(row,"Refresh",refresh);
    app.action(row,"Clear",() -> {site.clearHistory();refresh.run();});
    android.widget.ScrollView scroll = new android.widget.ScrollView(app);
    scroll.addView(log);
    box.addView(scroll,-1,app.dp(200));
    refresh.run();
    new AlertDialog.Builder(app).setTitle(UiLanguage.text("Local HTTP inspector")).setView(box)
        .setPositiveButton(UiLanguage.text("Close"),null).show();
  }
}
