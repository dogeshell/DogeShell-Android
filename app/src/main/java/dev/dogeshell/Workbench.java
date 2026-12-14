package dev.dogeshell;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.termux.terminal.*;
import com.termux.view.TerminalView;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class Workbench extends Activity implements ShellService.Listener {
  static final int BG = 0xff101219,
      SURFACE = 0xff1c202c,
      LINE = 0xff363c49,
      TEXT = 0xffedf0f5,
      MUTED = 0xffa6adbf;
  static final String[] PAGES = {"Terminal", "Files", "Tools", "Style", "Contact Us"};
  int accent = 0xff9cbeed, page = 0;
  LinearLayout root, body, nav;
  SharedPreferences prefs;
  ShellService service;
  TerminalSession active, secondary;
  final Map<TerminalSession, TerminalView> visible = new LinkedHashMap<>();
  final Path home = Paths.get(Linux.HOME);
  FilePanel files;
  ToolPanel tools;
  StylePanel style;
  AiPanel ai;
  VpnPanel vpn;
  ApkStudio studio;
  StudioAds ads;
  private boolean onboardingStarted;
  boolean bound, ctrl, alt, split;
  String restoreSession, restoreSecond;
  Button ctrlButton, altButton;
  private final ServiceConnection connection =
      new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder binder) {
          service = ((ShellService.Link) binder).get();
          service.listener = Workbench.this;
          for (TerminalSession s : service.sessions) {
            if (s.mHandle.equals(restoreSession)) active = s;
            if (s.mHandle.equals(restoreSecond)) secondary = s;
          }
          render();
        }

        public void onServiceDisconnected(ComponentName n) {
          service = null;
          render();
        }
      };

  PanelReports reports;
  ContactPage contact;
  FloatingTerminal floating;
  private static final int OVERLAY_ACCESS = 93;

  void toggleFloating() {
    if (floating != null) { closeFloating(); return; }
    if (!android.provider.Settings.canDrawOverlays(this)) {
      confirm(UiLanguage.text("Float the current terminal?"), "Allow DogeShell to display a movable terminal above other apps. Close the window with × at any time.", () -> {
        try {
          startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
              android.net.Uri.parse("package:" + getPackageName())), OVERLAY_ACCESS);
        } catch (ActivityNotFoundException e) { error(UiLanguage.text("Android overlay settings are unavailable on this device.")); }
      });
      return;
    }
    if (active == null || service == null) return;
    floating = new FloatingTerminal(this, active);
    try {
      floating.show();
      render();
      moveTaskToBack(true);
    } catch (RuntimeException unavailable) {
      closeFloating();
      error(UiLanguage.text("Android could not display the floating terminal. Check display-over-apps access."));
    }
  }
  void restoreFloating() {
    if (floating == null) return;
    active = floating.session;
    startActivity(new Intent(this, Workbench.class)
        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    page = 0;
    closeFloating();
  }

  void windowMenu(View anchor) {
    PopupWindow menu = new PopupWindow(this);
    LinearLayout choices = box(false);
    choices.setBackground(shape(SURFACE,LINE,14));
    pad(choices,6,4);
    String[] icons = {"×","−","⛶"};
    String[] names = {"Close tab","Minimize","Maximize"};
    for (int i=0; i<names.length; i++) {
      final int action=i;
      Button choice=button(icons[i]+"\n"+UiLanguage.text(names[i]),()->{
        menu.dismiss();
        if (action==0 && active!=null) {
          TerminalSession selected=active;
          confirm(UiLanguage.text("Close ")+selected.mSessionName+"?", "The process in this tab will end.", () -> service.closeTab(selected));
        } else if (action==1) moveTaskToBack(true);
        else if (action==2) {
          prefs.edit().putBoolean("focusMode",true).apply();
          go(0);
        }
      });
      choice.setTextSize(13);
      choice.setEnabled(action==1 || active!=null);
      choices.addView(choice,dp(82),dp(60));
    }
    menu.setContentView(choices);
    menu.setBackgroundDrawable(shape(SURFACE,LINE,14));
    menu.setWidth(-2); menu.setHeight(-2);
    menu.setFocusable(true);
    menu.setOutsideTouchable(true);
    menu.setElevation(dp(8));
    menu.showAsDropDown(anchor);
    choices.setPivotX(0); choices.setPivotY(0);
    choices.setScaleX(.75f); choices.setScaleY(.75f);
    choices.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
  }

  void closeFloating() {
    if (floating == null) return;
    floating.remove();
    floating = null;
    if (!isFinishing() && !isDestroyed()) render();
  }


  @Override protected void attachBaseContext(Context base) {
    super.attachBaseContext(UiLanguage.localized(base));
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    prefs = getSharedPreferences("ui", 0);
    reports = new PanelReports(this);
    files = new FilePanel(this);
    tools = new ToolPanel(this);
    style = new StylePanel(this);
    ai = new AiPanel(this);
    vpn = new VpnPanel(this);
    studio = new ApkStudio(this);
    ads = new StudioAds(this);
    if (state != null) {
      page = state.getInt("page");
      split = state.getBoolean("split");
      restoreSession = state.getString("active");
      restoreSecond = state.getString("second");
      files.dir = Paths.get(state.getString("dir", Linux.HOME));
      String pending = state.getString("export");
      if (pending != null) files.exportFile = Paths.get(pending);
      String importing = state.getString("import");
      if (importing != null) files.importDir = Paths.get(importing);
    }
    Intent i = new Intent(this, ShellService.class);
    startForegroundService(i);
    bound = bindService(i, connection, BIND_AUTO_CREATE);
    render();
    if (!prefs.contains("language")) UiLanguage.choose(this, true);
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("page", page);
    b.putBoolean("split", split);
    if (active != null) b.putString("active", active.mHandle);
    if (secondary != null) b.putString("second", secondary.mHandle);
    b.putString("dir", files.dir.toString());
    if (files.exportFile != null) b.putString("export", files.exportFile.toString());
    if (files.importDir != null) b.putString("import", files.importDir.toString());
  }

  @Override
  public void onConfigurationChanged(Configuration config) {
    super.onConfigurationChanged(config);
    if (floating != null) floating.resize();
    if (page == 0) render();
  }

  @Override protected void onStart() {
    super.onStart();
    if (ads != null) ads.startSession();
  }

  @Override protected void onPause() {
    reports.pause();
    if (ads != null) { ads.activityPaused(); ads.pause(); }
    super.onPause();
  }

  @Override protected void onResume() {
    super.onResume();
    if (floating != null && !android.provider.Settings.canDrawOverlays(this)) closeFloating();
    reports.resume();
    if (ads != null) { ads.resume(); ads.activityResumed(); }
  }

  @Override
  protected void onDestroy() {
    if (service != null && service.listener == this) service.listener = null;
    if (floating != null) { floating.remove(); floating = null; }
    if (contact != null) contact.close();
    ads.destroy();
    vpn.close();
    if (bound) unbindService(connection);
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    if (page == 1 && files.back()) return;
    if (page != 0) {
      go(0);
      return;
    }
    moveTaskToBack(true);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == OVERLAY_ACCESS) {
      if (android.provider.Settings.canDrawOverlays(this) && floating == null) toggleFloating();
      else toast(UiLanguage.text("Floating terminal needs display-over-apps access"));
      return;
    }
    if (request >= 81 && request <= 83) {
      vpn.result(request, result, data);
      return;
    }
    if (request == 85 || request == 86 || request == 87) {
      if (result == RESULT_OK && data != null && data.getData() != null)
        studio.result(request, data.getData());
      return;
    }
    if (result == RESULT_OK && data != null && data.getData() != null)
      files.result(request, data.getData());
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (service != null
        && service.ready
        && e.getAction() == KeyEvent.ACTION_DOWN
        && e.getRepeatCount() == 0
        && e.isCtrlPressed()
        && e.isShiftPressed()) {
      switch (e.getKeyCode()) {
        case KeyEvent.KEYCODE_T:
          addShell(home);
          return true;
        case KeyEvent.KEYCODE_F:
          go(1);
          return true;
        case KeyEvent.KEYCODE_V:
          if (active != null) paste(active);
          return true;
        case KeyEvent.KEYCODE_D:
          toggleSplit();
          return true;
      }
    }
    return super.dispatchKeyEvent(e);
  }

  public void state() {
    if (!isFinishing() && !isDestroyed()) render();
  }

  public void frame(TerminalSession s) {
    if (floating != null && floating.session == s) floating.terminal.onScreenUpdated();
    TerminalView v = visible.get(s);
    if (v != null) v.onScreenUpdated();
  }

  public void clip(String text) {
    if (!hasWindowFocus()) return;
    new AlertDialog.Builder(this)
        .setTitle(UiLanguage.text("Copy terminal text?"))
        .setMessage(text.length() > 200 ? text.substring(0, 200) + "…" : text)
        .setNegativeButton(UiLanguage.text("Cancel"), null)
        .setPositiveButton(UiLanguage.text("Copy"), (d, w) -> copy(text))
        .show();
  }

  void copy(String value) {
    getSystemService(ClipboardManager.class)
        .setPrimaryClip(ClipData.newPlainText("DogeShell", value));
  }

  public void paste(TerminalSession s) {
    if (!hasWindowFocus() || s.getEmulator() == null) return;
    ClipData data = getSystemService(ClipboardManager.class).getPrimaryClip();
    if (data == null || data.getItemCount() == 0) return;
    CharSequence text = data.getItemAt(0).getText();
    if (text != null) s.getEmulator().paste(text.toString());
  }

  int dp(float n) {
    return (int) (getResources().getDisplayMetrics().density * n + .5f);
  }

  LinearLayout box(boolean vertical) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(vertical ? 1 : 0);
    return l;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  GradientDrawable shape(int fill, int border, int radius) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(fill);
    bg.setCornerRadius(dp(radius));
    if (border != 0) bg.setStroke(dp(1), border);
    return bg;
  }

  TextView label(String text, int size, int color, boolean mono) {
    TextView t = new TextView(this);
    t.setText(text);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(mono ? Typeface.MONOSPACE : Typeface.create("sans-serif-medium", 0));
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  Button button(String text, Runnable click) {
    Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
    b.setText(UiLanguage.text(text));
    b.setAllCaps(false);
    b.setTextSize(13);
    b.setTextColor(TEXT);
    b.setMinHeight(0);
    b.setMinimumHeight(0);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    pad(b, 11, 0);
    b.setOnClickListener(v -> click.run());
    return b;
  }

  void action(LinearLayout row, String name, Runnable run) {
    Button chip = button(name, run);
    chip.setTextSize(12);
    chip.setBackground(shape(SURFACE, LINE, 9));
    LinearLayout.LayoutParams pos = new LinearLayout.LayoutParams(-2, dp(34));
    pos.setMargins(dp(3), dp(5), dp(2), dp(5));
    row.addView(chip,pos);
  }

  void weight(LinearLayout row, View view) {
    boolean vertical = row.getOrientation() == 1;
    row.addView(view, new LinearLayout.LayoutParams(vertical ? -1 : 0, vertical ? 0 : -1, 1));
  }

  void line(LinearLayout l) {
    View line = new View(this);
    line.setBackgroundColor(LINE);
    l.addView(line, -1, 1);
  }

  LinearLayout horizontal(LinearLayout parent) {
    HorizontalScrollView scroll = new HorizontalScrollView(this);
    scroll.setHorizontalScrollBarEnabled(false);
    LinearLayout row = box(false);
    scroll.addView(row);
    parent.addView(scroll, -1, -2);
    return row;
  }

  LinearLayout scrolling() {
    ScrollView s = new ScrollView(this);
    LinearLayout inner = box(true);
    pad(inner, 16, 12);
    s.addView(inner);
    body.addView(s, -1, -1);
    return inner;
  }

  void title(LinearLayout l, String title, String sub) {
    TextView h = label(UiLanguage.text(title), 26, TEXT, false);
    l.addView(h);
    TextView t = label(UiLanguage.text(sub), 13, MUTED, false);
    pad(t, 0, 6);
    l.addView(t);
  }

  void card(LinearLayout l, String title, String detail, Runnable run) {
    LinearLayout card = box(false);
    card.setGravity(Gravity.CENTER_VERTICAL);
    pad(card, 11, 10);
    card.setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x227c9cc8), shape(SURFACE, LINE, 9), null));
    card.setFocusable(true);
    card.setOnClickListener(v -> run.run());
    ImageView icon = new ImageView(this);
    icon.setImageDrawable(new WorkspaceIcon(title,title.equals("End workspace")?0xffff777b:0xffcbd6e5,dp(22)));
    icon.setBackground(shape(0xff2a303d, LINE, 7));
    icon.setScaleType(ImageView.ScaleType.CENTER);
    card.addView(icon, dp(35),dp(35));
    LinearLayout copy=box(true);
    pad(copy,11,0);
    card.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
    copy.addView(label(UiLanguage.text(title), 16, TEXT, false));
    TextView small = label(UiLanguage.text(detail), 13, MUTED, false);
    small.setPadding(0, dp(3), 0, 0);
    copy.addView(small);
    card.addView(label("›",20,MUTED,false));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.topMargin = dp(8);
    l.addView(card, lp);
  }

  void toast(String s) {
    Toast.makeText(this, UiLanguage.text(s), Toast.LENGTH_SHORT).show();
  }

  void error(String s) {
    if (!isDestroyed() && !isFinishing())
      new AlertDialog.Builder(this)
          .setTitle(UiLanguage.text("Couldn’t finish"))
          .setMessage(UiLanguage.text(s))
          .setPositiveButton(UiLanguage.text("Close"), null)
          .show();
  }

  <T> void work(Callable<T> job, Consumer<T> result) {
    if (service == null) return;
    service.worker.execute(
        () -> {
          try {
            T value = job.call();
            runOnUiThread(
                () -> {
                  if (!isDestroyed() && !isFinishing()) result.accept(value);
                });
          } catch (Exception e) {
            runOnUiThread(() -> error(e.getMessage() == null ? e.toString() : e.getMessage()));
          }
        });
  }

  void openChannel() {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/dogeshell")));
    } catch (ActivityNotFoundException missingBrowser) {
      copy("https://t.me/dogeshell");
      toast(UiLanguage.text("Channel link copied"));
    }
  }

  @Override public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (prefs == null || !prefs.contains("language")) return;
    if (ads != null) ads.focusChanged(focused);
    if (focused && reports != null && !prefs.getBoolean("panelOfferSeen",false)) reports.offerConnection();
    else if (focused) welcomeWhenReady();
  }

  private void welcomeWhenReady() {
    if (!prefs.contains("language") || onboardingStarted || service == null || !service.ready || !hasWindowFocus()
        || isFinishing() || isDestroyed()) return;
    onboardingStarted = true;
    if (prefs.getBoolean("channelInviteSeen", false)) {
      ads.beginConsent();
      return;
    }
    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(UiLanguage.text("Join DogeShell"))
        .setMessage(UiLanguage.text("Get release announcements and Android coding tutorials on our Telegram channel."))
        .setPositiveButton(UiLanguage.text("Join on Telegram"), (d, n) -> openChannel())
        .setNegativeButton(UiLanguage.text("Later"), null).create();
    dialog.setOnDismissListener(d -> {
      prefs.edit().putBoolean("channelInviteSeen", true).apply();
      if (!isFinishing() && !isDestroyed()) ads.beginConsent();
    });
    dialog.show();
  }

  void go(int i) {
    if (i != page) ads.cancelPendingReward();
    if (page == 0 && i != 0)
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
    if (page == 2 && i != 2) ads.pause();
    if (page == 4 && i != 4 && contact != null) { contact.close(); contact = null; }
    page = i;
    render();
    if (i == 2) ads.resume();
  }

  void render() {
    visible.clear();
    ctrlButton = null;
    altButton = null;
    accent = style.accent();
    root = box(true);
    root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{0xff131922, BG, 0xff171a29}));
    getWindow().setStatusBarColor(0xff11131a);
    getWindow().setNavigationBarColor(BG);
    setContentView(root);
    LinearLayout header = box(false);
    header.setGravity(Gravity.CENTER_VERTICAL);
    pad(header, 13, 0);
    LinearLayout lights=box(false);
    lights.setGravity(Gravity.CENTER);
    lights.setFocusable(true);
    lights.setContentDescription(UiLanguage.text("Window controls: close, minimize, maximize"));
    lights.setOnClickListener(this::windowMenu);
    header.addView(lights,dp(52),dp(48));
    for (int color : new int[]{0xfffa685e, 0xfff7c052, 0xff52cb6b}) {
      View dot=new View(this);
      dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      dot.setBackground(shape(color,0,8));
      LinearLayout.LayoutParams d=new LinearLayout.LayoutParams(dp(8),dp(8));
      d.rightMargin=dp(5);
      lights.addView(dot,d);
    }
    TextView mark = label("›_", 16, 0xffa1edee, true);
    mark.setGravity(Gravity.CENTER);
    mark.setBackground(shape(SURFACE, LINE, 8));
    header.addView(mark, dp(32), dp(30));
    TextView word = label("DogeShell", 20, TEXT, false);
    pad(word, 9, 0);
    weight(header, word);
    TextView status =
        label(service != null && service.ready ? "●  "+UiLanguage.text("LOCAL") : "○  "+UiLanguage.text("SETUP"), 11, accent, true);
    status.setBackground(shape(SURFACE, LINE, 14));
    status.setTextColor(0xff98dbb0);
    pad(status,9,4);
    header.addView(status);
    boolean focused = page == 0 && service != null && service.ready && active != null
        && prefs.getBoolean("focusMode", false);
    if (!focused) root.addView(header, -1, dp(48));
    line(root);
    body = box(true);
    weight(root, body);
    if (service == null || !service.ready) {
      LinearLayout center = box(true);
      pad(center, 24, 20);
      center.setGravity(Gravity.CENTER_VERTICAL);
      body.addView(center, -1, -1);
      title(center, "Linux workspace", service == null ? "Connecting…" : service.status);
      if (service != null && service.failure != null) {
        center.addView(label(UiLanguage.text(service.failure), 14, TEXT, false));
        action(
            center,
            "Retry setup",
            () -> {
              service.setup();
              render();
            });
      } else center.addView(new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal));
      return;
    }
    if (floating != null && !service.sessions.contains(floating.session)) { floating.remove(); floating=null; }
    if (!service.sessions.contains(active))
      active = service.sessions.isEmpty() ? null : service.sessions.get(0);
    if (page == 0) terminal();
    else if (page == 1) files.show();
    else if (page == 2) tools.show();
    else if (page == 4) {
      if (contact == null) contact = new ContactPage(this);
      contact.attach(body);
    } else style.show();
    line(root);
    nav = box(false);
    nav.setBackground(shape(0xff1a1f2a,LINE,26));
    pad(nav,4,3);
    for (int i = 0; i < PAGES.length; i++) {
      final int n = i;
      LinearLayout item=box(true);
      item.setGravity(Gravity.CENTER);
      item.setFocusable(true);
      item.setContentDescription(UiLanguage.text(PAGES[i]));
      item.setSelected(i == page);
      item.setOnClickListener(v -> go(n));
      ImageView glyph=new ImageView(this);
      glyph.setImageDrawable(new WorkspaceIcon(PAGES[i], i==page?0xffcae7ff:MUTED,dp(20)));
      item.addView(glyph,dp(21),dp(21));
      TextView caption=label(UiLanguage.text(PAGES[i]),11,i==page?TEXT:MUTED,false);
      caption.setGravity(Gravity.CENTER);
      item.addView(caption,-1,-2);
      if(i==page)item.setBackground(shape(0xff313949,LINE,21));
      weight(nav,item);
    }
    if (!focused || active == null) {
      LinearLayout.LayoutParams dock=new LinearLayout.LayoutParams(-1,dp(54));
      dock.setMargins(dp(9),dp(4),dp(9),dp(5));
      root.addView(nav,dock);
    }
    root.post(this::welcomeWhenReady);
  }

  void terminal() {
    if (active == null) return;
    LinearLayout tabs = horizontal(body);
    for (TerminalSession s : service.sessions) {
      Button b =
          button(
              s.mSessionName + (s.isRunning() ? "" : " • exit"),
              () -> {
                if (s == secondary) secondary = active;
                active = s;
                render();
              });
      b.setSelected(s == active);
      if (s == active) b.setBackground(shape(SURFACE, LINE, 7));
      b.setTextColor(s == active ? accent : MUTED);
      b.setOnLongClickListener(
          v -> {
            tabMenu(s);
            return true;
          });
      tabs.addView(b, -2, dp(40));
    }
    action(tabs, "＋", () -> addShell(home));
    action(tabs, prefs.getBoolean("focusMode", false) ? "Exit focus" : "Focus", () -> {
      prefs.edit().putBoolean("focusMode", !prefs.getBoolean("focusMode", false)).apply();
      render();
    });
    action(tabs, split ? "Unsplit" : "Split", this::toggleSplit);
    action(tabs, floating == null ? "Float" : "Dock", this::toggleFloating);
    line(body);
    LinearLayout panes =
        box(getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE);
    pad(panes,10,9);
    weight(body, panes);
    if (split && (secondary == active || !service.sessions.contains(secondary))) secondary = null;
    if (split && secondary == null)
      for (TerminalSession s : service.sessions)
        if (s != active) {
          secondary = s;
          break;
        }
    TerminalSession first = active;
    pane(panes, first);
    if (split && secondary != null) {
      View gap = new View(this);
      gap.setBackgroundColor(LINE);
      panes.addView(
          gap, panes.getOrientation() == 1 ? -1 : dp(2), panes.getOrientation() == 1 ? dp(2) : -1);
      pane(panes, secondary);
    }
    line(body);
    LinearLayout keys = horizontal(body);
    for (String key : prefs.getString("keys", StylePanel.KEYS).split(" ")) {
      Button b = button(key, () -> key(key));
      b.setTypeface(Typeface.MONOSPACE);
      b.setTextColor(TEXT);
      b.setTextSize(12);
      b.setBackground(shape(0xff262c39,LINE,6));
      LinearLayout.LayoutParams cap=new LinearLayout.LayoutParams(-2,dp(33));
      cap.setMargins(dp(2),dp(5),dp(2),dp(5));
      keys.addView(b,cap);
      if (key.equals("CTRL")) ctrlButton = b;
      if (key.equals("ALT")) altButton = b;
    }
    keyColors();
  }

  TerminalView makeTerminal(TerminalSession s) {
    TerminalView view = new TerminalView(this, null);
    view.setTerminalViewClient(new ViewClient(this, view, s));
    view.setTextSize(
        Math.round(prefs.getInt("size", 15) * getResources().getDisplayMetrics().scaledDensity));
    view.setTypeface(style.font());
    view.setFocusable(true);
    view.setFocusableInTouchMode(true);
    style.terminalColors(s);
    return view;
  }

  void pane(LinearLayout panes, TerminalSession s) {
    if (floating != null && floating.session == s) {
      Button dock=button("Dock floating terminal", this::closeFloating);
      weight(panes,dock);
      return;
    }
    TerminalView view=makeTerminal(s);
    visible.put(s, view);
    FrameLayout frame = new FrameLayout(this);
    frame.setPadding(dp(8), dp(4), dp(6), 0);
    frame.setBackground(shape(android.graphics.Color.parseColor(prefs.getString("bg",style.theme()[1])), LINE, 9));
    frame.setClipToOutline(true);
    frame.addView(view, -1, -1);
    weight(panes, frame);
    view.attachSession(s);
    if (s == active) view.requestFocus();
  }

  void selectPane(TerminalSession s) {
    if (s != active && visible.containsKey(s)) {
      secondary = active;
      active = s;
    }
  }

  void tabMenu(TerminalSession s) {
    new AlertDialog.Builder(this)
        .setTitle(s.mSessionName)
        .setItems(
            UiLanguage.choices(new String[] {"Rename tab", "Close tab"}),
            (d, i) -> {
              if (i == 0)
                input(
                    UiLanguage.text("Rename tab"),
                    s.mSessionName,
                    t -> {
                      if (!t.trim().isEmpty()) s.mSessionName = t.trim();
                      render();
                    });
              else
                confirm(
                    UiLanguage.text("Close ") + s.mSessionName + "?",
                    "The process in this tab will end.",
                    () -> service.closeTab(s));
            })
        .show();
  }

  void confirm(String title, String message, Runnable run) {
    new AlertDialog.Builder(this)
        .setTitle(UiLanguage.text(title))
        .setMessage(UiLanguage.text(message))
        .setNegativeButton(UiLanguage.text("Cancel"), null)
        .setPositiveButton(UiLanguage.text("Continue"), (d, w) -> run.run())
        .show();
  }

  void input(String title, String current, Consumer<String> done) {
    EditText input = new EditText(this);
    input.setSingleLine(true);
    input.setText(current);
    input.selectAll();
    new AlertDialog.Builder(this)
        .setTitle(UiLanguage.text(title))
        .setView(input)
        .setNegativeButton(UiLanguage.text("Cancel"), null)
        .setPositiveButton(UiLanguage.text("Save"), (d, w) -> done.accept(input.getText().toString()))
        .show();
  }

  void toggleSplit() {
    if (!split && service.sessions.size() == 1) {
      TerminalSession first = active;
      secondary = service.newShell(home);
      active = first;
    }
    split = !split;
    page = 0;
    render();
  }

  void addShell(Path cwd) {
    try {
      active = service.newShell(cwd);
      go(0);
    } catch (RuntimeException e) {
      error(e.getMessage());
    }
  }

  void run(String label, Path cwd, String executable, String... args) {
    try {
      String[] command = new String[args.length + 1];
      command[0] = executable;
      System.arraycopy(args, 0, command, 1, args.length);
      active = service.create(label, cwd, executable, command);
      reports.recordToolLaunch();
      go(0);
    } catch (RuntimeException e) {
      error(e.getMessage());
    }
  }

  void keyColors() {
    if (ctrlButton != null) ctrlButton.setTextColor(ctrl ? accent : TEXT);
    if (altButton != null) altButton.setTextColor(alt ? accent : TEXT);
  }

  void key(String key) {
    if (active == null) return;
    if (key.equals("CTRL")) {
      ctrl = !ctrl;
      keyColors();
      return;
    }
    if (key.equals("ALT")) {
      alt = !alt;
      keyColors();
      return;
    }
    String[] names = {
      "ESC", "TAB", "←", "↑", "↓", "→", "HOME", "END", "PGUP", "PGDN", "ENTER", "BKSP"
    };
    int[] codes = {111, 61, 21, 19, 20, 22, 122, 123, 92, 93, 66, 67};
    TerminalView v = visible.get(active);
    if (v == null) return;
    for (int i = 0; i < names.length; i++)
      if (names[i].equals(key)) {
        v.onKeyDown(codes[i], new KeyEvent(KeyEvent.ACTION_DOWN, codes[i]));
        return;
      }
    if (key.equals("PASTE")) paste(active);
    else if (key.length() == 1) v.inputCodePoint(key.charAt(0), false, false);
  }
}
