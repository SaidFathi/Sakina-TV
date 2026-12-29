package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.chrono.HijrahChronology;
import java.time.chrono.HijrahDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** Personal Arabic screensaver. Network and bitmap work stay off the UI thread. */
final class IslamicDreamScene {
    private static final long IMAGE_MS = 3 * 60_000L;
    private static final String[] MONTHS = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى",
            "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
    private static final String[][] QUOTES = {
            {"أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ", "الرعد ١٣:٢٨"},
            {"فَإِنَّ مَعَ الْعُسْرِ يُسْرًا", "الشرح ٩٤:٥"},
            {"فَاذْكُرُونِي أَذْكُرْكُمْ", "البقرة ٢:١٥٢"},
            {"إِنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ", "صحيح البخاري ١"},
            {"الدِّينُ النَّصِيحَةُ", "صحيح مسلم ٥٥أ"}
    };
    private static final Locale AR = new Locale("ar", "EG");

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FrameLayout root;
    private final ImageView image;
    private final LinearLayout side;
    private final LinearLayout footer;
    private final TextView clock, date, hijri, ramadan, quote, quoteSource, prayer, times, sports, news;
    private final List<File> pictures;
    private Bitmap shown;
    private int generation, imageIndex = -1, tickNumber;
    private long lastImage;
    private boolean running;

    static boolean enabled(Context context) {
        File dir = Config.dir(context);
        if (dir == null) return false;
        try {
            File config = new File(dir, Config.FILE_NAME);
            return new JSONObject(new String(Files.readAllBytes(config.toPath()), StandardCharsets.UTF_8))
                    .optBoolean("islamic_screensaver", false);
        } catch (Exception e) { return false; }
    }

