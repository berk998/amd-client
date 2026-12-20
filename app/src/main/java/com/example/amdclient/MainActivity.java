package com.example.amdclient;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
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

import androidx.appcompat.app.AppCompatActivity;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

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

    private WebView web;
    private FrameLayout webContainer;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private ProgressBar progress;
    private ScrollView scheduleContainer, diagContainer;
    private LinearLayout scheduleList;
    private TextView diagText;
    private EditText rulesUrl;
    private SharedPreferences sp;
    private int blocked = 0;
    private int tab = TAB_SITE;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sp = getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE);
        Rules.loadCached(this);
        Notifications.ensure(this);

        webContainer = findViewById(R.id.web_container);
        progress = findViewById(R.id.progress);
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
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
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
                webContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                view.bringToFront();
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

        String start = getIntent().getStringExtra("url");
        if (start == null || start.isEmpty()) start = Rules.get(this).scheduleUrl;
        web.loadUrl(start);

        scheduleEnqueued();
        updateDiag();
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Rules.fetchAsync(this, () -> runOnUiThread(() -> {
            applyPatch();
            updateDiag();
        }));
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
        String js = Rules.get(this).js;
        if (js != null && !js.isEmpty()) web.evaluateJavascript(js, null);
    }

    private void showTab(int t) {
        tab = t;
        webContainer.setVisibility(t == TAB_SITE ? View.VISIBLE : View.GONE);
        scheduleContainer.setVisibility(t == TAB_SCHEDULE ? View.VISIBLE : View.GONE);
        diagContainer.setVisibility(t == TAB_DIAG ? View.VISIBLE : View.GONE);
        if (t == TAB_DIAG) updateDiag();
        if (t == TAB_SCHEDULE && scheduleList.getChildCount() == 0) loadSchedule();
    }

    private void hideFullscreen() {
        if (fullscreenView == null) return;
        webContainer.removeView(fullscreenView);
        fullscreenView = null;
        if (fullscreenCallback != null) fullscreenCallback.onCustomViewHidden();
        fullscreenCallback = null;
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

    private void reloadRules() {
        String u = rulesUrl.getText().toString().trim();
        if (!u.isEmpty()) sp.edit().putString(Rules.KEY_RULES_URL, u).apply();
        Toast.makeText(this, "Обновляем правила…", Toast.LENGTH_SHORT).show();
        Rules.fetchAsync(this, () -> runOnUiThread(() -> {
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
        Executors.newSingleThreadExecutor().execute(() -> {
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
            runOnUiThread(() -> renderSchedule(result, err));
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
