package dev.dogeshell;

import android.app.*;
import android.graphics.*;
import android.widget.*;
import com.termux.terminal.*;
import java.util.*;

final class StylePanel {
  static final String KEYS = "ESC CTRL ALT TAB ← ↑ ↓ → / - | HOME END PASTE";
  static final String ALL =
      "ESC CTRL ALT TAB ← ↑ ↓ → HOME END PGUP PGDN ENTER BKSP PASTE / - | : ~ _ = .";
  static final String[][] THEMES = {
    {"Graphite", "#101216", "#E3E8EF", "#9CBEED"},
    {"Matrix", "#050D08", "#AEF6B2", "#66F58C"},
    {"Neon", "#171225", "#F2DFFA", "#FF98D1"},
    {"OLED", "#000000", "#EEEEEE", "#89CEFF"},
    {"Paper", "#F6F5F1", "#232933", "#3874B2"}
  };
  final Workbench a;
  Typeface bundled;

  StylePanel(Workbench a) {
    this.a = a;
  }

  String[] theme() {
    return THEMES[Math.max(0, Math.min(THEMES.length - 1, a.prefs.getInt("theme", 0)))];
  }

  int accent() {
    return Color.parseColor(theme()[3]);
  }

  Typeface font() {
    if (!"dejavu".equals(a.prefs.getString("font", "system"))) return Typeface.MONOSPACE;
    if (bundled == null)
      bundled = Typeface.createFromAsset(a.getAssets(), "fonts/DejaVuSansMono.ttf");
    return bundled;
  }

  void terminalColors(TerminalSession session) {
    String[] t = theme();
    Properties colors = new Properties();
    colors.setProperty("foreground", a.prefs.getString("fg", t[2]));
    colors.setProperty("background", a.prefs.getString("bg", t[1]));
    colors.setProperty("cursor", t[3]);
    colors.setProperty("color2", t[3]);
    TerminalColors.COLOR_SCHEME.updateWith(colors);
    if (session != null && session.getEmulator() != null) session.getEmulator().mColors.reset();
  }

  void show() {
    LinearLayout l = a.scrolling();
    a.title(
        l,
        "Appearance",
        "Appearance changes apply immediately. Banner and prompt changes appear in new shells.");
    a.card(
        l,
        "Theme",
        theme()[0],
        () ->
            new AlertDialog.Builder(a)
                .setTitle(UiLanguage.text("Theme"))
                .setItems(
                    UiLanguage.choices(new String[] {"Graphite", "Matrix", "Neon", "OLED", "Paper"}),
                    (d, i) -> {
                      a.prefs.edit().putInt("theme", i).remove("bg").remove("fg").apply();
                      a.render();
                    })
                .show());
    a.card(l, "Language", UiLanguage.NAMES[java.util.Arrays.asList(UiLanguage.TAGS).indexOf(UiLanguage.tag(a))], () -> UiLanguage.choose(a, false));
    a.reports.settings(l);
    a.card(l, "Terminal colors", "Choose foreground and background colors", this::colors);
    a.card(
        l,
        "Startup identity",
        a.prefs.getString("handle", "coder") + "  ·  Banner and welcome message",
        this::identity);
    a.card(
        l,
        "Prompt",
        a.prefs.getString("prompt", "handle"),
        () ->
            new AlertDialog.Builder(a)
                .setTitle(UiLanguage.text("Prompt format"))
                .setItems(
                    UiLanguage.choices(new String[] {"Handle + directory", "Full working path", "Minimal $"}),
                    (d, i) -> {
                      a.prefs
                          .edit()
                          .putString("prompt", new String[] {"handle", "path", "minimal"}[i])
                          .apply();
                      a.render();
                    })
                .show());
    a.card(
        l,
        "Terminal font",
        (font() == Typeface.MONOSPACE ? "System monospace" : "DejaVu Sans Mono")
            + "  ·  "
            + a.prefs.getInt("size", 15)
            + " sp",
        this::typography);
    a.card(l, "Extra keys", a.prefs.getString("keys", KEYS), this::keyboard);
    a.card(
        l,
        "Keyboard shortcuts",
        "External keyboard and touch gestures",
        () ->
            new AlertDialog.Builder(a)
                .setTitle(UiLanguage.text("Terminal controls"))
                .setMessage(
                    UiLanguage.text("Ctrl + Shift + T    New shell\n"
                        + "Ctrl + Shift + D    Split panes\n"
                        + "Ctrl + Shift + F    Files\n"
                        + "Ctrl + Shift + V    Paste\n\n"
                        + "Pinch to resize text. Long-press text to select it. Long-press a tab to"
                        + " rename or close it. Tap a pane to direct the keyboard there."))
                .setPositiveButton(UiLanguage.text("Close"), null)
                .show());
    a.card(
        l,
        "End workspace",
        "Stop shells and local hosting",
        () ->
            a.confirm(
                UiLanguage.text("End workspace?"),
                "All active terminal sessions and the local website will stop.",
                () -> {
                  a.service.forgetNetworkJobs();
                  a.stopService(new android.content.Intent(a, ShellService.class));
                  a.finish();
                }));
  }

