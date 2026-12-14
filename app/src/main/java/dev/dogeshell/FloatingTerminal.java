package dev.dogeshell;

import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;

/** Activity-owned overlay. The foreground workspace service continues to own the PTY. */
final class FloatingTerminal {
  final Workbench host;
  final TerminalSession session;
  final WindowManager manager;
  final LinearLayout window;
  final TerminalView terminal;
  final WindowManager.LayoutParams params;
  private int startX, startY;
  private float downX, downY;

  FloatingTerminal(Workbench host, TerminalSession session) {
    this.host = host;
    this.session = session;
    manager = (WindowManager) host.getApplicationContext().getSystemService(Context.WINDOW_SERVICE);
    params = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.LEFT;
    params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    params.setTitle(UiLanguage.text("DogeShell floating terminal"));
    params.x = host.dp(12);
    params.y = host.dp(64);
    window = new LinearLayout(host) {
      @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
          releaseInput();
          return false;
        }
        return super.dispatchTouchEvent(event);
      }
    };
    window.setOrientation(LinearLayout.VERTICAL);
    window.setBackground(host.shape(Workbench.BG, Workbench.LINE, 12));
    window.setClipToOutline(true);
    host.pad(window, 6, 4);
    LinearLayout bar = host.box(false);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    TextView handle = host.label(UiLanguage.text("⠿  DogeShell · ") + session.mSessionName, 13, Workbench.TEXT, false);
    handle.setSingleLine(true);
    handle.setContentDescription(UiLanguage.text("Move floating terminal"));
    handle.setOnTouchListener((v, e) -> {
      switch(e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          startX=params.x; startY=params.y; downX=e.getRawX(); downY=e.getRawY(); return true;
        case MotionEvent.ACTION_MOVE:
          params.x=startX+Math.round(e.getRawX()-downX);
          params.y=startY+Math.round(e.getRawY()-downY);
          resize(); return true;
        default: return true;
      }
    });
    host.weight(bar, handle);
    Button full=host.button("⛶", () -> host.restoreFloating());
    full.setContentDescription(UiLanguage.text("Open terminal in full screen"));
    bar.addView(full,host.dp(48),-1);
    Button close=host.button("×", host::closeFloating);
    close.setContentDescription(UiLanguage.text("Close floating window and keep shell running"));
    bar.addView(close,host.dp(44),-1);
    window.addView(bar,-1,host.dp(44));
    terminal=host.makeTerminal(session);
    host.weight(window, terminal);
    LinearLayout keys=host.box(false);
    for(String key : new String[]{"ESC","TAB","Ctrl-C","↑","↓"}) {
      Button k=host.button(key,()->{
        if (key.equals("Ctrl-C")) session.write("\u0003");
        else {
          int code=key.equals("ESC")?KeyEvent.KEYCODE_ESCAPE:key.equals("TAB")?KeyEvent.KEYCODE_TAB:
              key.equals("↑")?KeyEvent.KEYCODE_DPAD_UP:KeyEvent.KEYCODE_DPAD_DOWN;
          terminal.onKeyDown(code,new KeyEvent(KeyEvent.ACTION_DOWN,code));
        }
        terminal.requestFocus();
      });
      host.weight(keys,k);
    }
    Button release=host.button("Done",this::releaseInput);
    release.setContentDescription(UiLanguage.text("Return keyboard to the app underneath"));
    keys.addView(release,-2,-1);
    window.addView(keys,-1,host.dp(38));
  }

  void show() {
    if (!Settings.canDrawOverlays(host)) throw new SecurityException("Display over other apps is off");
    resize();
    manager.addView(window,params);
    terminal.attachSession(session);
  }
  void typeHere() {
    if (!window.isAttachedToWindow()) return;
    params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    manager.updateViewLayout(window,params);
    terminal.requestFocus();
    terminal.post(() -> {
      if (window.isAttachedToWindow() && (params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0)
        host.getSystemService(android.view.inputmethod.InputMethodManager.class)
            .showSoftInput(terminal, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    });
  }
  void releaseInput() {
    if (!window.isAttachedToWindow() || (params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) return;
    host.getSystemService(android.view.inputmethod.InputMethodManager.class)
        .hideSoftInputFromWindow(terminal.getWindowToken(),0);
    params.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    manager.updateViewLayout(window,params);
  }
  void resize() {
    Point area=new Point();
    manager.getDefaultDisplay().getSize(area);
    params.width=Math.min(host.dp(520),Math.max(1,area.x-host.dp(16)));
    params.height=Math.min(host.dp(336),Math.max(1,area.y-host.dp(48)));
    params.x=Math.max(0,Math.min(params.x,area.x-params.width));
    params.y=Math.max(0,Math.min(params.y,area.y-params.height));
    if (window.isAttachedToWindow()) manager.updateViewLayout(window,params);
  }
  void remove() {
    if (window.isAttachedToWindow()) manager.removeViewImmediate(window);
  }
}
