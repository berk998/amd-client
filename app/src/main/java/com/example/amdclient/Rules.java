package com.example.amdclient;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Блокирующие и парсинг-правила. Обновляются удалённо без пересборки APK. */
public final class Rules {
    // Публичный файл: GitHub отдаёт репозиторий только с авторизацией, приложение её не имеет.
    public static final String REMOTE_URL = "https://files.catbox.moe/96r019.json";
    public static final String KEY_RULES_URL = "rules_url";

    public static String url(Context c) {
        String u = c.getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_RULES_URL, REMOTE_URL);
        return (u == null || u.trim().isEmpty()) ? REMOTE_URL : u.trim();
    }

    private static final java.util.concurrent.ExecutorService POOL =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final int MAX_RULES_BYTES = 1024 * 1024;

    public int version = 1;
    public String updated = "";
    public final List<String> block = new ArrayList<>();
    public final List<String> hide = new ArrayList<>();
    public String js = "";
    public String scheduleUrl = "https://amd.online/raspisanie.html";
    public int pollMinutes = 15;
    public volatile String error = "";

    private static Rules current;
    private static Rules builtin;

    public static synchronized Rules get(Context c) {
        if (current == null) loadCached(c);
        return current;
    }

    /** Встроенные правила из assets (config/rules.json, см. sourceSets в build.gradle). */
    private static synchronized Rules builtin(Context c) {
        if (builtin == null) {
            try (InputStream in = c.getAssets().open("rules.json")) {
                builtin = fromJson(new String(readAll(in), StandardCharsets.UTF_8));
            } catch (Exception e) {
                builtin = new Rules();
            }
        }
        return builtin;
    }

    public static synchronized void loadCached(Context c) {
        Rules base = builtin(c);
        try {
            File f = cacheFile(c);
            if (f.exists()) {
                String s;
                try (InputStream in = new FileInputStream(f)) {
                    s = new String(readAll(in), StandardCharsets.UTF_8);
                }
                Rules cached = fromJson(s);
                // Встроенные правила новее кэша: не откатываться на старую версию.
                current = cached.version >= base.version ? cached : base;
                return;
            }
        } catch (Exception ignored) {
        }
        current = base;
    }

    public static void fetchAsync(Context c, Runnable done) {
        POOL.execute(() -> {
            HttpURLConnection con = null;
            try {
                URL u = new URL(url(c));
                String proto = u.getProtocol();
                if (!"https".equalsIgnoreCase(proto) && !"http".equalsIgnoreCase(proto)) {
                    throw new IllegalArgumentException("Нужен адрес http(s): " + proto);
                }
                con = (HttpURLConnection) u.openConnection();
                con.setConnectTimeout(10000);
                con.setReadTimeout(10000);
                con.setInstanceFollowRedirects(true);
                con.setRequestProperty("User-Agent", "AMDClient/0.1");
                int code = con.getResponseCode();
                if (code != 200) throw new IllegalStateException("HTTP " + code);
                String s;
                try (InputStream in = con.getInputStream()) {
                    s = new String(readAll(in), StandardCharsets.UTF_8);
                }
                Rules parsed = fromJson(s);
                parsed.error = "";
                if (parsed.version >= get(c).version) {
                    File f = cacheFile(c);
                    try (FileOutputStream out = new FileOutputStream(f)) {
                        out.write(s.getBytes(StandardCharsets.UTF_8));
                    }
                    synchronized (Rules.class) {
                        current = parsed;
                    }
                }
            } catch (Exception e) {
                Rules r = get(c);
                r.error = e.getMessage() == null ? e.toString() : e.getMessage();
            } finally {
                if (con != null) con.disconnect();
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
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > MAX_RULES_BYTES) throw new IllegalStateException("Файл правил слишком большой");
        }
        return out.toByteArray();
    }
}
