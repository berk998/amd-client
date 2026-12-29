package com.example.amdclient.robolectric;

import com.example.amdclient.EpisodeWorker;
import com.example.amdclient.Rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class RulesTest {
    private final Context ctx = ApplicationProvider.getApplicationContext();

    @After
    public void tearDown() {
        ctx.getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
        File cache = new File(ctx.getFilesDir(), "rules.json");
        if (cache.exists() && !cache.delete()) throw new AssertionError("не удалось удалить кэш правил");
        Rules.loadCached(ctx);
    }

    @Test
    public void builtinRulesAreLoadedFromAssets() {
        Rules.loadCached(ctx);
        Rules r = Rules.get(ctx);
        assertEquals(6, r.version);
        assertEquals("2026-12-21", r.updated);
        assertFalse(r.block.isEmpty());
        assertFalse(r.hide.isEmpty());
        assertTrue(r.js.contains("__amdAd"));
    }

    @Test
    public void shouldBlockIsCaseInsensitiveAndHandlesNull() {
        Rules r = new Rules();
        r.block.add("cdn.adfinity.pro");
        r.block.add("yandex.ru/ads/");

        assertFalse(r.shouldBlock(null));
        assertTrue(r.shouldBlock("https://CDN.ADFINITY.PRO/code/7049/adfinity.js"));
        assertTrue(r.shouldBlock("https://yandex.ru/ADS/script.js"));
        assertFalse(r.shouldBlock("https://amd.online/raspisanie.html"));
    }

    @Test
    public void rulesUrlUsesSavedOverrideOrDefault() {
        assertEquals(Rules.REMOTE_URL, Rules.url(ctx));

        ctx.getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE)
                .edit().putString(Rules.KEY_RULES_URL, "  https://example.org/rules.json  ").commit();
        assertEquals("https://example.org/rules.json", Rules.url(ctx));

        ctx.getSharedPreferences(EpisodeWorker.PREFS, Context.MODE_PRIVATE)
                .edit().putString(Rules.KEY_RULES_URL, "   ").commit();
        assertEquals(Rules.REMOTE_URL, Rules.url(ctx));
    }

    @Test
    public void olderCachedRulesAreNotApplied() throws Exception {
        writeCache("{\"version\":1,\"block\":[\"old-domain.example\"]}");
        Rules.loadCached(ctx);
        assertEquals(6, Rules.get(ctx).version);
        assertFalse(Rules.get(ctx).shouldBlock("https://old-domain.example/x"));
    }

    @Test
    public void newerCachedRulesAreApplied() throws Exception {
        writeCache("{\"version\":7,\"block\":[\"new-tracker.example\"],\"pollMinutes\":20}");
        Rules.loadCached(ctx);
        assertEquals(7, Rules.get(ctx).version);
        assertEquals(20, Rules.get(ctx).pollMinutes);
        assertTrue(Rules.get(ctx).shouldBlock("https://new-tracker.example/ad.js"));
    }

    /** Регрессия: java.nio.file.Files отсутствует на API 21–25, кэш не должен ронять приложение. */
    @Test
    @Config(sdk = 23)
    public void loadCachedWorksOnApi23WithoutJavaNioFile() throws Exception {
        writeCache("{\"version\":7,\"scheduleUrl\":\"https://amd.online/raspisanie.html\"}");
        Rules.loadCached(ctx);
        assertEquals(7, Rules.get(ctx).version);
    }

    private void writeCache(String json) throws Exception {
        File cache = new File(ctx.getFilesDir(), "rules.json");
        try (FileOutputStream out = new FileOutputStream(cache)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }
}
