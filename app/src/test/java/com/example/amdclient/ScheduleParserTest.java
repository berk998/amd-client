package com.example.amdclient;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class ScheduleParserTest {
    private static final String HTML = ""
            + "<div id=\"content-1\">"
            + "<a class=\"ftop-item d-flex has-overlay\" href=\"/5768-psajren.html\">"
            + "<div class=\"ftop-item__title\">Псайрен</div>"
            + "<div class=\"ftop-item__meta\">Время выхода ~ <span>20:00</span></div>"
            + "<div class=\"animseri\"><span>11</span>серия</div>"
            + "</a>"
            + "<a class=\"ftop-item\" href=\"https://amd.online/5840-zamok.html\">"
            + "<div class=\"ftop-item__title\">Замок владыки демонов</div>"
            + "<div class=\"ftop-item__meta\">~ <span>нестабильно</span></div>"
            + "<div class=\"animseri\"><span>1</span>серия</div>"
            + "</a>"
            + "<a class=\"ftop-item\" href=\"/bad.html\">"
            + "<div class=\"ftop-item__meta\">~ <span>??</span></div>"
            + "<div class=\"animseri\"><span>серия</span></div>"
            + "</a>"
            + "</div>"
            + "<div id=\"content-2\">"
            + "<a class=\"ftop-item\" href=\"/next.html\">"
            + "<div class=\"ftop-item__title\">Вторниковое</div>"
            + "<div class=\"animseri\"><span>186</span>серия</div>"
            + "</a></div>";

    @Test
    public void parsesTitleTimeEpisodeAndDay() {
        List<ScheduleParser.Anime> items = ScheduleParser.parse(HTML);
        assertEquals(4, items.size());

        ScheduleParser.Anime first = items.get(0);
        assertEquals("/5768-psajren.html", first.href);
        assertEquals("Псайрен", first.title);
        assertEquals("20:00", first.time);
        assertEquals(11, first.episode);
        assertEquals("Понедельник", first.day);
    }

    @Test
    public void parsesAbsoluteHrefAndMissingFields() {
        List<ScheduleParser.Anime> items = ScheduleParser.parse(HTML);
        assertEquals("https://amd.online/5840-zamok.html", items.get(1).url("https://amd.online/raspisanie.html"));
        assertEquals("Замок владыки демонов", items.get(1).title);
        assertEquals("Понедельник", items.get(1).day);

        assertEquals("?", items.get(2).title);
        assertEquals(0, items.get(2).episode);
        assertEquals("Вторник", items.get(3).day);
        assertEquals(186, items.get(3).episode);
    }

    @Test
    public void resolvesRelativeUrlsAgainstBase() {
        ScheduleParser.Anime a = new ScheduleParser.Anime();
        assertEquals("https://amd.online/raspisanie.html", a.url("https://amd.online/raspisanie.html"));

        a.href = "/5768-psajren.html";
        assertEquals("https://amd.online/5768-psajren.html", a.url("https://amd.online/raspisanie.html/"));
        assertEquals("https://amd.online/5768-psajren.html", a.url("https://amd.online/raspisanie.html"));

        a.href = "https://animedia.online/x.html";
        assertEquals("https://animedia.online/x.html", a.url("https://amd.online/raspisanie.html"));
    }

    @Test
    public void emptyOrBrokenHtmlGivesEmptyList() {
        assertTrue(ScheduleParser.parse("").isEmpty());
        assertTrue(ScheduleParser.parse("<html><body>no schedule</body></html>").isEmpty());
    }
}
