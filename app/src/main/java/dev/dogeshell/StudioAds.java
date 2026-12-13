package dev.dogeshell;

import android.app.AlertDialog;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import com.google.android.gms.ads.*;
import com.google.android.gms.ads.interstitial.*;
import com.google.android.gms.ads.rewarded.*;
import com.google.android.ump.*;
import com.termux.BuildConfig;

final class StudioAds {
  private static final String PUBLISHER = "ca-app-pub-8910711203735682/";
  private static final String TEST = "ca-app-pub-3940256099942544/";
  private static final long HOUR = 3600000L;
  private final Workbench a;
  private final ConsentInformation consent;
  private final long opened = SystemClock.elapsedRealtime();
  private boolean initializing, initialized, fullScreen, interLoading, rewardLoading;
  private AdView banner;
  private InterstitialAd inter;
  private RewardedAd reward;
  private long interTime, rewardTime;

  private static final long OFFER_DELAY = 30000L;
  private final Handler timer = new Handler(Looper.getMainLooper());
  private final Runnable offer = this::maybeOffer;
  private long remaining = OFFER_DELAY, focusedSince;
  private boolean sessionOfferUsed, resumed;

  void startSession() {
    if (!fullScreen) {
      remaining = OFFER_DELAY;
      sessionOfferUsed = false;
    }
  }

  void focusChanged(boolean focused) {
    timer.removeCallbacks(offer);
    if (focusedSince != 0) {
      remaining = Math.max(0L, remaining - (SystemClock.elapsedRealtime() - focusedSince));
      focusedSince = 0;
    }
    if (focused && resumed && !sessionOfferUsed && !fullScreen && !quiet()) {
      focusedSince = SystemClock.elapsedRealtime();
      timer.postDelayed(offer, remaining);
    }
  }

  private void maybeOffer() {
    if (!initialized || !allowed() || !resumed || !a.hasWindowFocus() || fullScreen || sessionOfferUsed) return;
    if (focusedSince == 0 || SystemClock.elapsedRealtime() - focusedSince < remaining) return;
    sessionOfferUsed = true;
    new AlertDialog.Builder(a).setTitle("One hour without ads")
        .setMessage("Finish one rewarded ad to pause banner and interstitial ads for an hour.")
        .setNegativeButton("Keep using DogeShell", null)
        .setPositiveButton("Watch ad", (d, i) -> requestReward()).show();
  }

  void activityResumed() { resumed = true; focusChanged(a.hasWindowFocus()); }
  void activityPaused() { resumed = false; focusChanged(false); }

  StudioAds(Workbench a) {
    this.a = a;
    consent = UserMessagingPlatform.getConsentInformation(a);
  }

  private boolean alive() { return !a.isFinishing() && !a.isDestroyed(); }
  private boolean quiet() { return a.prefs.getLong("adFreeUntil", 0) > System.currentTimeMillis(); }
  private boolean allowed() { return alive() && !quiet() && consent.canRequestAds(); }
  private static String unit(String real, String test) {
    return BuildConfig.DEBUG ? TEST + test : PUBLISHER + real;
  }

  void beginConsent() {
    consent.requestConsentInfoUpdate(a, new ConsentRequestParameters.Builder().build(),
        () -> {
          if (alive()) UserMessagingPlatform.loadAndShowConsentFormIfRequired(a, error -> sync());
        }, error -> sync());
  }

  private void sync() {
    if (!alive()) return;
    if (!allowed()) {
      destroy();
      if (a.page == 2) a.render();
      return;
    }
    if (initialized) {
      if (a.page == 2) a.render();
      return;
    }
    if (initializing) return;
    initializing = true;
    MobileAds.initialize(a.getApplicationContext(), ignored -> a.runOnUiThread(() -> {
      initializing = false;
      initialized = true;
      focusChanged(a.hasWindowFocus());
      if (alive() && a.page == 2) a.render();
    }));
  }

  void panel(LinearLayout parent) {
    if (consent.getPrivacyOptionsRequirementStatus()
        == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED)
      a.card(parent, "Ad privacy choices", "Review or change your advertising consent.", () ->
          UserMessagingPlatform.showPrivacyOptionsForm(a, error -> {
            if (error != null) a.toast("Privacy settings could not load. Try again later.");
            destroy();
            sync();
          }));
    if (quiet()) {
      parent.addView(a.label("Ad-free tools until " +
          android.text.format.DateFormat.getTimeFormat(a).format(new java.util.Date(a.prefs.getLong("adFreeUntil", 0))),
          13, Workbench.MUTED, false));
      return;
    }
    if (!initialized || !allowed()) return;
    loadInter();
    a.card(parent, "Pause ads for one hour", "Watch one optional rewarded ad to hide banner and interstitial ads.",
        () -> new AlertDialog.Builder(a).setTitle("One hour without ads")
          .setMessage("Finish a rewarded ad to pause ads on this device for one hour.")
          .setNegativeButton("Cancel", null).setPositiveButton("Watch ad", (d, i) -> requestReward()).show());
    LinearLayout host = a.box(true);
    a.pad(host, 0, 24);
    host.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
    parent.addView(host);
    if (banner == null) {
      banner = new AdView(a);
      banner.setAdUnitId(unit("5906426508", "6300978111"));
      banner.setAdSize(AdSize.BANNER);
      banner.loadAd(new AdRequest.Builder().build());
    }
    if (banner.getParent() instanceof ViewGroup) ((ViewGroup) banner.getParent()).removeView(banner);
    host.addView(banner);
  }

