package com.example.amdclient;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.ArrayList;
import java.util.List;

/** Разбор страницы /raspisanie.html. Селекторы вынесены сюда, чтобы править быстро. */
public final class ScheduleParser {
    public static final class Anime {
        public String href;
        public String title;
        public String time;
        public String day;
        public int episode;

        public String url(String base) {
            if (href == null) return base;
            if (href.startsWith("http")) return href;
            // Относительные ссылки на сайте отсчитываются от корня домена, а не от /raspisanie.html.
            try {
                java.net.URI u = new java.net.URI(base);
                String origin = u.getScheme() + "://" + u.getAuthority();
                return origin + (href.startsWith("/") ? href : "/" + href);
            } catch (Exception ignored) {
                return base.replaceAll("/+$", "") + (href.startsWith("/") ? href : "/" + href);
            }
        }
    }

    private static final String[] DAYS = {
            "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    };

    public static List<Anime> parse(String html) {
        List<Anime> out = new ArrayList<>();
        Document doc = Jsoup.parse(html);
        Elements links = doc.select("a.ftop-item");
        for (Element a : links) {
            Anime x = new Anime();
            x.href = a.attr("href");
            Element t = a.selectFirst(".ftop-item__title");
            x.title = t == null ? "?" : t.text().trim();
            Element m = a.selectFirst(".ftop-item__meta span");
            x.time = m == null ? "" : m.text().trim();
            Element e = a.selectFirst(".animseri span");
            try {
                x.episode = e == null ? 0 : Integer.parseInt(e.text().trim().replaceAll("\\D", ""));
            } catch (Exception ignored) {
                x.episode = 0;
            }
            Element dayBox = a.closest("div[id^=content-]");
            x.day = "";
            if (dayBox != null) {
                String id = dayBox.id();
                try {
                    int i = Integer.parseInt(id.replace("content-", "")) - 1;
                    if (i >= 0 && i < DAYS.length) x.day = DAYS[i];
                } catch (Exception ignored) {
                }
            }
            out.add(x);
        }
        return out;
    }
}