    IslamicDreamScene(Context context) {
        this.context = context;
        File dir = Config.dir(context);
        pictures = WallpaperRotation.images(dir == null ? null : new File(dir, "screensaver"));
        root = new FrameLayout(context);
        root.setBackgroundColor(Color.rgb(2, 15, 20));
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));

        View shade = new View(context);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x33000910, 0x55000910, 0xB8001018}));
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        side = new LinearLayout(context);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.RIGHT);
        side.setPadding(dp(18), dp(14), dp(18), dp(16));
        side.setBackground(panel(0xB5001921));
        FrameLayout.LayoutParams sideParams = new FrameLayout.LayoutParams(dp(440), -2, Gravity.TOP | Gravity.RIGHT);
        sideParams.setMargins(0, dp(22), dp(22), 0);
        root.addView(side, sideParams);

        clock = label(62, 0xFFFFE7AF, Gravity.RIGHT);
        date = label(17, Color.WHITE, Gravity.RIGHT);
        hijri = label(20, 0xFFFFE7AF, Gravity.RIGHT);
        ramadan = label(18, 0xFFE9F6F3, Gravity.RIGHT);
        quote = label(25, Color.WHITE, Gravity.RIGHT);
        quoteSource = label(15, 0xFFFFD991, Gravity.RIGHT);
        side.addView(clock);
        side.addView(date);
        side.addView(hijri);
        side.addView(ramadan);
        View divider = new View(context);
        divider.setBackgroundColor(0x77D6B86A);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.setMargins(0, dp(12), 0, dp(10));
        side.addView(divider, dividerParams);
        side.addView(quote);
        side.addView(quoteSource);

        footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(20), dp(10), dp(20), dp(11));
        footer.setBackground(panel(0xCB00161C));
        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        footerParams.setMargins(dp(20), 0, dp(20), dp(20));
        root.addView(footer, footerParams);
        prayer = label(21, 0xFFFFDE9B, Gravity.RIGHT);
        times = label(15, Color.WHITE, Gravity.RIGHT);
        sports = label(17, 0xFFE7F4EF, Gravity.RIGHT);
        news = label(16, Color.WHITE, Gravity.RIGHT);
        sports.setSingleLine(true);
        news.setSingleLine(true);
        footer.addView(prayer);
        footer.addView(times);
        footer.addView(sports);
        footer.addView(news);
    }

    View view() { return root; }

    void start() {
        if (running) return;
        running = true;
        update();
        nextImage();
        PrayerSchedule.refresh(context, this::update);
        SportsSchedule.refresh(context, this::update);
        NewsHeadlines.refresh(context, this::update);
        handler.postDelayed(tick, 20_000L);
    }

    void stop() {
        running = false;
        generation++;
        handler.removeCallbacksAndMessages(null);
        image.setImageDrawable(null);
        if (shown != null) { shown.recycle(); shown = null; }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            tickNumber++;
            if (System.currentTimeMillis() - lastImage >= IMAGE_MS) nextImage();
            if (tickNumber % 360 == 0) {
                PrayerSchedule.refresh(context, IslamicDreamScene.this::update);
                SportsSchedule.refresh(context, IslamicDreamScene.this::update);
                NewsHeadlines.refresh(context, IslamicDreamScene.this::update);
            }
            // Small drift and rotating photos keep fixed bright content from staying on the same pixels.
            side.setTranslationX(dp((tickNumber % 3) - 1) * 4f);
            footer.setTranslationY(dp((tickNumber % 3) - 1) * 2f);
            update();
            handler.postDelayed(this, 20_000L);
        }
    };

    private void update() {
        if (!running) return;
        ZonedDateTime now = ZonedDateTime.now(PrayerSchedule.ZONE);
        clock.setText(DateTimeFormatter.ofPattern("HH:mm", AR).format(now));
        date.setText(DateTimeFormatter.ofPattern("EEEE، d MMMM uuuu", AR).format(now));
        updateHijri(now.toLocalDate());
        int quoteIndex = (tickNumber / 2) % QUOTES.length;
        String[] entry = QUOTES[quoteIndex];
        quote.setText("« " + entry[0] + " »");
        quoteSource.setText(entry[1]);

        PrayerSchedule.Prayer next = PrayerSchedule.next(context);
        if (next == null) prayer.setText("الدوحة · مواقيت الصلاة قيد التحديث");
        else {
            long remaining = Math.max(0, (next.at - System.currentTimeMillis() + 59_999L) / 60_000L);
            prayer.setText("الصلاة التالية: " + next.name + " بعد "
                    + String.format(AR, "%02d:%02d", remaining / 60, remaining % 60));
        }
        times.setText("الدوحة  ·  " + PrayerSchedule.todaySummary(context));

        List<SportsSchedule.Game> games = SportsSchedule.underway(context);
        if (!games.isEmpty()) sports.setText("⚽ حسب الموعد الآن · " + games.get(0).league + " · " + games.get(0).title());
        else {
            games = SportsSchedule.upcoming(context);
            if (games.isEmpty()) sports.setText("⚽ لا مباريات قريبة في المواعيد المتاحة · مصر / إنجلترا / قطر");
            else {
                SportsSchedule.Game game = games.get(0);
                String start = DateTimeFormatter.ofPattern("d MMM HH:mm", AR).withZone(PrayerSchedule.ZONE)
                        .format(java.time.Instant.ofEpochMilli(game.kickoff));
                sports.setText("⚽ المباراة القادمة حسب الموعد " + start + " · " + game.league + " · " + game.title());
            }
        }

        List<NewsHeadlines.Item> headlines = NewsHeadlines.current(context);
        if (headlines.isEmpty()) news.setText("الأخبار · تعذّر جلب عناوين حديثة من المصادر الآن");
        else {
            NewsHeadlines.Item headline = headlines.get(tickNumber % headlines.size());
            news.setText("الأخبار · " + headline.source + " · " + headline.title);
        }
    }

    private void updateHijri(LocalDate today) {
        try {
            HijrahDate date = HijrahDate.from(today);
            int day = date.get(ChronoField.DAY_OF_MONTH);
            int month = date.get(ChronoField.MONTH_OF_YEAR);
            int year = date.get(ChronoField.YEAR);
            hijri.setText(String.format(AR, "%d %s %d هـ · تقريبي", day, MONTHS[month - 1], year));
            if (month == 9) ramadan.setText("رمضان المبارك");
            else {
                int targetYear = month > 9 ? year + 1 : year;
                LocalDate first = LocalDate.from(HijrahChronology.INSTANCE.date(targetYear, 9, 1));
                long days = ChronoUnit.DAYS.between(today, first);
                ramadan.setText(String.format(AR, "متبقٍ على رمضان نحو %d يومًا · بحسب التقويم", days));
            }
        } catch (Exception e) {
            hijri.setText("التاريخ الهجري غير متاح");
            ramadan.setText("");
        }
    }

    private void nextImage() {
        lastImage = System.currentTimeMillis();
        if (pictures.isEmpty()) return;
        imageIndex = (imageIndex + 1) % pictures.size();
        File file = pictures.get(imageIndex);
        int expectedGeneration = ++generation;
        new Thread(() -> {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            options.inSampleSize = 1;
            Bitmap bitmap = null;
            try { bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options); }
            catch (OutOfMemoryError ignored) { }
            Bitmap decoded = bitmap;
            handler.post(() -> {
                if (!running || expectedGeneration != generation) {
                    if (decoded != null) decoded.recycle();
                    return;
                }
                if (decoded == null) return;
                Bitmap old = shown;
                image.setImageBitmap(decoded);
                shown = decoded;
                if (old != null) old.recycle();
            });
        }, "islamic-dream-image").start();
    }

    private int dp(int n) { return Math.round(n * context.getResources().getDisplayMetrics().density); }

    private TextView label(int sp, int color, int gravity) {
        TextView view = new TextView(context);
        view.setTextColor(color);
        view.setTextSize(sp);
        view.setGravity(gravity);
        view.setTextDirection(View.TEXT_DIRECTION_RTL);
        view.setMaxLines(2);
        return view;
    }

    private static GradientDrawable panel(int fill) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(22f);
        background.setStroke(1, 0x779CCFB9);
        return background;
    }
}
