package com.example.amdclient;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Опрос расписания и уведомление о новых сериях выбранных тайтлов. */
public class EpisodeWorker extends Worker {
    public static final String PREFS = "amd";
    public static final String KEY_FOLLOWED = "followed";
    public static final String KEY_EPISODES = "episodes";
    public static final String KEY_INIT = "episodes_init";
    public static final String KEY_ERROR = "worker_error";
    public static final String KEY_LAST_CHECK = "last_check";

    public EpisodeWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            Rules rules = Rules.get(c);
            List<ScheduleParser.Anime> items = ScheduleParser.parse(Net.get(rules.scheduleUrl));

            Map<String, Integer> now = new HashMap<>();
            for (ScheduleParser.Anime a : items) {
                if (a.href != null && a.episode > 0) now.put(a.href, a.episode);
            }

            Map<String, Integer> old = loadMap(sp.getString(KEY_EPISODES, "{}"));
            boolean init = sp.getBoolean(KEY_INIT, false);
            Set<String> followed = sp.getStringSet(KEY_FOLLOWED, new HashSet<>());

            if (!init) {
                saveMap(sp, now);
                sp.edit().putBoolean(KEY_INIT, true).putString(KEY_ERROR, "")
                        .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
                return Result.success();
            }

            for (ScheduleParser.Anime a : items) {
                if (a.href == null || !followed.contains(a.href)) continue;
                Integer prev = old.get(a.href);
                Integer cur = now.get(a.href);
                if (prev != null && cur != null && cur > prev) {
                    Notifications.post(c, "Новая серия: " + a.title,
                            "Серия " + cur + " (" + a.day + " ~ " + a.time + ")", a.url(rules.scheduleUrl));
                }
            }
            saveMap(sp, now);
            sp.edit().putString(KEY_ERROR, "").putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();
        } catch (Exception e) {
            sp.edit().putString(KEY_ERROR, e.getMessage() == null ? e.toString() : e.getMessage()).apply();
        }
        return Result.success();
    }

    private static Map<String, Integer> loadMap(String s) {
        Map<String, Integer> m = new HashMap<>();
        try {
            JSONObject o = new JSONObject(s);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, o.getInt(k));
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    private static void saveMap(SharedPreferences sp, Map<String, Integer> m) {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            try {
                o.put(e.getKey(), e.getValue());
            } catch (Exception ignored) {
            }
        }
        sp.edit().putString(KEY_EPISODES, o.toString()).apply();
    }
}
