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
  private static final long REWARD_PERIOD = 3 * HOUR;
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
  private boolean rewardRequested, resumed;

  void startSession() {
    if (!fullScreen) {
      remaining = OFFER_DELAY;
      focusedSince = 0;
    }
  }

  void focusChanged(boolean focused) {
    timer.removeCallbacks(offer);
    if (focusedSince != 0) {
      remaining = Math.max(0L, remaining - (SystemClock.elapsedRealtime() - focusedSince));
      focusedSince = 0;
    }
    if (focused && resumed && !fullScreen) {
      if (rewardRequested && reward != null) {
        presentReward();
        return;
      }
      focusedSince = SystemClock.elapsedRealtime();
      long due = Math.max(a.prefs.getLong("nextRewardOffer",0),a.prefs.getLong("adFreeUntil",0));
      timer.postDelayed(offer, Math.max(remaining, due-System.currentTimeMillis()));
    }
  }

  private void maybeOffer() {
    if (!resumed || !a.hasWindowFocus() || fullScreen || rewardRequested || !allowed()) return;
    if (a.prefs.getLong("nextRewardOffer", 0) > System.currentTimeMillis()) {
      focusChanged(true);
      return;
    }
    if (!initialized) { sync(); return; }
    postponeOffer();
    new AlertDialog.Builder(a).setTitle(UiLanguage.text("Three hours without ads"))
        .setMessage(UiLanguage.text("Finish one rewarded ad to pause banner and interstitial ads on this device for three hours."))
        .setNegativeButton(UiLanguage.text("Continue"), null)
        .setPositiveButton(UiLanguage.text("Watch ad"), (d, i) -> requestReward()).show();
  }

  private void postponeOffer() {
    a.prefs.edit().putLong("nextRewardOffer",System.currentTimeMillis()+REWARD_PERIOD).apply();
    timer.removeCallbacks(offer);
  }

  void cancelPendingReward() { rewardRequested = false; }

  void activityResumed() { resumed = true; focusChanged(a.hasWindowFocus()); }
  void activityPaused() { rewardRequested = false; resumed = false; focusChanged(false); }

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
            if (error != null) a.toast(UiLanguage.text("Privacy settings could not load. Try again later."));
            destroy();
            sync();
          }));
    if (quiet()) {
      parent.addView(a.label(UiLanguage.text("Ad-free tools until ") +
          android.text.format.DateFormat.getTimeFormat(a).format(new java.util.Date(a.prefs.getLong("adFreeUntil", 0))),
          13, Workbench.MUTED, false));
      return;
    }
    if (!initialized || !allowed()) return;
    loadInter();
    a.card(parent, "Watch ad", "Finish one rewarded ad for three hours without banners or interstitials.",
        this::requestReward);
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
    if (!allowed() || !resumed || fullScreen) return;
    if (rewardRequested) return;
    rewardRequested = true;
    postponeOffer();
    if (reward != null && SystemClock.elapsedRealtime() - rewardTime < HOUR) {
      presentReward();
      return;
    }
    reward = null;
    if (rewardLoading) return;
    rewardLoading = true;
    a.toast(UiLanguage.text("Loading rewarded ad…"));
    RewardedAd.load(a, unit("9494317723", "5224354917"), new AdRequest.Builder().build(),
        new RewardedAdLoadCallback() {
          @Override public void onAdLoaded(RewardedAd loaded) {
            rewardLoading = false;
            if (!allowed()) { rewardRequested = false; return; }
            reward = loaded; rewardTime = SystemClock.elapsedRealtime();
            presentReward();
          }
          @Override public void onAdFailedToLoad(LoadAdError error) {
            rewardLoading = false;
            rewardRequested = false;
            if (alive() && resumed) {
              a.toast(UiLanguage.text("No rewarded ad available. Try again later."));
              focusChanged(a.hasWindowFocus());
            }
          }
        });
  }

  private void presentReward() {
    if (!rewardRequested || reward == null || !resumed || !a.hasWindowFocus() || fullScreen || !allowed()) return;
    rewardRequested = false;
    if (SystemClock.elapsedRealtime() - rewardTime >= HOUR) {
      reward = null;
      requestReward();
      return;
    }
    RewardedAd selected = reward;
    reward = null;
    fullScreen = true;
    selected.setFullScreenContentCallback(new FullScreenContentCallback() {
      @Override public void onAdDismissedFullScreenContent() {
        fullScreen = false;
        focusChanged(a.hasWindowFocus());
        if (alive() && a.page == 2) a.render();
      }
      @Override public void onAdFailedToShowFullScreenContent(AdError error) {
        fullScreen = false; focusChanged(a.hasWindowFocus()); a.toast(UiLanguage.text("Ad unavailable. Try again later."));
      }
    });
    selected.show(a, item -> {
      a.prefs.edit().putLong("adFreeUntil", System.currentTimeMillis() + REWARD_PERIOD).apply();
      destroy();
      a.toast(UiLanguage.text("Three ad-free hours started"));
    });
  }

  void pause() { if (banner != null) banner.pause(); }
  void resume() { if (banner != null && a.page == 2) banner.resume(); }
  void destroy() {
    if (banner != null) {
      if (banner.getParent() instanceof ViewGroup) ((ViewGroup) banner.getParent()).removeView(banner);
      banner.destroy(); banner = null;
    }
    inter = null; reward = null; rewardRequested = false;
  }
}
