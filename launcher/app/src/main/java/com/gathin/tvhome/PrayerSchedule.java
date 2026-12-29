package com.gathin.tvhome;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Doha prayer times. Only the city/date/method go to Aladhan; no device location is requested. */
final class PrayerSchedule {
    private static final String TAG = "TvHomePrayer";
    private static final String PREFS = "doha_prayer_times";
    static final ZoneId ZONE = ZoneId.of("Asia/Qatar");
    static final String[] KEYS = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    static final String[] ARABIC = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static final class Prayer {
        final String name;
        final long at;
        Prayer(String name, long at) { this.name = name; this.at = at; }
    }

    private PrayerSchedule() {}

    static void refresh(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            LocalDate today = LocalDate.now(ZONE);
            for (int offset = 0; offset <= 1; offset++) {
                LocalDate date = today.plusDays(offset);
                String key = date.toString();
                SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                if (p.contains(key)) continue;
                try {
                    JSONObject times = fetch(date);
                    p.edit().putString(key, times.toString()).apply();
                } catch (Exception e) {
                    Log.w(TAG, "Could not refresh " + key, e);
                }
            }
            scheduleNext(app);
            if (done != null) new Handler(Looper.getMainLooper()).post(done);
        });
    }

    private static JSONObject fetch(LocalDate date) throws Exception {
        String day = date.format(DateTimeFormatter.ofPattern("dd-MM-uuuu"));
        URL url = new URL("https://api.aladhan.com/v1/timingsByCity/" + day
                + "?city=Doha&country=Qatar&method=10&school=0&timezonestring=Asia%2FQatar");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP " + c.getResponseCode());
            StringBuilder body = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null && body.length() < 100_000) body.append(line);
            }
            JSONObject timings = new JSONObject(body.toString()).getJSONObject("data").getJSONObject("timings");
            JSONObject out = new JSONObject();
            for (String key : KEYS) out.put(key, timings.getString(key).substring(0, 5));
            return out;
        } finally {
            c.disconnect();
        }
    }

    static Prayer next(Context context) {
        LocalDate today = LocalDate.now(ZONE);
        long now = System.currentTimeMillis();
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (int offset = 0; offset <= 1; offset++) {
            LocalDate day = today.plusDays(offset);
            String saved = p.getString(day.toString(), null);
            if (saved == null) continue;
            try {
                JSONObject timings = new JSONObject(saved);
                for (int i = 0; i < KEYS.length; i++) {
                    LocalTime time = LocalTime.parse(timings.getString(KEYS[i]));
                    long at = ZonedDateTime.of(day, time, ZONE).toInstant().toEpochMilli();
                    if (at > now) return new Prayer(ARABIC[i], at);
                }
            } catch (Exception e) {
                Log.w(TAG, "Bad cached times for " + day, e);
            }
        }
        return null;
    }

    static String todaySummary(Context context) {
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(LocalDate.now(ZONE).toString(), null);
        if (saved == null) return "المواقيت قيد التحديث";
        try {
            JSONObject times = new JSONObject(saved);
            StringBuilder summary = new StringBuilder();
            for (int i = 0; i < KEYS.length; i++) {
                if (i > 0) summary.append("   ·   ");
                summary.append(ARABIC[i]).append(' ').append(times.getString(KEYS[i]));
            }
            return summary.toString();
        } catch (Exception e) { return "المواقيت غير متاحة"; }
    }

    static void scheduleNext(Context context) {
        Prayer prayer = next(context);
        if (prayer == null) return;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        Intent intent = new Intent(context, PrayerAlertReceiver.class)
                .setAction(PrayerAlertReceiver.ACTION_ALERT)
                .putExtra("name", prayer.name)
                .putExtra("at", prayer.at);
        PendingIntent pending = PendingIntent.getBroadcast(context, 410, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms())
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prayer.at, pending);
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prayer.at, pending);
        } catch (SecurityException e) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prayer.at, pending);
        }
    }
}