  void colors() {
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    EditText
        fg = a.tools.field(l, "Foreground (#RRGGBB)", a.prefs.getString("fg", theme()[2]), false),
        bg = a.tools.field(l, "Background (#RRGGBB)", a.prefs.getString("bg", theme()[1]), false);
    form(
        "Terminal colors",
        l,
        () -> {
          String f = fg.getText().toString().trim(), b = bg.getText().toString().trim();
          if (!f.matches("#[0-9A-Fa-f]{6}") || !b.matches("#[0-9A-Fa-f]{6}"))
            throw new IllegalArgumentException("Use a six-digit hex color");
          a.prefs.edit().putString("fg", f).putString("bg", b).apply();
        });
  }

  void identity() {
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    EditText name = a.tools.field(l, "Handle", a.prefs.getString("handle", "coder"), false);
    EditText banner =
        a.tools.field(
            l,
            "ASCII banner · {name} inserts your handle",
            a.prefs.getString("banner", Linux.DEFAULT_BANNER),
            false);
    banner.setSingleLine(false);
    banner.setMinLines(3);
    banner.setMaxLines(6);
    banner.setTypeface(Typeface.MONOSPACE);
    EditText message =
        a.tools.field(
            l,
            "Message of the day",
            a.prefs.getString("motd", "Welcome to your workspace."),
            false);
    form(
        "Startup identity",
        l,
        () -> {
          String h = name.getText().toString().trim(),
              b = banner.getText().toString(),
              m = message.getText().toString();
          if (!h.matches("[a-zA-Z0-9_.-]{1,32}"))
            throw new IllegalArgumentException(
                "Use 1–32 letters, numbers, dots, dashes or underscores for the handle");
          if (b.length() > 4096
              || m.length() > 512
              || (b + m).matches("(?s).*[\\x00-\\x08\\x0b-\\x1f\\x7f].*"))
            throw new IllegalArgumentException(
                "Use up to 4096 banner characters and 512 message characters of plain text");
          a.prefs.edit().putString("handle", h).putString("banner", b).putString("motd", m).apply();
        });
  }

  void typography() {
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    Spinner font = new Spinner(a);
    font.setAdapter(
        new ArrayAdapter<>(
            a,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {"System monospace", "DejaVu Sans Mono"}));
    font.setSelection("dejavu".equals(a.prefs.getString("font", "system")) ? 1 : 0);
    l.addView(font);
    EditText size =
        a.tools.field(l, "Size in sp (9–28)", String.valueOf(a.prefs.getInt("size", 15)), true);
    form(
        "Terminal font",
        l,
        () -> {
          int n = Integer.parseInt(size.getText().toString());
          if (n < 9 || n > 28) throw new IllegalArgumentException("Choose 9 to 28 sp");
          a.prefs
              .edit()
              .putInt("size", n)
              .putString("font", font.getSelectedItemPosition() == 1 ? "dejavu" : "system")
              .apply();
        });
  }

  void keyboard() {
    LinearLayout l = a.box(true);
    a.pad(l, 20, 8);
    l.addView(
        a.label(
            UiLanguage.text("Enter keys in display order, separated by spaces. Available keys"),
            13,
            Workbench.MUTED,
            false));
    l.addView(a.label(ALL, 14, a.accent, true));
    EditText keys = a.tools.field(l, "Layout", a.prefs.getString("keys", KEYS), false);
    keys.setSingleLine(false);
    form(
        "Extra keys",
        l,
        () -> {
          String[] tokens = keys.getText().toString().trim().toUpperCase(Locale.ROOT).split("\\s+");
          List<String> allowed = Arrays.asList(ALL.split(" "));
          if (tokens.length > 24 || !allowed.containsAll(Arrays.asList(tokens)))
            throw new IllegalArgumentException("Use up to 24 keys from the list");
          a.prefs.edit().putString("keys", String.join(" ", tokens)).apply();
        });
  }

  void form(String title, LinearLayout content, Runnable save) {
    ScrollView scroll = new ScrollView(a);
    scroll.addView(content);
    AlertDialog dlg =
        new AlertDialog.Builder(a)
            .setTitle(UiLanguage.text(title))
            .setView(scroll)
            .setNegativeButton(UiLanguage.text("Cancel"), null)
            .setPositiveButton(UiLanguage.text("Save"), null)
            .create();
    dlg.setOnShowListener(
        d ->
            dlg.getButton(-1)
                .setOnClickListener(
                    v -> {
                      try {
                        save.run();
                        dlg.dismiss();
                        a.render();
                      } catch (IllegalArgumentException e) {
                        a.error(e.getMessage());
                      }
                    }));
    dlg.show();
  }
}
