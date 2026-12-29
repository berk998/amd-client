package com.example.amdclient;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EpisodeStateTest {
    private static ScheduleParser.Anime anime(String href, int episode) {
        ScheduleParser.Anime a = new ScheduleParser.Anime();
        a.href = href;
        a.title = "Title " + href;
        a.episode = episode;
        return a;
    }

    @Test
    public void episodeMapSkipsNullHrefAndZeroEpisode() {
        List<ScheduleParser.Anime> items = Arrays.asList(
                anime("/a.html", 5), anime("/b.html", 0), anime(null, 7), anime("/c.html", 12));
        Map<String, Integer> map = EpisodeState.episodeMap(items);
        assertEquals(2, map.size());
        assertEquals(Integer.valueOf(5), map.get("/a.html"));
        assertEquals(Integer.valueOf(12), map.get("/c.html"));
    }

    @Test
    public void loadAndSaveMapRoundTrip() {
        Map<String, Integer> map = new HashMap<>();
        map.put("/a.html", 11);
        map.put("/b.html", 257);
        assertEquals(map, EpisodeState.loadMap(EpisodeState.saveMap(map)));
        assertTrue(EpisodeState.loadMap("{broken json").isEmpty());
    }

    @Test
    public void newEpisodesOnlyForFollowedWithIncreasedNumber() {
        List<ScheduleParser.Anime> items = Arrays.asList(
                anime("/a.html", 6), anime("/b.html", 3), anime("/c.html", 10), anime("/d.html", 1));
        Map<String, Integer> old = new HashMap<>();
        old.put("/a.html", 5);
        old.put("/b.html", 3);
        old.put("/c.html", 11);
        Set<String> followed = new HashSet<>(Arrays.asList("/a.html", "/b.html", "/c.html", "/d.html"));

        List<ScheduleParser.Anime> fresh = EpisodeState.newEpisodes(items, old, followed);
        assertEquals(1, fresh.size());
        assertEquals("/a.html", fresh.get(0).href);
        assertEquals(6, fresh.get(0).episode);
    }

    @Test
    public void partialScheduleDoesNotWipePreviousEpisodes() {
        // Регрессия: раньше пустое расписание обнуляло episodes и ломало уведомления навсегда.
        Map<String, Integer> old = new HashMap<>();
        old.put("/a.html", 5);
        old.put("/b.html", 9);
        Map<String, Integer> fresh = EpisodeState.episodeMap(Collections.singletonList(anime("/c.html", 1)));

        Map<String, Integer> merged = EpisodeState.merge(old, fresh);
        assertEquals(Integer.valueOf(5), merged.get("/a.html"));
        assertEquals(Integer.valueOf(9), merged.get("/b.html"));
        assertEquals(Integer.valueOf(1), merged.get("/c.html"));
        assertFalse(merged.isEmpty());
    }
}
