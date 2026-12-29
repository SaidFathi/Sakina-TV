package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Public publisher RSS headlines for the personal screensaver. Headlines link to their publisher. */
final class NewsHeadlines {
    private static final String PREFS = "dream_news";
    private static final long REFRESH_MS = 2 * 60 * 60_000L;
    private static final long MAX_AGE_MS = 36 * 60 * 60_000L;
    private static final String[][] FEEDS = {
            {"BBC عربي", "https://feeds.bbci.co.uk/arabic/rss.xml"},
            {"BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"},
            {"Al Jazeera English", "https://www.aljazeera.com/xml/rss/all.xml"}
    };
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static final class Item {
        final String source, title, url;
        Item(String source, String title, String url) {
            this.source = source; this.title = title; this.url = url;
        }
    }

    private NewsHeadlines() {}

    static void refresh(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - prefs.getLong("last_attempt", 0) < REFRESH_MS) {
            if (done != null) done.run();
            return;
        }
        IO.execute(() -> {
            JSONArray all = new JSONArray();
            int success = 0;
            for (String[] feed : FEEDS) {
                try {
                    for (Item item : fetch(feed[0], feed[1])) {
                        JSONObject json = new JSONObject();
                        json.put("source", item.source);
                        json.put("title", item.title);
                        json.put("url", item.url);
                        all.put(json);
                    }
                    success++;
                } catch (Exception e) {
                    Log.w("TvHomeNews", "RSS unavailable: " + feed[0], e);
                }
            }
            SharedPreferences.Editor edit = prefs.edit().putLong("last_attempt", System.currentTimeMillis());
            if (success > 0) edit.putString("items", all.toString())
                    .putLong("last_success", System.currentTimeMillis());
            edit.apply();
            if (done != null) new Handler(Looper.getMainLooper()).post(done);
        });
    }

    private static List<Item> fetch(String source, String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
        connection.setRequestProperty("User-Agent", "CleanYourTV-PersonalDream/1.0");
        try {
            if (connection.getResponseCode() != 200) throw new IllegalStateException("HTTP " + connection.getResponseCode());
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new BufferedInputStream(connection.getInputStream()), "UTF-8");
            List<Item> items = new ArrayList<>();
            boolean inItem = false;
            String title = "", link = "";
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && items.size() < 3) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("item".equals(name)) { inItem = true; title = ""; link = ""; }
                    else if (inItem && "title".equals(name)) title = parser.nextText().trim();
                    else if (inItem && "link".equals(name)) link = parser.nextText().trim();
                } else if (event == XmlPullParser.END_TAG && "item".equals(parser.getName())) {
                    inItem = false;
                    if (!title.isEmpty() && link.startsWith("https://"))
                        items.add(new Item(source, title, link));
                }
            }
            return items;
        } finally { connection.disconnect(); }
    }

    static List<Item> current(Context context) {
        List<Item> items = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - prefs.getLong("last_success", 0) > MAX_AGE_MS) return items;
        try {
            JSONArray stored = new JSONArray(prefs.getString("items", "[]"));
            for (int i = 0; i < stored.length(); i++) {
                JSONObject item = stored.getJSONObject(i);
                items.add(new Item(item.getString("source"), item.getString("title"), item.getString("url")));
            }
        } catch (Exception e) { Log.w("TvHomeNews", "Bad cached RSS", e); }
        return items;
    }
}
