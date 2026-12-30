package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Four optional TV Home cards: channels, sourced quotations, scheduled games and prayer. */
final class HomeWidgets {
    private static final String PREFS = "home_widget_choices";
    // BrowseHere opens the broadcaster's web page but cannot play its web player on this TCL.
    static final String DEFAULT_URL = "https://live.kwikmotion.com/alaraby1live/alaraby_abr/playlist.m3u8";
    private static final String[][] QUOTES = {
            {"ألا بذكر الله تطمئن القلوب", "الرعد ٢٨"},
            {"فإن مع العسر يسرا", "الشرح ٥"},
            {"فاذكروني أذكركم", "البقرة ١٥٢"},
            {"إنما الأعمال بالنيات", "صحيح البخاري ١"},
            {"الدين النصيحة", "صحيح مسلم ٥٥أ"},
            {"وَقُل رَبِّ زِدْنِي عِلْمًا","طه ١١٤"},
            {"الصبر مفتاح الفرج", "حكمة مأثورة"},
            {"خير الكلام ما قل ودل", "حكمة مأثورة"}
    };

    private final Activity activity;
    private final SharedPreferences choices;
    private final LinearLayout panel;
    private final Card channel, quote, sports, prayer;
    private int manualQuote;
    private final boolean wide;
    private android.media.MediaPlayer player;
    private int reader=-1;
    private int chapter;
    private int sequence;
    private android.widget.ImageView homeBadge,awayBadge;
    private String shown="";
    private static final java.util.concurrent.ExecutorService LOGOS=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,android.graphics.Bitmap> badges=new android.util.LruCache<>(12);
    private android.app.Dialog liveScreen;
    void onPause(){if(liveScreen!=null)liveScreen.dismiss();stop();}
    private void stop(){
        if(player!=null){player.release();player=null;}
        reader=-1;updateQuotes();
    }
    private void radio(){
        String[] rows=new String[QuranRadio.size()+2];
        rows[0]="إيقاف الإذاعة";rows[1]="النص التالي";
        for(int k=0;k<QuranRadio.size();k++)rows[k+2]=(reader==k?"▶  ":"")+QuranRadio.name(k);
        int initial=reader<0?Math.min(QuranRadio.size()-1,Math.max(0,choices.getInt("lastReader",0))):reader;
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("إذاعة القرآن الكريم · اختر القارئ")
            .setItems(rows,(d,n)->{
                if(n==1){manualQuote++;updateQuotes();return;}
                stop();if(n==0)return;
                reader=n-2;
                choices.edit().putInt("lastReader",reader).apply();
                tune(0);
            }).setNegativeButton("رجوع",null).create();
        dialog.show();dialog.getListView().setSelection(initial+2);
    }
    private void radioError(){
        if(chapter==0){tune(1);return;}
        stop();Toast.makeText(activity,"تعذّر تشغيل التلاوة، جرّب قارئًا آخر",Toast.LENGTH_LONG).show();
    }
    private void tune(int surah){
        if(reader<0)return;
        if(player!=null){player.release();player=null;}
        chapter=surah;
        try{
            android.media.MediaPlayer mp=new android.media.MediaPlayer();player=mp;
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setOnPreparedListener(m->{if(m==player){m.start();updateQuotes();}});
            mp.setOnErrorListener((m,a,b)->{if(m==player)radioError();return true;});
            mp.setOnCompletionListener(m->{if(m==player)tune(surah%114+1);});
            mp.setDataSource(QuranRadio.url(reader,surah));
            mp.prepareAsync();
            quote.foot.setText(surah==0?"جارٍ الاتصال بالإذاعة…":"جارٍ تشغيل التلاوة…");
            if(surah==0)quote.foot.postDelayed(()->{
                if(player!=mp)return;
                try{if(!mp.isPlaying())radioError();}catch(IllegalStateException e){radioError();}
            },8500);
        }catch(Exception e){radioError();}
    }
    void playCinema(String id){
        updateChannel();
        JSONObject c=Cinamana.get(id);
        if(c==null){Cinamana.directory(activity,0);return;}
        stop();
        if(c.optBoolean("relay")){
            Cinamana.recent(activity,id);Cinamana.browse(activity,Cinamana.url(id));return;
        }
        play(c.optString("url"),id);
    }
    private void play(String address){play(address,"");}
    private void play(String address,String id){
        if(liveScreen!=null)liveScreen.dismiss();
        android.app.Dialog screen=new android.app.Dialog(activity,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        android.widget.VideoView video=new android.widget.VideoView(activity);
        FrameLayout frame=new FrameLayout(activity);frame.setBackgroundColor(Color.BLACK);
        frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        screen.setContentView(frame);
        liveScreen=screen;
        screen.setOnDismissListener(d->{video.stopPlayback();if(liveScreen==screen)liveScreen=null;});
        Runnable fallback=()->{
            if(!screen.isShowing())return;
            screen.dismiss();
            if(id.isEmpty())Toast.makeText(activity,"تعذر تشغيل البث الآن",1).show();
            else new AlertDialog.Builder(activity).setTitle("تعذّر البث المباشر")
                .setPositiveButton("جرّب سينمانا",(d,n)->Cinamana.browse(activity,Cinamana.url(id)))
                .setNegativeButton("رجوع",null).show();
        };
        video.setOnErrorListener((mp,w,x)->{fallback.run();return true;});
        video.setOnInfoListener((mp,what,extra)->{
            if(what==android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !id.isEmpty() && screen.isShowing())Cinamana.recent(activity,id);
            return false;
        });
        video.postDelayed(()->{if(screen.isShowing()&&!video.isPlaying())fallback.run();},25000);
        screen.setOnKeyListener((d,k,e)->{
            if(e.getAction()!=android.view.KeyEvent.ACTION_DOWN||id.isEmpty())return false;
            if(k==android.view.KeyEvent.KEYCODE_DPAD_CENTER || k==android.view.KeyEvent.KEYCODE_ENTER){
                screen.dismiss();Cinamana.directory(activity,0);return true;
            }
            if(k==android.view.KeyEvent.KEYCODE_CHANNEL_UP||k==android.view.KeyEvent.KEYCODE_CHANNEL_DOWN){
                screen.dismiss();Cinamana.change(activity,id,k==android.view.KeyEvent.KEYCODE_CHANNEL_UP?1:-1);return true;
            }
            return false;
        });
        stop();screen.show();video.setVideoURI(Uri.parse(address));video.start();
    }


    static boolean isEnabled(Context context) {
        File root = context.getExternalFilesDir(null);
        if (root == null) return false;
        File file = new File(root, "config.json");
        if (!file.isFile()) return false;
        try {
            return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                    .optBoolean("home_widgets", false);
        } catch (Exception e) {
            Log.w("TvHomeWidgets", "Could not read theme switch", e);
            return false;
        }
    }

    HomeWidgets(Activity activity, FrameLayout root, boolean showcase) {
        this.activity = activity;
        wide=showcase;
        this.choices = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        panel = new LinearLayout(activity);
        panel.setOrientation(showcase ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        FrameLayout.LayoutParams placement = new FrameLayout.LayoutParams(
                showcase ? activity.getResources().getDisplayMetrics().widthPixels - dp(32)
                        : Math.min(dp(460), activity.getResources().getDisplayMetrics().widthPixels / 2),
                dp(showcase ? 92 : 136), Gravity.TOP | Gravity.LEFT);
        placement.leftMargin = dp(showcase?16:56);
        placement.topMargin = dp(showcase ? 284 : 140);
        if(showcase){
            View base=new View(activity);base.setBackgroundColor(SakinaArt.INK);root.addView(base,new FrameLayout.LayoutParams(-1,-1));
        }
        root.addView(panel, placement);

        LinearLayout top = showcase ? panel : row();
        channel = addCard(top, "●  مباشر");
        quote = addCard(top, "إذاعة القرآن  ▶");
        LinearLayout bottom = showcase ? panel : row();
        sports = addCard(bottom, "أهم المباريات");
        prayer = addCard(bottom, "الصلاة القادمة");

        channel.view.setOnClickListener(v -> openChannel());
        channel.view.setOnLongClickListener(v -> { manageChannels(); return true; });
        quote.view.setOnClickListener(v -> radio());
        quote.view.setOnLongClickListener(v->{if(player!=null)stop();else{manualQuote++;updateQuotes();}return true;});
        sports.view.setOnClickListener(v -> showGames());
        prayer.view.setOnClickListener(v -> showPrayer());
        prayer.view.setOnLongClickListener(v -> { requestOverlayPermission(); return true; });
        update();
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(64));
        if (panel.getChildCount() > 0) params.topMargin = dp(8);
        panel.addView(row, params);
        return row;
    }

    private Card addCard(LinearLayout row, String title) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(10), dp(4), dp(10), dp(4));
        box.setFocusable(true);
        box.setClickable(true);
        box.setLongClickable(true);
        int idx=sequence++;
        box.setBackground(wide?new SakinaArt(activity,idx,false):cardBackground(false));
        box.setOnFocusChangeListener((view, focused) -> {
            box.setBackground(wide?new SakinaArt(activity,idx,focused):cardBackground(focused));
            box.setScaleX(focused ? 1.025f : 1f);
            box.setScaleY(focused ? 1.025f : 1f);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.leftMargin = dp(4);
        params.rightMargin = dp(4);
        row.addView(box, params);
        TextView head = text(title, 10, 0xFFE2B975);
        TextView body = text("", 16, Color.WHITE);
        TextView foot = text("", 9, 0xFFC5D0CF);
        body.setMaxLines(2);
        body.setEllipsize(TextUtils.TruncateAt.END);
        if(wide){
            head.setTextSize(13);head.setTypeface(null,1);head.setTextColor(idx==0?0xffffb5a0:0xffffe6b3);
            body.setTypeface(null,1);body.setTextSize(idx==0?25:idx==1?13:idx==2?12:21);
            foot.setTextSize(10);foot.setTextColor(Color.WHITE);
            for(TextView t:new TextView[]{head,body,foot}){
                t.setIncludeFontPadding(false);
                t.setShadowLayer(5,1,1,Color.BLACK);
                if(idx==0||idx==2)t.setGravity(Gravity.CENTER);
                else t.setPadding(dp(idx==1?70:64),0,0,0);
            }
            if(idx==1){body.setSingleLine(false);body.setMaxLines(2);}
        }
        box.addView(head);
        if(idx==2&&wide){
            LinearLayout mid=new LinearLayout(activity);mid.setGravity(Gravity.CENTER);
            awayBadge=new android.widget.ImageView(activity);homeBadge=new android.widget.ImageView(activity);
            mid.addView(awayBadge,new LinearLayout.LayoutParams(dp(32),dp(32)));
            body.setSingleLine(false);body.setMaxLines(2);
            mid.addView(body,new LinearLayout.LayoutParams(0,dp(40),1));
            mid.addView(homeBadge,new LinearLayout.LayoutParams(dp(32),dp(32)));
            box.addView(mid);
        }else box.addView(body);
        box.addView(foot);
        return new Card(box, body, foot);
    }

    private TextView text(String text, int sp, int color) {
        TextView v = new TextView(activity);
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(sp);
        v.setTextDirection(View.TEXT_DIRECTION_RTL);
        v.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    private GradientDrawable cardBackground(boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(focused ? 0xE31B4C4D : 0xD909232B);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(focused ? 2 : 1), focused ? 0xFFF0CC85 : 0x997CA198);
        return bg;
    }

    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    void onResume() {
        update();
        PrayerSchedule.refresh(activity, this::updatePrayer);
        SportsSchedule.refresh(activity, this::updateSports);
    }

    void onMinute() {
        updateChannel();
        Cinamana.refresh(activity,this::updateChannel);
        updateQuotes();
        updatePrayer();
        SportsSchedule.refresh(activity, this::updateSports);
    }

    private void update() {
        updateChannel();
        updateQuotes();
        updateSports();
        updatePrayer();
    }

    private static final class Card {
        final LinearLayout view;
        final TextView body, foot;
        Card(LinearLayout view, TextView body, TextView foot) {
            this.view = view; this.body = body; this.foot = foot;
        }
    }

    private JSONArray channels() {
        try {
            JSONArray saved = new JSONArray(choices.getString("channels", "[]"));
            if (saved.length() > 0) return saved;
        } catch (Exception ignored) {}
        JSONArray defaults = new JSONArray();
        JSONObject channel = new JSONObject();
        try { channel.put("name", "العربي أخبار"); channel.put("url", DEFAULT_URL); defaults.put(channel); }
        catch (Exception ignored) {}
        return defaults;
    }

    private JSONObject selectedChannel() {
        JSONObject c=Cinamana.get(choices.getString("cina",""));
        if(c!=null||CinemaDesk.kids())return c;
        JSONArray list = channels();
        int index = Math.max(0, Math.min(choices.getInt("selected", 0), list.length() - 1));
        return list.optJSONObject(index);
    }

    void updateChannel() {
        JSONObject item = selectedChannel();
        channel.body.setText(item != null ? item.optString("name", "العربي أخبار") : CinemaDesk.kids()?"قنوات الأطفال":"العربي أخبار");
        String now=item==null?"":Cinamana.now(choices.getString("cina",""),false);
        channel.foot.setText(now.isEmpty()?"اضغط للمشاهدة · مطوّل للإدارة":now);
    }

    private void openChannel() {
        String id=choices.getString("cina","");
        if(!id.isEmpty()){playCinema(id);return;}
        if(CinemaDesk.kids()){Cinamana.directory(activity,0);return;}
        JSONObject item = selectedChannel();
        String url = item != null ? item.optString("url", DEFAULT_URL) : DEFAULT_URL;
        if(Uri.parse(url).isAbsolute()&&CinaNames.page(url)!=null){Cinamana.browse(activity,url);return;}
        if(url.equals("https://www.youtube.com/c/AlarabyTv_News/live"))url=DEFAULT_URL;
        if(Uri.parse(url).getPath()!=null&&Uri.parse(url).getPath().endsWith(".m3u8")){play(url);return;}
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            view.setPackage("com.tcl.browser");
            activity.startActivity(view);
        } catch (ActivityNotFoundException e) {
            view.setPackage(null);
            try { activity.startActivity(view); }
            catch (ActivityNotFoundException missing) { Toast.makeText(activity, "لا يوجد متصفح لهذا الرابط", Toast.LENGTH_LONG).show(); }
        }
    }

