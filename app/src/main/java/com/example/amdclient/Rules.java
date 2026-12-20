package com.example.amdclient;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/** Блокирующие и парсинг-правила. Обновляются удалённо без пересборки APK. */
public final class Rules {
    // Публичный файл: GitHub отдаёт репозиторий только с авторизацией, приложение её не имеет.
    public static final String REMOTE_URL = "https://files.catbox.moe/jz44ki.json";
    public static final String KEY_RULES_URL = "rules_url";

    public static String url(Context c) {
        String u = c.getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_RULES_URL, REMOTE_URL);
        return (u == null || u.trim().isEmpty()) ? REMOTE_URL : u.trim();
    }

    private static final String DEFAULT_JSON = "{"
            + "\"version\":1,"
            + "\"updated\":\"2026-12-20\","
            + "\"block\":[\"cdn.adfinity.pro\",\"yandex.ru/ads/\",\"mc.yandex.ru\","
            + "\"an.yandex.ru\",\"yandex.st\",\"aser.pro/ad.png\",\"ads.adfox.ru\","
            + "\"banners.adfox.ru\",\"googleads.g.doubleclick.net\","
            + "\"pagead2.googlesyndication.com\"],"
            + "\"hide\":[\".amd-adfree-banner\",\".adsbox\",\".ad-container\",\".ad-banner\"],"
            + "\"js\":\"(function(){var s=[\\\".amd-adfree-banner\\\",\\\".adsbox\\\",\\\".ad-container\\\",\\\".ad-banner\\\"];function c(){s.forEach(function(q){document.querySelectorAll(q).forEach(function(e){e.remove();});});}c();setInterval(c,2500);})();\","
            + "\"scheduleUrl\":\"https://amd.online/raspisanie.html\","
            + "\"pollMinutes\":15"
            + "}";

    public int version = 1;
    public String updated = "";
    public final List<String> block = new ArrayList<>();
    public final List<String> hide = new ArrayList<>();
    public String js = "";
    public String scheduleUrl = "https://amd.online/raspisanie.html";
    public int pollMinutes = 15;
    public String error = "";

    private static Rules current;

    public static synchronized Rules get(Context c) {
        if (current == null) loadCached(c);
        return current;
    }

    public static synchronized void loadCached(Context c) {
        try {
            File f = cacheFile(c);
            if (f.exists()) {
                String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                current = fromJson(s);
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            current = fromJson(DEFAULT_JSON);
        } catch (Exception e) {
            current = new Rules();
        }
    }

    public static void fetchAsync(Context c, Runnable done) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(url(c)).openConnection();
                con.setConnectTimeout(10000);
                con.setReadTimeout(10000);
                con.setRequestProperty("User-Agent", "AMDClient/0.1");
                int code = con.getResponseCode();
                if (code != 200) throw new IllegalStateException("HTTP " + code);
                InputStream in = con.getInputStream();
                String s = new String(readAll(in), StandardCharsets.UTF_8);
                in.close();
                Rules parsed = fromJson(s);
                File f = cacheFile(c);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(s.getBytes(StandardCharsets.UTF_8));
                }
                synchronized (Rules.class) {
                    current = parsed;
                }
            } catch (Exception e) {
                Rules r = get(c);
                r.error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            if (done != null) done.run();
        });
    }

    private static Rules fromJson(String s) throws Exception {
        JSONObject o = new JSONObject(s);
        Rules r = new Rules();
        r.version = o.optInt("version", 1);
        r.updated = o.optString("updated", "");
        r.scheduleUrl = o.optString("scheduleUrl", "https://amd.online/raspisanie.html");
        r.pollMinutes = o.optInt("pollMinutes", 15);
        r.js = o.optString("js", "");
        JSONArray block = o.optJSONArray("block");
        if (block != null) for (int i = 0; i < block.length(); i++) r.block.add(block.getString(i).toLowerCase());
        JSONArray hide = o.optJSONArray("hide");
        if (hide != null) for (int i = 0; i < hide.length(); i++) r.hide.add(hide.getString(i));
        return r;
    }

    public boolean shouldBlock(String url) {
        if (url == null) return false;
        String u = url.toLowerCase();
        for (String p : block) if (!p.isEmpty() && u.contains(p)) return true;
        return false;
    }

    private static File cacheFile(Context c) {
        return new File(c.getFilesDir(), "rules.json");
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