  private void loadInter() {
    if (!allowed() || interLoading) return;
    if (inter != null && SystemClock.elapsedRealtime() - interTime < HOUR) return;
    inter = null;
    interLoading = true;
    InterstitialAd.load(a, unit("6588952780", "1033173712"), new AdRequest.Builder().build(),
        new InterstitialAdLoadCallback() {
          @Override public void onAdLoaded(InterstitialAd loaded) {
            interLoading = false;
            if (allowed()) { inter = loaded; interTime = SystemClock.elapsedRealtime(); }
          }
          @Override public void onAdFailedToLoad(LoadAdError error) { interLoading = false; }
        });
  }

  void finishedExport() {
    if (!allowed() || !initialized || fullScreen || !a.hasWindowFocus()) return;
    int count = a.prefs.getInt("signedApkExports", 0) + 1;
    a.prefs.edit().putInt("signedApkExports", count).apply();
    long now = System.currentTimeMillis();
    if (count % 3 != 0 || SystemClock.elapsedRealtime() - opened < 60000
        || now - a.prefs.getLong("lastExportAd", 0) < 15 * 60000L) return;
    if (inter == null || SystemClock.elapsedRealtime() - interTime >= HOUR) { loadInter(); return; }
    InterstitialAd selected = inter;
    inter = null;
    fullScreen = true;
    selected.setFullScreenContentCallback(new FullScreenContentCallback() {
      @Override public void onAdShowedFullScreenContent() {
        a.prefs.edit().putLong("lastExportAd", System.currentTimeMillis()).apply();
      }
      @Override public void onAdDismissedFullScreenContent() { fullScreen = false; }
      @Override public void onAdFailedToShowFullScreenContent(AdError error) { fullScreen = false; }
    });
    selected.show(a);
  }

  private void requestReward() {
    if (!allowed() || fullScreen) return;
    if (reward != null && SystemClock.elapsedRealtime() - rewardTime < HOUR) {
      RewardedAd selected = reward;
      reward = null;
      fullScreen = true;
      selected.setFullScreenContentCallback(new FullScreenContentCallback() {
        @Override public void onAdDismissedFullScreenContent() {
          fullScreen = false;
          if (alive() && a.page == 2) a.render();
        }
        @Override public void onAdFailedToShowFullScreenContent(AdError error) {
          fullScreen = false; a.toast("Ad unavailable. Try again later.");
        }
      });
      selected.show(a, item -> {
        a.prefs.edit().putLong("adFreeUntil", System.currentTimeMillis() + HOUR).apply();
        destroy();
        a.toast("One ad-free hour started");
      });
      return;
    }
    if (rewardLoading) { a.toast("Rewarded ad is loading"); return; }
    rewardLoading = true;
    a.toast("Loading rewarded ad…");
    RewardedAd.load(a, unit("9494317723", "5224354917"), new AdRequest.Builder().build(),
        new RewardedAdLoadCallback() {
          @Override public void onAdLoaded(RewardedAd loaded) {
            rewardLoading = false;
            if (!allowed()) return;
            reward = loaded; rewardTime = SystemClock.elapsedRealtime();
            if (resumed && a.hasWindowFocus() && !fullScreen)
              new AlertDialog.Builder(a).setTitle("Your rewarded ad is ready")
                  .setNegativeButton("Later", null).setPositiveButton("Watch now", (d,i) -> requestReward()).show();
          }
          @Override public void onAdFailedToLoad(LoadAdError error) {
            rewardLoading = false;
            if (alive()) a.toast("No rewarded ad available. Try again later.");
          }
        });
  }

  void pause() { if (banner != null) banner.pause(); }
  void resume() { if (banner != null && a.page == 2) banner.resume(); }
  void destroy() {
    if (banner != null) {
      if (banner.getParent() instanceof ViewGroup) ((ViewGroup) banner.getParent()).removeView(banner);
      banner.destroy(); banner = null;
    }
    inter = null; reward = null;
  }
}
