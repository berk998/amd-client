package com.example.amdclient;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Чистая логика опроса расписания без Android — быстро тестируется на JVM. */
public final class EpisodeState {
    private EpisodeState() {}

    public static Map<String, Integer> episodeMap(List<ScheduleParser.Anime> items) {
        Map<String, Integer> now = new HashMap<>();
        for (ScheduleParser.Anime a : items) {
            if (a.href != null && a.episode > 0) now.put(a.href, a.episode);
        }
        return now;
    }

    public static Map<String, Integer> loadMap(String s) {
        Map<String, Integer> m = new HashMap<>();
        try {
            JSONObject o = new JSONObject(s);
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, o.getInt(k));
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    public static String saveMap(Map<String, Integer> m) {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            try {
                o.put(e.getKey(), e.getValue());
            } catch (Exception ignored) {
            }
        }
        return o.toString();
    }

    /** Тайтлы из followed, у которых номер серии вырос относительно сохранённого. */
    public static List<ScheduleParser.Anime> newEpisodes(List<ScheduleParser.Anime> items,
            Map<String, Integer> previous, Set<String> followed) {
        List<ScheduleParser.Anime> out = new ArrayList<>();
        for (ScheduleParser.Anime a : items) {
            if (a.href == null || !followed.contains(a.href)) continue;
            Integer prev = previous.get(a.href);
            Integer cur = a.episode;
            if (prev != null && cur != null && cur > prev) out.add(a);
        }
        return out;
    }

    /** Добавить свежие серии к сохранённой карте, не теряя тайтлы при неполном расписании. */
    public static Map<String, Integer> merge(Map<String, Integer> previous, Map<String, Integer> fresh) {
        Map<String, Integer> out = new HashMap<>(previous);
        out.putAll(fresh);
        return out;
    }
}
