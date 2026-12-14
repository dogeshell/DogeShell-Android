package dev.dogeshell;

import android.util.Log;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import com.termux.terminal.TerminalSession;
import com.termux.view.*;

final class ViewClient implements TerminalViewClient {
  final Workbench a;
  final TerminalView view;
  final TerminalSession session;

  ViewClient(Workbench a, TerminalView view, TerminalSession s) {
    this.a = a;
    this.view = view;
    session = s;
  }

  public float onScale(float scale) {
    if (scale >= 1.12f || scale <= .89f) {
      int size = Math.max(9, Math.min(28, a.prefs.getInt("size", 15) + (scale > 1 ? 1 : -1)));
      a.prefs.edit().putInt("size", size).apply();
      for (TerminalView v : a.visible.values())
        v.setTextSize(Math.round(size * a.getResources().getDisplayMetrics().scaledDensity));
      return 1f;
    }
    return scale;
  }

  public void onSingleTapUp(MotionEvent e) {
    if (a.floating != null && a.floating.terminal == view) {
      a.floating.typeHere();
      return;
    }
    a.selectPane(session);
    view.requestFocus();
    a.getSystemService(InputMethodManager.class)
        .showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
  }

  public boolean shouldBackButtonBeMappedToEscape() {
    return false;
  }

  public boolean shouldEnforceCharBasedInput() {
    return true;
  }

  public boolean shouldUseCtrlSpaceWorkaround() {
    return false;
  }

  public boolean isTerminalViewSelected() {
    return (a.floating != null && a.floating.terminal == view) || (a.page == 0 && a.active == session);
  }

  public void copyModeChanged(boolean copyMode) {}

  public boolean onKeyDown(int code, KeyEvent e, TerminalSession s) {
    if (!s.isRunning() && code == KeyEvent.KEYCODE_ENTER) {
      a.service.closeTab(s);
      return true;
    }
    return false;
  }

  public boolean onKeyUp(int c, KeyEvent e) {
    return false;
  }

  public boolean onLongPress(MotionEvent e) {
    return false;
  }

  public boolean readControlKey() {
    boolean v = a.ctrl;
    a.ctrl = false;
    a.keyColors();
    return v;
  }

  public boolean readAltKey() {
    boolean v = a.alt;
    a.alt = false;
    a.keyColors();
    return v;
  }

  public boolean readShiftKey() {
    return false;
  }

  public boolean readFnKey() {
    return false;
  }

  public boolean onCodePoint(int c, boolean ctrl, TerminalSession s) {
    return false;
  }

  public void onEmulatorSet() {
    a.style.terminalColors(session);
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
