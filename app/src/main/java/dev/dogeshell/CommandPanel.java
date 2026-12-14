package dev.dogeshell;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import java.util.Locale;
import java.util.regex.*;

/** Compact rendering of the live local PTY. The attached terminal owns input and scrollback. */
final class CommandPanel extends LinearLayout {
  private static final int GREEN=0xff79ddac;
  private static final Pattern CONFIRM=Pattern.compile("(?i).*(?:\\[y/n\\]|\\(y/n\\)|\\[yes/no\\]|\\(yes/no\\))\\s*[:?]?\\s*$");
  private static final Pattern PERCENT=Pattern.compile("(?<![0-9.])([0-9]{1,2}|100)%");
  private final Workbench host;
  private final TerminalSession session;
  private final TerminalView terminal;
  private final TextView title, detail, question;
  private final Button next;
  private final ProgressBar bar;
  private final LinearLayout answers;
  private final Runnable poll=this::refresh;
  private long revealed, displayed;
  private String pending="";
  CommandPanel(Workbench host,TerminalSession session,TerminalView terminal) {
    super(host);
    this.host=host; this.session=session; this.terminal=terminal;
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_VERTICAL);
    setBackground(host.shape(0xff111c19,Workbench.LINE,10));
    setClickable(true);
    host.pad(this,16,10);
    title=host.label("",19,GREEN,false);
    detail=host.label("",13,Workbench.MUTED,true);
    question=host.label("",14,Workbench.TEXT,false);
    bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
    bar.setProgressTintList(ColorStateList.valueOf(GREEN));
    bar.setIndeterminateTintList(ColorStateList.valueOf(GREEN));
    addView(title); addView(detail); addView(bar,-1,host.dp(10)); addView(question);
    answers=host.box(false);
    for(String answer:new String[]{"y","n"}) {
      host.action(answers,answer.equals("y")?"Yes (y)":"No (n)",()->{
        TerminalEmulator em=session.getEmulator();
        if(em!=null && start()==displayed && session.isRunning() && !pending.isEmpty() && pending.equals(cursorLine(em))
            && em.getCommandEndNanos()==0) session.write(answer+"\r");
        pending="";
        refresh();
      });
    }
    addView(answers);
    next=host.button("Back to shell",()->{
      revealed=start();
      setVisibility(GONE);
      terminal.requestFocus();
      host.getSystemService(android.view.inputmethod.InputMethodManager.class)
          .showSoftInput(terminal,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    });
    addView(next);
    addView(host.button("Show full report",()->{
      revealed=start();
      setVisibility(GONE);
      terminal.requestFocus();
    }));
    setVisibility(GONE);
  }
  private long start() {
    TerminalEmulator em=session.getEmulator();
    Long tool=host.service==null?null:host.service.toolStarts.get(session);
    return tool!=null?tool:em==null?0:em.getCommandStartNanos();
  }
  private String cursorLine(TerminalEmulator em) {
    int y=em.getCursorRow();
    return em.getSelectedText(0,y,em.mColumns-1,y).trim();
  }
  private boolean queued;
  void scheduleRefresh() {
    if(queued || !isAttachedToWindow() || getWindowVisibility()!=VISIBLE) return;
    queued=true;
    postDelayed(poll,80);
  }
  @Override protected void onWindowVisibilityChanged(int visibility) {
    super.onWindowVisibilityChanged(visibility);
    if(poll!=null && visibility==VISIBLE) scheduleRefresh();
  }
  @Override protected void onAttachedToWindow() {
    super.onAttachedToWindow(); post(poll);
  }
  @Override protected void onDetachedFromWindow() {
    removeCallbacks(poll); super.onDetachedFromWindow();
  }
  private void refresh() {
    removeCallbacks(poll);
    if(!isAttachedToWindow())return;
    queued=false;
    if(getWindowVisibility()!=VISIBLE)return;
    long start=start();
    TerminalEmulator em=session.getEmulator();
    if(start==0 || start==revealed || em==null || em.isAlternateBufferActive() || host.service==null) {
      setVisibility(GONE);return;
    }
    Long exit=host.service.toolEnds.get(session);
    long end=exit!=null?exit:em.getCommandEndNanos();
    displayed=start;
    if(end==0) postDelayed(poll,500);
    int status=exit!=null?session.getExitStatus():em.getCommandStatus();
    long seconds=Math.max(0,((end==0?System.nanoTime():end)-start)/1000000000L);
    String line=cursorLine(em);
    pending=end==0 && CONFIRM.matcher(line).matches()?line:"";
    boolean failed=end!=0 && status!=0;
    title.setText(end==0?(pending.isEmpty()?"Running command":"Confirmation required"):failed?"Command failed":"Completed");
    title.setTextColor(failed?0xffff9a8d:GREEN);
    String percent="";
    Matcher match=PERCENT.matcher(line);
    if(end==0 && match.find()) percent=match.group(1);
    bar.setIndeterminate(end==0 && percent.isEmpty());
    if(!bar.isIndeterminate())bar.setProgress(end!=0?(failed?0:100):Integer.parseInt(percent));
    detail.setText(String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60)
        +(end!=0?"  ·  exit "+status:percent.isEmpty()?"":"  ·  "+percent+"%"));
    next.setVisibility(end!=0?VISIBLE:GONE);
    String message=pending;
    if(failed) {
      int row=em.getCursorRow();
      String tail=em.getSelectedText(0,Math.max(-em.getScreen().getActiveTranscriptRows(),row-8),em.mColumns-1,row);
      for(String lineText:tail.split("\n")) {
        if(lineText.toLowerCase(Locale.ROOT).matches(".*(error|failed|unable to fetch|permission denied|not found).*"))
          message=lineText.trim();
      }
    }
    question.setText(message);
    question.setMaxLines(3);
    question.setVisibility(message.isEmpty()?GONE:VISIBLE);
    answers.setVisibility(pending.isEmpty()?GONE:VISIBLE);
    setVisibility(VISIBLE);
  }
}