    private void manageChannels() {
        JSONArray list = channels();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) names.add(list.optJSONObject(i).optString("name", "قناة"));
        names.add("＋ إضافة قناة");
        if(Cinamana.enabled())names.add("دليل سينمانا والمفضلة");
        if (list.length() > 1) names.add("حذف القناة المختارة");
        new AlertDialog.Builder(activity).setTitle("قنواتك المباشرة")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    if (which < list.length()) {
                        choices.edit().remove("cina").putInt("selected", which).apply();
                        updateChannel();
                    } else if (which == list.length()) addChannel();
                    else if(Cinamana.enabled()&&which==list.length()+1)Cinamana.menu(activity);
                    else {
                        JSONArray next = new JSONArray();
                        int selected = choices.getInt("selected", 0);
                        for (int i = 0; i < list.length(); i++) if (i != selected) next.put(list.optJSONObject(i));
                        choices.edit().remove("cina").putString("channels", next.toString()).putInt("selected", 0).apply();
                        updateChannel();
                    }
                }).setNegativeButton("إغلاق", null).show();
    }

    private void addChannel() {
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(22), dp(8), dp(22), 0);
        EditText name = new EditText(activity);
        name.setHint("اسم القناة");
        name.setSingleLine(true);
        EditText url = new EditText(activity);
        url.setHint("https://example.com/live");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setSingleLine(true);
        fields.addView(name);
        fields.addView(url);
        new AlertDialog.Builder(activity).setTitle("إضافة قناة مجانية")
                .setView(fields).setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", (dialog, which) -> {
                    String label = name.getText().toString().trim();
                    String address = url.getText().toString().trim();
                    Uri uri = Uri.parse(address);
                    if (label.isEmpty() || !"https".equalsIgnoreCase(uri.getScheme()) || TextUtils.isEmpty(uri.getHost())) {
                        Toast.makeText(activity, "أدخل اسماً ورابط HTTPS صحيحاً", Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        JSONArray list = channels();
                        JSONObject item = new JSONObject();
                        item.put("name", label);
                        item.put("url", address);
                        list.put(item);
                        choices.edit().remove("cina").putString("channels", list.toString()).putInt("selected", list.length() - 1).apply();
                        updateChannel();
                    } catch (Exception e) { Log.w("TvHomeWidgets", "Could not save channel", e); }
                }).show();
    }

    private void updateQuotes() {
        long hour = System.currentTimeMillis() / 60_000L;
        String[] item = QUOTES[(int) Math.floorMod(hour + manualQuote, QUOTES.length)];
        quote.body.setText(item[0]);
        quote.foot.setText(reader>=0?"◀  "+QuranRadio.name(reader)+(chapter>0?" · سورة "+chapter:""):item[1]);
    }

    void reloadSports(){
        updateSports();
        SportsSchedule.resolvePlayers(activity,()->{if(!activity.isDestroyed())updateSports();});
    }
    private void updateSports() {
        List<SportsSchedule.Game> current = SportsSchedule.underway(activity);
        String when = "الآن";
        
        if (current.isEmpty()) { current = SportsSchedule.upcoming(activity); when = "القادمة"; }
        if (current.isEmpty()) { current = SportsSchedule.recent(activity); when = "خلال ٢٤ ساعة"; }
        if (current.isEmpty()) {
            if(wide){shown="";badge(homeBadge,"");badge(awayBadge,"");}
            sports.body.setText(SportsSchedule.hasData(activity) ? "لا مباريات مهمة في الفترة القريبة" : "المواعيد غير متاحة الآن");
            sports.foot.setText("اضغط للتفاصيل · حسب الموعد");
            return;
        }
        SportsSchedule.Game game = current.get((int) Math.floorMod(System.currentTimeMillis() / 60_000L, Math.min(2, current.size())));
        sports.body.setText((game.follow.isEmpty()?"":"★ ")+game.title());
        if(wide&&!shown.equals(game.url)){
            shown=game.url;
            badge(homeBadge,game.homeLogo);badge(awayBadge,game.awayLogo);
        }
        String time = DateTimeFormatter.ofPattern("EEE HH:mm", new Locale("ar", "EG"))
                .withZone(ZoneId.of("Asia/Qatar")).format(Instant.ofEpochMilli(game.kickoff));
        long minutes=(game.kickoff-System.currentTimeMillis()+59999)/60000;
        sports.foot.setText((minutes>0&&minutes<1440?"بعد "+String.format(new Locale("ar","EG"),"%d:%02d",minutes/60,minutes%60):when)+"  ·  "+time);
    }

    private void badge(android.widget.ImageView view,String url){
        view.setImageDrawable(null);view.setTag(url);
        view.setVisibility(url.isEmpty()?View.GONE:View.VISIBLE);
        if(url.isEmpty())return;
        android.graphics.Bitmap cached=badges.get(url);
        if(cached!=null){view.setImageBitmap(cached);return;}
        LOGOS.execute(()->{
            try{
                byte[] data=EntertainmentFeed.readBytes(url,450000);
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                opts.inSampleSize=2;
                android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeByteArray(data,0,data.length,opts);
                if(image!=null){badges.put(url,image);view.post(()->{if(url.equals(view.getTag()))view.setImageBitmap(image);});}
            }catch(Exception ignored){}
        });
    }

    void showGames() {
        List<SportsSchedule.Game> current = new ArrayList<>(SportsSchedule.underway(activity));
        current.addAll(SportsSchedule.upcoming(activity));
        current.addAll(SportsSchedule.recent(activity));
        if (current.isEmpty()) {
            new AlertDialog.Builder(activity).setTitle("كل المباريات المهمة")
                    .setMessage("لا توجد مباريات في البيانات المتاحة الآن. قد تتأخر مواعيد المزودين.")
                    .setPositiveButton("حسناً", null).show();
            return;
        }
        String[] labels = new String[current.size()];
        for (int i = 0; i < labels.length; i++) {
            SportsSchedule.Game game = current.get(i);
            String time = DateTimeFormatter.ofPattern("EEE HH:mm", new Locale("ar", "EG"))
                    .withZone(ZoneId.of("Asia/Qatar")).format(Instant.ofEpochMilli(game.kickoff));
            labels[i] = (game.follow.isEmpty()?"":"★ "+game.follow+" · ")+time + " · " + game.league + " · " + game.title();
        }
        new AlertDialog.Builder(activity).setTitle("كل المباريات المهمة · حسب الموعد")
                .setItems(labels, (dialog, which) -> MatchReminder.options(activity,current.get(which)))
                .setNegativeButton("إغلاق", null).show();
    }

    private void updatePrayer() {
        PrayerSchedule.Prayer next = PrayerSchedule.next(activity);
        if (next == null) {
            prayer.body.setText("جارٍ جلب المواقيت…");
            prayer.foot.setText("طريقة قطر · Aladhan");
            return;
        }
        long remaining = Math.max(0, (next.at - System.currentTimeMillis() + 59_999L) / 60_000L);
        long hours = remaining / 60, minutes = remaining % 60;
        prayer.body.setText(next.name);
        prayer.foot.setText(String.format(new Locale("ar","EG"),"بعد %d:%02d  ·  الدوحة",hours,minutes));
    }

    private void showPrayer() {
        PrayerSchedule.Prayer next = PrayerSchedule.next(activity);
        String message = next == null ? "جاري جلب المواقيت من Aladhan. تحقق من اتصال الإنترنت."
                : "وقت " + next.name + " في " + DateTimeFormatter.ofPattern("HH:mm", new Locale("ar", "EG"))
                .withZone(ZoneId.of("Asia/Qatar")).format(Instant.ofEpochMilli(next.at))
                + ". التوقيت وفق طريقة قطر للدوحة. يظهر التنبيه في منتصف الشاشة لمدة ١٠ ثوانٍ إذا مُنح إذن الظهور فوق التطبيقات.";
        new AlertDialog.Builder(activity).setTitle("الصلاة التالية")
                .setMessage(PrayerSchedule.todaySummary(activity)+"\n\n"+message).setPositiveButton("إذن الظهور", (dialog, which) -> requestOverlayPermission())
                .setNeutralButton("تجربة التنبيه", (dialog, which) -> {
                    Intent preview = new Intent(activity, PrayerAlertService.class).putExtra("name", next != null ? next.name : "الصلاة");
                    activity.startForegroundService(preview);
                })
                .setNegativeButton("إغلاق", null).show();
    }

    private void requestOverlayPermission() {
        if (Settings.canDrawOverlays(activity)) {
            Toast.makeText(activity, "إذن الظهور فوق التطبيقات مفعّل", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName())));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "افتح أذونات التطبيق وفعّل الظهور فوق التطبيقات", Toast.LENGTH_LONG).show();
        }
    }

    private void openUrl(String url) {
        try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException e) { Toast.makeText(activity, "لا يوجد متصفح لهذا الرابط", Toast.LENGTH_SHORT).show(); }
    }
}
