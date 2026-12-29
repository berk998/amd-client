package com.example.amdclient;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {
    private static final int TAB_SITE = 0, TAB_SCHEDULE = 1, TAB_DIAG = 2;
    private static final String WORK_NAME = "amd-episodes";
    private static final String KEY_LAST_URL = "last_url";
    private static final String KEY_LAST_TAB = "last_tab";

    /** Сообщает нативному коду границы плеера в координатах WebView. */
    private static final String PLAYER_RECT_JS =
            "(function(){var s=['.player_blok','.frame_video_mod','video','.pmovie'];"
            + "function r(){for(var i=0;i<s.length;i++){var e=document.querySelector(s[i]);"
            + "if(e){var b=e.getBoundingClientRect();if(b.width>80&&b.height>80){"
            + "window.amdPlayer.setRect(Math.round(b.left),Math.round(b.top),"
            + "Math.round(b.right),Math.round(b.bottom));return;}}}"
            + "window.amdPlayer.setRect(0,0,0,0);}"
            + "r();if(!window.__amdRect){window.__amdRect=1;"
            + "window.addEventListener('scroll',r,true);window.addEventListener('resize',r);"
            + "new MutationObserver(function(){requestAnimationFrame(r);})"
            + ".observe(document.documentElement,{childList:true,subtree:true});}})();";

    private WebView web;
    private FrameLayout webContainer;
    private View topBar;
    private View fullscreenView;
    private FrameLayout fullscreenRoot;
    private PlayerHud webHud, fullscreenHud;
    private PlayerGestureController webGestures, fullscreenGestures;
    private boolean gestureInPlayer;
    private int[] playerBounds;
    private boolean immersive;
    private boolean destroyed;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private ProgressBar progress, refreshSpinner;
    private ScrollView scheduleContainer, diagContainer;
    private LinearLayout scheduleList;
    private TextView diagText;
    private EditText rulesUrl;
    private SharedPreferences sp;
    private int blocked = 0;
    private int tab = TAB_SITE;
    private float touchStartX, touchStartY;
    private boolean pageAtTop = true;
    private boolean refreshArmed = false;
    private boolean scrollChecked = false;
    private static final java.util.concurrent.ExecutorService BG =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sp = getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE);
        Rules.loadCached(this);
        Notifications.ensure(this);

        webContainer = findViewById(R.id.web_container);
        topBar = findViewById(R.id.top_bar);
        progress = findViewById(R.id.progress);
        refreshSpinner = findViewById(R.id.refresh_spinner);

        // Android 15 рисует приложение под строкой состояния: отступаем шапку вниз.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(topBar, (v, insets) -> {
            androidx.core.graphics.Insets bars =
                    insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), bars.top + dp(4),
                    v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
        scheduleContainer = findViewById(R.id.schedule_container);
        diagContainer = findViewById(R.id.diag_container);
        scheduleList = findViewById(R.id.schedule_list);
        diagText = findViewById(R.id.diag_text);
        rulesUrl = findViewById(R.id.rules_url);
        rulesUrl.setText(Rules.url(this));

        web = new WebView(this);
        web.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        webContainer.addView(web);
        webHud = new PlayerHud(this);
        webContainer.addView(webHud, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        webGestures = new PlayerGestureController(this, webHud);
        web.addJavascriptInterface(new PlayerBridge(), "amdPlayer");
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        // Жесты в плеере (яркость слева, звук справа) + смахнуть сверху вниз для обновления.
        web.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                gestureInPlayer = playerBounds != null && e.getX() >= playerBounds[0] - 8
                        && e.getX() <= playerBounds[2] + 8
                        && e.getY() >= playerBounds[1] - 8 && e.getY() <= playerBounds[3] + 8;
                webGestures.onTouch(v, e);
            } else if (gestureInPlayer) {
                boolean handled = webGestures.onTouch(v, e);
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    gestureInPlayer = false;
                }
                if (handled) return true;
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    touchStartX = e.getX();
                    touchStartY = e.getY();
                    refreshArmed = false;
                    scrollChecked = false;
                    refreshSpinner.setVisibility(View.GONE);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - touchStartX;
                    float dy = e.getY() - touchStartY;
                    if (!scrollChecked && dy > dp(16)) {
                        // Один запрос на жест, только когда палец пошёл вниз.
                        scrollChecked = true;
                        web.evaluateJavascript(
                                "(window.scrollY||document.documentElement.scrollTop||0)", value -> {
                                    String t = value == null ? "" : value.replace("\"", "").trim();
                                    pageAtTop = t.isEmpty() || t.equals("0") || t.startsWith("0.");
                                });
                    }
                    if (pageAtTop && dy > dp(110) && dy > Math.abs(dx) * 1.5f) {
                        if (!refreshArmed) {
                            refreshArmed = true;
                            refreshSpinner.bringToFront();
                            refreshSpinner.setVisibility(View.VISIBLE);
                        }
                    } else if (refreshArmed && dy < dp(70)) {
                        refreshArmed = false;
                        refreshSpinner.setVisibility(View.GONE);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP: {
                    if (refreshArmed && pageAtTop && web.getUrl() != null) {
                        web.reload();
                    } else {
                        refreshSpinner.setVisibility(View.GONE);
                    }
                    refreshArmed = false;
                    break;
                }
                case MotionEvent.ACTION_CANCEL:
                    refreshArmed = false;
                    refreshSpinner.setVisibility(View.GONE);
                    break;
                default:
                    break;
            }
            return false;
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                if (u.startsWith("tel:") || u.startsWith("mailto:")) {
                    try {
                        startActivity(Intent.parseUri(u, 0));
                    } catch (Exception ignored) {
                    }
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (Rules.get(getApplicationContext()).shouldBlock(r.getUrl().toString())) {
                    blocked++;
                    return new WebResourceResponse("text/plain", "UTF-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }

            @Override
            public void onReceivedSslError(WebView v, SslErrorHandler handler, SslError error) {
                // Битый/поддельный сертификат не принимаем.
                handler.cancel();
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                if (fullscreenView == null) progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError err) {
                if (r != null && r.isForMainFrame()) {
                    progress.setVisibility(View.GONE);
                    refreshSpinner.setVisibility(View.GONE);
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
                refreshSpinner.setVisibility(View.GONE);
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    sp.edit().putString(KEY_LAST_URL, url).apply();
                }
                applyPatch();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                if (p >= 100) progress.setVisibility(View.GONE);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullscreenView != null) {
                    cb.onCustomViewHidden();
                    return;
                }
                fullscreenView = view;
                fullscreenCallback = cb;
                if (fullscreenRoot == null) {
                    fullscreenRoot = new FrameLayout(MainActivity.this);
                    fullscreenHud = new PlayerHud(MainActivity.this);
                    fullscreenGestures = new PlayerGestureController(MainActivity.this, fullscreenHud);
                    fullscreenRoot.setOnTouchListener(fullscreenGestures);
                }
                fullscreenRoot.removeAllViews();
                fullscreenRoot.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenRoot.addView(fullscreenHud, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                webContainer.addView(fullscreenRoot, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                view.bringToFront();
                applyImmersive(true);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreen();
            }
        });

        findViewById(R.id.btn_site).setOnClickListener(v -> showTab(TAB_SITE));
        findViewById(R.id.btn_schedule).setOnClickListener(v -> showTab(TAB_SCHEDULE));
        findViewById(R.id.btn_diag).setOnClickListener(v -> showTab(TAB_DIAG));
        findViewById(R.id.btn_back).setOnClickListener(v -> goBack());
        findViewById(R.id.btn_reload_rules).setOnClickListener(v -> reloadRules());
        findViewById(R.id.btn_check_now).setOnClickListener(v -> {
            WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(EpisodeWorker.class).build());
            Toast.makeText(this, "Проверка запущена", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btn_reset_state).setOnClickListener(v -> {
            sp.edit().remove(EpisodeWorker.KEY_EPISODES).remove(EpisodeWorker.KEY_INIT)
                    .remove(EpisodeWorker.KEY_ERROR).remove(EpisodeWorker.KEY_LAST_CHECK).apply();
            WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(EpisodeWorker.class).build());
            Toast.makeText(this, "Состояние сброшено", Toast.LENGTH_SHORT).show();
        });

        // Последняя открытая страница (или ссылка из уведомления).
        String start = getIntent().getStringExtra("url");
        int startTab = sp.getInt(KEY_LAST_TAB, TAB_SITE);
        if (start == null || start.isEmpty()) {
            start = sp.getString(KEY_LAST_URL, "");
            if (start == null) start = "";
        } else {
            startTab = TAB_SITE;
        }
        if (start.isEmpty()) start = Rules.get(this).scheduleUrl;
        web.loadUrl(start);
        showTab(startTab);

        scheduleEnqueued();
        updateDiag();
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Rules.fetchAsync(this, () -> runOnUiThread(() -> {
            if (destroyed) return;
            applyPatch();
            updateDiag();
        }));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void scheduleEnqueued() {
        int minutes = Math.max(15, Rules.get(this).pollMinutes);
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(EpisodeWorker.class, minutes, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE, req);
    }

    private void applyPatch() {
        web.evaluateJavascript(PLAYER_RECT_JS, null);
        if (!isAmdSite(web.getUrl())) {
            playerBounds = null;
            return;
        }
        Rules r = Rules.get(this);
        StringBuilder js = new StringBuilder();
        StringBuilder css = new StringBuilder();
        for (String q : r.hide) {
            if (q != null && !q.trim().isEmpty()) css.append(q.trim()).append("{display:none !important;}");
        }
        if (css.length() > 0) {
            js.append("(function(){var id='amd-hide-style';var s=document.getElementById(id);")
                    .append("if(!s){s=document.createElement('style');s.id=id;")
                    .append("(document.head||document.documentElement).appendChild(s);}")
                    .append("s.textContent=").append(JSONObject.quote(css.toString())).append(";})();");
        }
        if (r.js != null && !r.js.isEmpty()) js.append(r.js);
        if (js.length() > 0) web.evaluateJavascript(js.toString(), null);
    }

    private final class PlayerBridge {
        @JavascriptInterface
        public void setRect(int left, int top, int right, int bottom) {
            playerBounds = new int[]{left, top, right, bottom};
        }
    }

    private static boolean isAmdSite(String u) {
        if (u == null) return false;
        String host = Uri.parse(u).getHost();
        if (host == null) return false;
        host = host.toLowerCase();
        return host.equals("amd.online") || host.endsWith(".amd.online")
                || host.equals("animedia.online") || host.endsWith(".animedia.online")
                || host.equals("amedia.biz") || host.endsWith(".amedia.biz");
    }

    private void showTab(int t) {
        tab = t;
        sp.edit().putInt(KEY_LAST_TAB, t).apply();
        webContainer.setVisibility(t == TAB_SITE ? View.VISIBLE : View.GONE);
        scheduleContainer.setVisibility(t == TAB_SCHEDULE ? View.VISIBLE : View.GONE);
        diagContainer.setVisibility(t == TAB_DIAG ? View.VISIBLE : View.GONE);
        if (t == TAB_DIAG) updateDiag();
        if (t == TAB_SCHEDULE && scheduleList.getChildCount() == 0) loadSchedule();
    }

    /** Полный экран плеера: спрятать шапку и системную строку состояния. */
    private void applyImmersive(boolean on) {
        if (immersive == on) return; // поворот не должен повторно дёргать системные панели
        immersive = on;
        topBar.setVisibility(on ? View.GONE : View.VISIBLE);
        if (on) progress.setVisibility(View.GONE);
        WindowInsetsControllerCompat c =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        if (on) {
            c.hide(WindowInsetsCompat.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            c.show(WindowInsetsCompat.Type.systemBars());
            // Пересчитать отступ шапки после возврата из полноэкранного режима.
            androidx.core.view.ViewCompat.requestApplyInsets(topBar);
        }
    }

    /** Поворот обрабатывается без пересоздания Activity: только синхронный пересчёт insets и размеров. */
    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (topBar != null) androidx.core.view.ViewCompat.requestApplyInsets(topBar);
        if (fullscreenRoot != null) {
            fullscreenRoot.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            fullscreenRoot.requestLayout();
        }
        if (web != null) web.evaluateJavascript(PLAYER_RECT_JS, null);
    }

    private void hideFullscreen() {
        if (fullscreenView == null) return;
        fullscreenRoot.removeAllViews();
        webContainer.removeView(fullscreenRoot);
        fullscreenView = null;
        if (fullscreenCallback != null) fullscreenCallback.onCustomViewHidden();
        fullscreenCallback = null;
        applyImmersive(false);
    }

    private void goBack() {
        if (fullscreenView != null) {
            web.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.pause && v.pause())", null);
            hideFullscreen();
            return;
        }
        if (tab != TAB_SITE) {
            showTab(TAB_SITE);
            return;
        }
        if (web.canGoBack()) web.goBack();
        else finish();
    }

    @Override
    public void onBackPressed() {
        goBack();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (fullscreenView != null) hideFullscreen();
        if (web != null) {
            web.removeJavascriptInterface("amdPlayer");
            webContainer.removeView(web);
            web.destroy();
            web = null;
        }
        webGestures = null;
        fullscreenGestures = null;
        super.onDestroy();
    }

    private void reloadRules() {
        String u = rulesUrl.getText().toString().trim();
        if (!u.isEmpty()) sp.edit().putString(Rules.KEY_RULES_URL, u).apply();
        Toast.makeText(this, "Обновляем правила…", Toast.LENGTH_SHORT).show();
        Rules.fetchAsync(this, () -> runOnUiThread(() -> {
            if (destroyed) return;
            applyPatch();
            scheduleEnqueued();
            updateDiag();
            Toast.makeText(this, "Правила v" + Rules.get(this).version, Toast.LENGTH_SHORT).show();
        }));
    }

    private void loadSchedule() {
        scheduleList.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("Загружаем расписание…");
        loading.setTextColor(0xff9fb2cf);
        scheduleList.addView(loading);
        BG.execute(() -> {
            String error = null;
            List<ScheduleParser.Anime> items = new ArrayList<>();
            try {
                Rules r = Rules.get(this);
                items = ScheduleParser.parse(Net.get(r.scheduleUrl));
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final List<ScheduleParser.Anime> result = items;
            final String err = error;
            runOnUiThread(() -> {
                if (!destroyed) renderSchedule(result, err);
            });
        });
    }

    private void renderSchedule(List<ScheduleParser.Anime> items, String error) {
        scheduleList.removeAllViews();
        if (error != null) {
            TextView t = new TextView(this);
            t.setText("Ошибка: " + error);
            t.setTextColor(0xffff8a80);
            scheduleList.addView(t);
            return;
        }
        Set<String> followed = new HashSet<>(sp.getStringSet(EpisodeWorker.KEY_FOLLOWED, new HashSet<>()));
        Rules r = Rules.get(this);
        for (ScheduleParser.Anime a : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(4, 8, 4, 8);
            CheckBox cb = new CheckBox(this);
            cb.setChecked(followed.contains(a.href));
            cb.setOnCheckedChangeListener((CompoundButton b, boolean on) -> {
                Set<String> set = new HashSet<>(sp.getStringSet(EpisodeWorker.KEY_FOLLOWED, new HashSet<>()));
                if (on) set.add(a.href);
                else set.remove(a.href);
                sp.edit().putStringSet(EpisodeWorker.KEY_FOLLOWED, set).apply();
            });
            TextView text = new TextView(this);
            text.setText(a.title + "\n" + a.day + " ~ " + a.time + " · серия " + a.episode);
            text.setTextColor(0xffe8eef8);
            text.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            text.setPadding(8, 0, 8, 0);
            Button watch = new Button(this);
            watch.setText(R.string.watch);
            watch.setOnClickListener(v -> {
                showTab(TAB_SITE);
                web.loadUrl(a.url(r.scheduleUrl));
            });
            row.addView(cb);
            row.addView(text);
            row.addView(watch);
            scheduleList.addView(row);
        }
    }

    private void updateDiag() {
        if (diagText == null) return;
        Rules r = Rules.get(this);
        long last = sp.getLong(EpisodeWorker.KEY_LAST_CHECK, 0);
        String lastText = last == 0 ? "никогда" : DateUtils.getRelativeTimeSpanString(last).toString();
        String err = sp.getString(EpisodeWorker.KEY_ERROR, "");
        if (err == null) err = "";
        String rulesErr = r.error == null ? "" : r.error;
        diagText.setText("Адрес правил: " + Rules.url(this)
                + "\nПравила: v" + r.version + " от " + r.updated
                + "\nЗаблокировано запросов за сеанс: " + blocked
                + "\nВыбрано тайтлов: " + sp.getStringSet(EpisodeWorker.KEY_FOLLOWED, new HashSet<>()).size()
                + "\nПоследняя проверка: " + lastText
                + "\nПроверка каждые: " + Math.max(15, r.pollMinutes) + " мин"
                + (err.isEmpty() ? "" : "\nОшибка опроса: " + err)
                + (rulesErr.isEmpty() ? "" : "\nОшибка правил: " + rulesErr));
    }
}
