package dev.dogeshell;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;

/** A read-only web page with external contact links opened by an explicit user tap. */
final class ContactPage {
  private static final String URL = "https://dogeshellpanel.xyz/shop/dogeshell";
  private final Workbench activity;
  private final LinearLayout layout;
  private final WebView web;
  private final Button retry;

  ContactPage(Workbench activity) {
    this.activity = activity;
    layout = activity.box(true);
    retry = activity.button("Offline copy · Retry live page", this::load);
    retry.setVisibility(android.view.View.GONE);
    layout.addView(retry, -1, -2);
    web = new WebView(activity);
    web.setBackgroundColor(0xff101412);
    web.getSettings().setAllowFileAccess(false);
    web.getSettings().setAllowContentAccess(false);
    web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
        Uri uri = request.getUrl();
        String href = uri.toString();
        if (href.equals(pageUrl()) || href.equals(pageUrl() + "/")) return false;
        if (request.isForMainFrame() && request.hasGesture() && "https".equals(uri.getScheme())
            && ("t.me".equals(uri.getHost()) || "youtube.com".equals(uri.getHost())
                || "www.instagram.com".equals(uri.getHost()))) {
          try { activity.startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
          catch (ActivityNotFoundException e) { activity.copy(href); activity.toast(UiLanguage.text("Link copied")); }
        }
        return true;
      }
      @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
        if (r.isForMainFrame()) offline();
      }
      @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
        if (r.isForMainFrame()) offline();
      }
    });
    activity.weight(layout, web);
    load();
  }

  private String pageUrl() {
    String lang = UiLanguage.tag(activity);
    return "en".equals(lang) ? URL : URL + "/" + lang + ".html";
  }

  private void load() {
    retry.setVisibility(android.view.View.GONE);
    web.loadUrl(pageUrl());
  }

  private void offline() {
    if (retry.getVisibility() == android.view.View.VISIBLE) return;
    retry.setVisibility(android.view.View.VISIBLE);
    String lang = UiLanguage.tag(activity);
    web.loadUrl("file:///android_asset/contact" + ("en".equals(lang) ? "" : "-" + lang) + ".html");
  }

  void attach(LinearLayout parent) {
    ViewGroup previous = (ViewGroup) layout.getParent();
    if (previous != null) previous.removeView(layout);
    parent.addView(layout, -1, -1);
  }

  void close() {
    web.stopLoading();
    web.setWebViewClient(null);
    layout.removeView(web);
    web.destroy();
  }
}
