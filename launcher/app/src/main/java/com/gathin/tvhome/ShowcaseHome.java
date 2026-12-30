package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** The TV-specific one-row Home and rotating entertainment banner. */
final class ShowcaseHome {
    private static final String TAG = "TvHomeShowcase";
    private static final long ROTATE_MS = 45_000L;
    private static final int GOLD = 0xFFDEB66E;
    private final Activity activity;
    private final FrameLayout root;
    private final Runnable library;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final LinearLayout apps;
    private final TextView title, meta, summary, openButton, save, dots, remind, cinema, google;
    final TextView inputs;
    private final FeaturedLandscape landscape;
    private final LinearLayout buttons;
    private boolean online;
    private long pausedAt;
    private final TextView schedule,advisory;
    private final List<String> history=new ArrayList<>();
    private final SakinaInfo info;
    private final android.content.SharedPreferences prefs;
    private final List<EntertainmentFeed.Item> catalogue=new ArrayList<>();
    private int filter;
    private final LinearLayout tabs;
    private final FrameLayout hero;
    private final TextView[] categories=new TextView[6];
    private final List<EntertainmentFeed.Item> saved=new ArrayList<>();
    private AlertDialog phoneDialog;
    private final String[] names={"الرئيسية","الأفلام","المسلسلات","الأسرة","قائمتي","الدليل"};
    static boolean hidden(String pkg){return false;}
    private View allApps;
    private final List<EntertainmentFeed.Item> featured = new ArrayList<>();
    private EntertainmentFeed.Item selected;
    private int selectedIndex = -1;
    private int bannerNumber;

    private View firstApp;
    private boolean visible;
    private boolean focusPending;

    static boolean isEnabled(Activity activity) {
        File dir = activity.getExternalFilesDir(null);
        if (dir == null) return false;
        File file = new File(dir, "config.json");
        if (!file.isFile()) return false;
        try {
            return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                    .optBoolean("showcase_home", false);
        } catch (Exception e) { Log.w(TAG, "Could not read Home layout choice", e); return false; }
    }

    ShowcaseHome(Activity activity, FrameLayout root, Runnable library) {
        this.activity = activity;
        this.root = root;
        this.library = library;

        prefs=activity.getSharedPreferences("sakina",0);
        try {
            EntertainmentFeed.loadImages(activity);
            org.json.JSONArray recent=new org.json.JSONArray(prefs.getString("seenTitles","[]"));
            for(int i=0;i<recent.length();i++)history.add(recent.optString(i));
            org.json.JSONArray stored=new org.json.JSONArray(prefs.getString("saved","[]"));
            for(int i=0;i<stored.length();i++)saved.add(EntertainmentFeed.Item.from(stored.getJSONObject(i)));
        } catch(Exception ignored){}
        FrameLayout header=new FrameLayout(activity);
        header.setBackgroundColor(SakinaArt.INK);
        root.addView(header,at(0,0,960,46));
        TextView logo=label("سَكِينَة  TV  ۞",22,0xffffd791,true);
        header.addView(logo,at(786,0,150,46));
        tabs=new LinearLayout(activity);
        tabs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        tabs.setGravity(Gravity.CENTER);
        TextView recent=label("الأخيرة",12,GOLD,true);
        recent.setGravity(Gravity.CENTER);
        recent.setFocusable(true);
        recent.setSingleLine(true);
        recent.setContentDescription("التطبيقات الأخيرة");
        recent.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_recent_apps,0,0,0);
        recent.setCompoundDrawablePadding(dp(3));
        recent.setPadding(dp(6),0,dp(5),0);
        focusBorder(recent);
        recent.setOnClickListener(v->RecentApps.show(activity));
        header.addView(recent,at(322,5,73,36));
        header.addView(tabs,at(397,0,389,46));
        for(int n=5;n>=0;n--){
            int tab=n;
            TextView v=label(names[n],13,Color.WHITE,true);
            v.setGravity(Gravity.CENTER);
            v.setFocusable(true);
            v.setOnClickListener(view->select(tab));
            v.setOnFocusChangeListener((view,f)->paintTabs());
            categories[n]=v;
            tabs.addView(v,new LinearLayout.LayoutParams(0,dp(38),1));
        }
        android.widget.TextClock clock=new android.widget.TextClock(activity);
        clock.setFormat12Hour("h:mm a");clock.setFormat24Hour("h:mm a");clock.setTimeZone("Asia/Qatar");
        clock.setTextColor(Color.WHITE);clock.setTextSize(15);clock.setGravity(Gravity.CENTER);
        header.addView(clock,at(12,0,75,46));
        TextView weather=label("الدوحة",13,Color.WHITE,true);
        weather.setGravity(Gravity.CENTER);
        weather.setFocusable(true);focusBorder(weather);
        header.addView(weather,at(89,5,100,36));
        shortcut(header,193,R.drawable.ic_settings,"الإعدادات",()->activity.findViewById(R.id.btnSettings).performClick());
        shortcut(header,225,R.drawable.ic_sakina_phone,"التحكم من الهاتف",()->phoneDialog=PhonePanel.show(activity,()->{refreshApps();render();((MainActivity)activity).refreshChannel();}));

        shortcut(header,257,R.drawable.ic_wifi,"الشبكة",()->activity.findViewById(R.id.btnWifi).performClick());
        inputs=shortcut(header,289,R.drawable.ic_input,"المدخلات",()->activity.findViewById(R.id.btnInputs).performClick());
        hero=new FrameLayout(activity);
        root.addView(hero,at(0,46,960,238));
        landscape=new FeaturedLandscape(activity);
        hero.addView(landscape,at(0,0,960,238));
        schedule=label("✦  اختيار الليلة",11,GOLD,true);
        schedule.setSingleLine(true);schedule.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(schedule,at(689,6,245,28));
        advisory=label("",11,GOLD,true);
        advisory.setGravity(Gravity.CENTER);
        advisory.setSingleLine(true);
        advisory.setTextDirection(View.TEXT_DIRECTION_RTL);
        hero.addView(advisory,at(486,6,199,28));
        title=label("",34,Color.WHITE,true);
        title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setFocusable(true);title.setOnClickListener(v->details());
        title.setOnFocusChangeListener((v,f)->title.setTextColor(f?GOLD:Color.WHITE));
        hero.addView(title,at(487,33,447,63));
        meta=label("",13,0xfff6e6ce,false);
        meta.setSingleLine(true);meta.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(meta,at(487,95,447,27));
        summary=label("",13,Color.WHITE,false);
        summary.setIncludeFontPadding(false);
        summary.setMaxLines(2);summary.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(summary,at(493,121,441,47));
        buttons=new LinearLayout(activity);
        buttons.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        buttons.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        hero.addView(buttons,at(315,166,619,49));
        save=action("لاحقًا  ＋",false);
        save.setOnClickListener(v->toggleSaved());
        cinema=action("سينمانا",false);
        cinema.setOnClickListener(v->{
            if(selected==null)return;
            String id=Cinamana.direct(selected),vid=Cinamana.match(selected);
            if(!id.isEmpty())Cinamana.select(activity,id);
            else if(!vid.isEmpty())Cinamana.browse(activity,"?tv=1&watch="+vid);
            else Cinamana.browse(activity,"?tv=1&q="+Uri.encode(selected.title));
        });
        buttons.addView(cinema,actionPosition());
        buttons.addView(save,actionPosition());
        remind=action("ذكّرني",false);
        remind.setPadding(dp(10),dp(8),dp(10),dp(8));
        remind.setSingleLine(true);
        remind.setOnClickListener(v->{
            if(selected!=null && selected.start>0){
                TvReminder.toggle(activity,selected);
                updateBell();
            }
        });
        buttons.addView(remind,actionPosition());
        google=action("بحث في جوجل",false);
        google.setOnClickListener(v->search());
        buttons.addView(google,actionPosition());
        openButton=action("افتح المصدر",true);
        openButton.setOnClickListener(v->{if(selected!=null)open(selected.url);});
        buttons.addView(openButton,actionPosition());
        dots=label("",12,GOLD,true);
        dots.setGravity(Gravity.CENTER);
        dots.setFocusable(true);
        dots.setOnClickListener(v->showRandom());
        dots.setOnFocusChangeListener((v,f)->dots.setBackgroundColor(f?0x88000000:0));
        dots.setContentDescription("اقتراح آخر");
        hero.addView(dots,at(414,207,132,27));
        FrameLayout footer=new FrameLayout(activity);
        footer.setBackgroundColor(SakinaArt.INK);
        root.addView(footer,at(0,376,960,164));
        String[] rows={"سينمانا","★ المفضلة","يُعرض الآن","أكمل المشاهدة","الجديد","المباريات"};
        for(int k=0;k<rows.length;k++){
            if(k<5&&!Cinamana.enabled())continue;
            int pos=k;
            TextView b=label(rows[k],12,k==0?GOLD:Color.WHITE,true);b.setGravity(Gravity.CENTER);
            b.setFocusable(true);b.setSingleLine(true);b.setBackground(tileBackground(false));focusBorder(b);
            b.setOnClickListener(v->{
                if(pos==0)Cinamana.menu(activity);
                else if(pos==1)Cinamana.directory(activity,1);
                else if(pos==2)Cinamana.directory(activity,3);
                else if(pos==3)Cinamana.browse(activity,"?tv=1&section=resume");
                else if(pos==4)Cinamana.browse(activity,"?tv=1");
                else ((MainActivity)activity).cinemaGames();
            });
            footer.addView(b,at(20+(5-k)*101,2,96,29));
        }
        footer.addView(label("مؤخرًا ومقترحات",16,Color.WHITE,true),at(600,1,337,33));
        apps=new LinearLayout(activity);
        apps.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        apps.setClipChildren(false);
        footer.setClipChildren(false);
        footer.addView(apps,at(17,36,926,79));
        TextView ticker=label("",13,0xfff4f3ed,false);
        ticker.setSingleLine(true);ticker.setEllipsize(TextUtils.TruncateAt.END);
        ticker.setFocusable(true);focusBorder(ticker);
        footer.addView(ticker,at(22,126,809,32));
        footer.addView(label("الأخبار  ◈",15,GOLD,true),at(838,126,98,32));
        View rule=new View(activity);rule.setBackgroundColor(0x9aba9b62);
        footer.addView(rule,at(0,123,960,1));
        info=new SakinaInfo(activity,weather,ticker);

        select(0);refreshApps();
    }

    private FrameLayout.LayoutParams at(int x,int y,int w,int h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(w),dp(h),Gravity.TOP|Gravity.LEFT);
        p.leftMargin=dp(x);p.topMargin=dp(y);return p;
    }
    private TextView shortcut(FrameLayout header,int x,int icon,String text,Runnable click){
        TextView v=label("",15,Color.WHITE,false);
        v.setContentDescription(text);v.setGravity(Gravity.CENTER);
        if(icon!=0){android.graphics.drawable.Drawable d=activity.getDrawable(icon).mutate();
            d.setBounds(0,0,dp(17),dp(17));v.setCompoundDrawables(d,null,null,null);v.setPadding(dp(7),0,0,0);}
        v.setFocusable(true);focusBorder(v);v.setOnClickListener(a->click.run());
        header.addView(v,at(x,6,31,34));return v;
    }
    private void paintTabs(){
        for(int i=0;i<categories.length;i++){
            TextView t=categories[i];if(t==null)continue;
            t.setTextColor(t.isFocused()?SakinaArt.INK:(i==filter||i==5&&filter>5)?GOLD:Color.WHITE);
            t.setBackground(t.isFocused()?gradient(GOLD,0xffffe4b0,GOLD,0,8):null);
            t.setPaintFlags((i==filter||i==5&&filter>5)?t.getPaintFlags()|8:t.getPaintFlags()&~8);
        }
    }
    private void select(int tab){
        if(tab==5){
            new AlertDialog.Builder(activity).setTitle("السينما.كوم  ·  دليل العروض")
                .setItems(GuideSections.LABELS,(d,n)->{
                    if(n==GuideSections.LABELS.length-1)TvReminder.manage(activity,this::updateBell);
                    else select(GuideSections.ALL+n);
                }).show();
            return;
        }
        if(tab==3){
            try {activity.startActivity(new Intent().setClassName("io.github.saidfathi.sakina.lock","com.gathin.tvpinlock.SetupActivity").putExtra("family",true));}
            catch(Exception e){Toast.makeText(activity,"تعذر فتح إعدادات الأسرة",0).show();}
            return;
        }
        if(tab==4 && saved.stream().noneMatch(CinemaDesk::allowed)){Toast.makeText(activity,"احفظ عملًا بزر لاحقًا",0).show();return;}
        discardNext();filter=tab;fillFeatured();
        paintTabs();selectedIndex=-1;showRandom();
        if(tab==4) {
            List<EntertainmentFeed.Item> visibleSaved=new ArrayList<>(featured);
            String[] titles=new String[visibleSaved.size()];
            for(int i=0;i<titles.length;i++)titles[i]=visibleSaved.get(i).title;
            new AlertDialog.Builder(activity).setTitle("قائمتي").setItems(titles,(d,i)->{
                selectedIndex=i;selected=visibleSaved.get(i);if(!CinemaDesk.allowed(selected)){select(0);return;}render();openButton.requestFocus();
            }).show();
        }
    }
    private int savedAt(){
        for(int n=0;n<saved.size();n++)if(saved.get(n).key.equals(selected.key))return n;
        return -1;
    }
    private void toggleSaved(){
        if(selected==null)return;
        int pos=savedAt();
        if(pos<0)saved.add(0,selected);else saved.remove(pos);
        org.json.JSONArray out=new org.json.JSONArray();
        for(EntertainmentFeed.Item item:saved)out.put(item.json());
        prefs.edit().putString("saved",out.toString()).apply();
        if(filter==4){if(saved.isEmpty())select(0);else{fillFeatured();selectedIndex=-1;showRandom();}}
        else render();
    }
    private void fillFeatured(){
        featured.clear();
        for(EntertainmentFeed.Item item:filter==4?saved:catalogue)
            if(filter==4 || (!item.expired() && (filter==0 || filter==1&&item.type.startsWith("فيلم")
                || filter==2&&item.type.startsWith("مسلسل")
                || filter>=GuideSections.ALL && GuideSections.matches(filter,section(item)))))featured.add(item);
        CinemaDesk.filter(featured,filter);
    }
    private int section(EntertainmentFeed.Item item){
        return GuideSections.section(item.cinema(),item.start,item.type);
    }
    private String provider(EntertainmentFeed.Item item){
        if(item==null)return "";
        if(item.priority()==2)return "topTV";
        if(item.priority()==1)return "foreignTV";
        return item.start>0?"قنوات":item.cinema()?"سينما":item.source;
    }
    private void showRandom(){
        if(filter!=4)featured.removeIf(EntertainmentFeed.Item::expired);
        if(featured.isEmpty()){
            selected=null;selectedIndex=-1;
            title.setText(CinemaDesk.off()?"سكينة":CinemaDesk.kids()?"اختيارات الأطفال":filter>=GuideSections.ALL?"لا توجد عروض متاحة حاليًا":online?"جارٍ تحديث الترشيحات":"الترشيحات غير متاحة");
            meta.setText("");summary.setText(CinemaDesk.off()?"":CinemaDesk.kids()?"اختر أعمالًا من لوحة إدارة سينمانا.":online?"هنعرض الأعمال فور وصولها من المنصات.":"ستتجدّد القائمة تلقائيًا عند عودة الإنترنت.");
            buttons.setVisibility(View.INVISIBLE);dots.setVisibility(View.INVISIBLE);
            refreshArtwork();return;
        }
        int prepared=nextIndex();
        selectedIndex=prepared>=0?prepared:pickIndex();
        selected=featured.get(selectedIndex);
        if(filter!=4){
            bannerNumber++;
            history.remove(selected.key);history.add(selected.key);
            while(history.size()>160)history.remove(0);
            prefs.edit().putString("seenTitles",new org.json.JSONArray(history).toString()).apply();
        }
        render();
    }
    // Picking the next item has no effect on the viewing history until it goes on screen.
    private int pickIndex(){
        if(filter==0&&selectedIndex>=0&&bannerNumber%4==0&&!CinemaDesk.personal(selected)){
            List<Integer> mine=new ArrayList<>();
            for(int k=0;k<featured.size();k++)if(CinemaDesk.personal(featured.get(k)))mine.add(k);
            if(!mine.isEmpty())return mine.get(random.nextInt(mine.size()));
        }
        if(filter!=4&&selectedIndex<0&&featured.get(0).url.startsWith(Cinamana.BASE))return 0;
        long now=System.currentTimeMillis();
        if(filter!=4)featured.sort(java.util.Comparator
            .comparingInt((EntertainmentFeed.Item i)->-i.priority())
            .thenComparingInt(i->i.priority()>0&&!ReminderTime.available(i.start,now)?1:0)
            .thenComparingLong(i->i.priority()>0?i.start:0));
        List<String> keys=new ArrayList<>(),sources=new ArrayList<>();
        Set<String> wide=new HashSet<>();
        List<Integer> candidates=new ArrayList<>();
        int target=-1;
        if(filter==GuideSections.ALL){
            List<Integer> sections=new ArrayList<>();
            for(EntertainmentFeed.Item item:featured)sections.add(section(item));
            target=GuideSections.next(selectedIndex<0||selected==null?-1:section(selected),sections);
        }
        for(int index=0;index<featured.size();index++){
            EntertainmentFeed.Item i=featured.get(index);
            if(target!=-1 && section(i)!=target)continue;
            candidates.add(index);
            keys.add(i.key);sources.add(provider(i));if(!i.poster.isEmpty())wide.add(i.key);
        }
        boolean preferArt=selected==null;
        return candidates.get(DiscoveryOrder.pick(keys,sources,wide,history,selectedIndex<0?"":provider(selected),random,preferArt));
    }
    private final Runnable updateDeadline=this::updateBell;
    private void updateBell(){
        handler.removeCallbacks(updateDeadline);
        long now=System.currentTimeMillis();
        boolean saved=selected!=null&&selected.start>now&&TvReminder.saved(activity,selected);
        boolean available=selected!=null&&ReminderTime.available(selected.start,now);
        if(!saved&&!available&&remind.hasFocus())openButton.requestFocus();
        remind.setVisibility(saved||available?View.VISIBLE:View.GONE);
        remind.setText(saved?"إلغاء التذكير":"ذكّرني");
        if(visible&&available)handler.postDelayed(updateDeadline,ReminderTime.due(selected.start)-now+800);
    }
    private void render(){
        refreshArtwork();
        updateBell();
        if(selected==null)return;
        buttons.setVisibility(View.VISIBLE);dots.setVisibility(View.VISIBLE);
        EntertainmentFeed.Item item=selected;
        title.setTextSize(item.title.length()>32?19:item.title.length()>19?24:36);
        title.setText(item.title);
        StringBuilder line=new StringBuilder(item.type);
        for(String s:new String[]{item.year,EntertainmentFeed.genre(item.genre),item.source})
            if(!s.isEmpty()&&!"null".equals(s))line.append("    •    ").append(s);
        meta.setText(line);
        showInfo();
        cinema.setText(!Cinamana.direct(item).isEmpty()||!Cinamana.match(item).isEmpty()?"شاهد على سينمانا":"بحث سينمانا");
        boolean managed=item.url.startsWith(Cinamana.BASE);
        save.setVisibility(CinemaDesk.personal(item)?View.GONE:View.VISIBLE);
        cinema.setVisibility(!Cinamana.enabled()||managed?View.GONE:View.VISIBLE);
        google.setVisibility(CinemaDesk.kids()||CinemaDesk.personal(item)?View.GONE:View.VISIBLE);
        openButton.setText((managed?"شاهد على سينمانا":item.action())+"  ▶");
        save.setText(savedAt()<0?"لاحقًا  ＋":"محفوظ  ✓");
        StringBuilder pages=new StringBuilder();
        for(int i=0;i<Math.min(5,featured.size());i++)pages.append(i==selectedIndex%5?" ━ ":" • ");
        dots.setText(pages);
    }
    private boolean connected(){
        android.net.ConnectivityManager m=activity.getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities caps=m==null?null:m.getNetworkCapabilities(m.getActiveNetwork());
        return caps!=null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    private final class Banner {
        final EntertainmentFeed.Item item;
        EntertainmentFeed.Art art;
        EntertainmentFeed.Info data;
        java.util.concurrent.Future<?> task;
        Banner(EntertainmentFeed.Item item){this.item=item;}
        boolean matches(EntertainmentFeed.Item other){
            return item==other || (other!=null && item.start==other.start && item.end==other.end
                    && item.year.equals(other.year) && item.title.equals(other.title) && item.type.equals(other.type)
                    && item.url.equals(other.url) && item.genre.equals(other.genre) && item.poster.equals(other.poster));
        }
        void start(){
            task=EntertainmentFeed.prepare(activity,item,!plain,online,value->{
                if(!visible || (this!=current && this!=next))return;
                art=value;
                if(this==current && online && !plain)landscape.show(art);
            },result->{
                if(!visible || (this!=current && this!=next))return;
                data=result;
                if(this==current)showInfo();
            });
        }
        void cancel(){if(task!=null)task.cancel(true);art=null;}
    }
    private Banner current,next;
    private boolean plain;
    private long pausePreloadUntil;
    private void discardNext(){if(next!=null)next.cancel();next=null;}
    private void clearBanners(){
        discardNext();
        if(current!=null)current.cancel();
        current=null;landscape.show(null);
    }
    private int nextIndex(){
        if(next==null||next.item.expired())return -1;
        for(int i=0;i<featured.size();i++)if(next.matches(featured.get(i)))return i;
        return -1;
    }
    private void prepareNext(){
        if(!visible||!online||android.os.SystemClock.elapsedRealtime()<pausePreloadUntil||filter==4||selected==null)return;
        if(featured.size()<2){discardNext();return;}
        if(nextIndex()>=0)return;
        discardNext();
        featured.removeIf(EntertainmentFeed.Item::expired);
        if(featured.size()<2)return;
        EntertainmentFeed.Item choice=featured.get(pickIndex());
        if(current!=null && current.matches(choice))return;
        next=new Banner(choice);
        next.start();
    }
    private void showInfo(){
        if(selected==null){schedule.setText("");advisory.setText("");advisory.setBackground(null);return;}
        schedule.setText(CinemaDesk.personal(selected)?"✦  فيديوهاتي · لم أشاهده بعد":selected.start>0?ElCinema.timeText(selected.start,selected.end,System.currentTimeMillis()):"✦  اختيار الليلة");
        EntertainmentFeed.Info data=current==null?null:current.data;
        String plot=data==null?(selected.start>0?selected.summary:EntertainmentFeed.blurb(selected)):data.plot;
        summary.setText(plot.isEmpty()?(data==null&&online?"جارٍ تجهيز الملخص…":"الملخص غير متاح"):FamilyGuide.brief(plot,124));
        int level=data==null?-1:data.rating;
        String label=data==null&&online?"جارٍ التحقق":FamilyGuide.label(level);
        int color=level<0?0xffccd4d3:(level&3)==3?0xffffa79a:(level&3)==2?0xffffc073:(level&3)==1?GOLD:0xff95e2ba;
        advisory.setTextColor(color);
        advisory.setText("IMDb  ·  الجنس والعري  ·  "+label);
        advisory.setBackground(gradient(0xea102c29,0xea102c29,0xea102c29,0x44687e79,7));
    }
    private void refreshArtwork(){
        boolean mode=prefs.getBoolean("plain",false);
        if(plain!=mode){clearBanners();plain=mode;}
        if(plain)hero.setBackgroundColor(SakinaArt.INK);
        else hero.setBackground(new SakinaArt(activity,-1,false));
        if(!visible||selected==null){clearBanners();showInfo();return;}
        if(current==null||!current.matches(selected)){
            if(current!=null)current.cancel();
            if(next!=null&&next.matches(selected)){
                current=next;next=null;
                Log.i(TAG,"Promoted banner art="+(current.art!=null)+" info="+(current.data!=null));
            }else{
                discardNext();current=new Banner(selected);current.start();
            }
            landscape.show(current.art,false);
        }
        showInfo();
        prepareNext();
    }
    void trimBanners(){
        pausePreloadUntil=android.os.SystemClock.elapsedRealtime()+ROTATE_MS;discardNext();
        if(!visible)clearBanners();
        EntertainmentFeed.releaseMemory();
    }
    void networkChanged(){
        if(!visible)return;
        boolean active=connected();
        if(active==online)return;
        clearBanners();online=active;
        if(selected==null)showRandom();else refreshArtwork();
        refreshFeeds();
    }
    void openDesk(){
        if(phoneDialog!=null)phoneDialog.dismiss();
        phoneDialog=CinemaDesk.show(activity,this::applyDesk);
    }
    private void applyDesk(){
        if(!visible)return;
        discardNext();selectedIndex=-1;selected=null;
        fillFeatured();showRandom();((MainActivity)activity).refreshChannel();
    }
    private void refreshFeeds(){
        if(!visible || !online)return;
        CinemaDesk.sync(activity,this::applyDesk);
        EntertainmentFeed.refresh(activity,list->{
            if(activity.isDestroyed())return;
            catalogue.clear();catalogue.addAll(list);
            if(filter!=4){
                fillFeatured();
                if(visible){
                    if(selected==null||selected.expired())showRandom();
                    else prepareNext();
                }
            }
        });
    }
    void onResume() {
        pausePreloadUntil=0;visible=true;focusPending=true;online=connected();
        Cinamana.refresh(activity,()->{if(visible){render();((MainActivity)activity).refreshChannel();}});
        refreshApps();info.start();
        catalogue.clear();catalogue.addAll(EntertainmentFeed.cached(activity));
        fillFeatured();
        boolean away=pausedAt>0 && android.os.SystemClock.elapsedRealtime()-pausedAt>=ROTATE_MS;
        if(!CinemaDesk.allowed(selected) || (filter!=4 && (away || !featured.stream().anyMatch(i->i.key.equals(selected.key)))))showRandom();
        else refreshArtwork();
        updateBell();
        refreshFeeds();
        handler.removeCallbacks(rotate);
        handler.postDelayed(rotate, ROTATE_MS);
        root.postDelayed(this::focusFirst, 160);
    }

    private final Runnable rotate = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            refreshFeeds();
            updateBell();
            if(selected!=null && selected.start>0)showInfo();
            if(filter!=4 && !hero.hasFocus() && activity.hasWindowFocus())showRandom();
            handler.postDelayed(this, ROTATE_MS);
        }
    };

    void onPause() { handler.removeCallbacks(updateDeadline);pausedAt=android.os.SystemClock.elapsedRealtime(); if(phoneDialog!=null){phoneDialog.dismiss();phoneDialog=null;} info.stop(); visible = false; clearBanners(); EntertainmentFeed.releaseMemory(); handler.removeCallbacks(rotate); }
    void closePhone(){if(phoneDialog!=null){phoneDialog.dismiss();phoneDialog=null;}}
    void onDestroy() { if(visible)onPause(); }
    void focusFirst() {
        if (firstApp != null && visible && activity.hasWindowFocus()) {
            firstApp.requestFocus();
            focusPending = false;
        } else focusPending = true;
    }
    void focusWhenReady() { if (focusPending) focusFirst(); }
    void focusAllApps() { if (allApps != null && visible && activity.hasWindowFocus()) allApps.requestFocus(); }

    private void details() {
        if (selected == null) return;
        EntertainmentFeed.Item item = selected;
        EntertainmentFeed.Info data=current==null?null:current.data;
        String text=data!=null&&!data.plot.isEmpty()?data.plot:summary.getText().toString();
        String date=data==null?"":FamilyGuide.edition(data.rating);
        String guide=advisory.getText().toString()+(date.isEmpty()?"":"\nبيانات دليل الآباء حتى "+date);
        new AlertDialog.Builder(activity).setTitle(item.title)
                .setMessage(meta.getText().toString()+(item.start>0?"\n"+schedule.getText():"")
                        +"\n\n"+text+"\n\n"+guide+"\n\nالمصدر: "+item.source)
                .setPositiveButton(CinemaDesk.personal(item)?"شاهد على سينمانا":item.action(), (d, w) -> open(item.url))
                .setNeutralButton(CinemaDesk.personal(item)||CinemaDesk.kids()?null:"بحث في جوجل", (d, w) -> search(item.title))
                .setNegativeButton("إغلاق", null).show();
    }

    private void search() { if (selected != null) search(selected.title); }

    private void search(String name) {
        String query = name + " مشاهدة اون لاين";
        String url = "https://www.google.com/search?q=" + Uri.encode(query);
        try {
            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addCategory(Intent.CATEGORY_BROWSABLE).setPackage("com.tcl.browser");
            activity.startActivity(browser);
        } catch (ActivityNotFoundException e) {
            open(url);
        }
    }

    private void open(String url) {
        if(url!=null&&url.startsWith(Cinamana.BASE)){Cinamana.browse(activity,url);return;}
        if (url == null || !url.startsWith("https://")) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "لا يوجد تطبيق لفتح الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    void refreshApps() {
        PackageManager pm = activity.getPackageManager();
        Map<String, ResolveInfo> installed = new HashMap<>();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(query, 0))
            if (ri.activityInfo != null && ri.activityInfo.exported && !hidden(ri.activityInfo.packageName))
                installed.putIfAbsent(ri.activityInfo.packageName, ri);

        List<String> recent = new ArrayList<>(installed.keySet());
        recent.remove(activity.getPackageName());
        recent.sort(Comparator.comparingLong((String pkg) -> LastOpened.get(activity, pkg)).reversed());
        List<String> chosen = new ArrayList<>();
        for (String pkg : recent) {
            if (LastOpened.get(activity, pkg) == 0 || chosen.size() >= 3) break;
            chosen.add(pkg);
        }
        List<String> preferred = new ArrayList<>(Arrays.asList(prefs.getString("apps","").split(",")));
        preferred.addAll(Config.load(activity).dockApps);
        preferred.addAll(Arrays.asList("net.mbc.shahidTV", "com.netflix.ninja",
                "com.amazon.amazonvideo.livingroom", "com.tcl.browser"));
        for (String pkg : preferred)
            if (chosen.size() < 6 && installed.containsKey(pkg) && !chosen.contains(pkg)) chosen.add(pkg);
        for (String pkg : recent)
            if (chosen.size() < 6 && installed.containsKey(pkg) && !chosen.contains(pkg)) chosen.add(pkg);

        apps.removeAllViews();
        firstApp = null;
        for (int index = chosen.size() - 1; index >= 0; index--) {
            String pkg = chosen.get(index);
            ResolveInfo ri = installed.get(pkg);
            if (ri == null) continue;
            View card = appCard(pm, ri, LastOpened.get(activity, pkg) > 0 ? "مؤخرًا" : "مقترح");
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(0, -1, 1);
            position.leftMargin = position.rightMargin = dp(3);
            apps.addView(card, position);
            if (index == 0) firstApp = card;
        }
        LinearLayout contents = new LinearLayout(activity);
        contents.setOrientation(LinearLayout.VERTICAL);
        contents.setGravity(Gravity.CENTER);
        TextView icon = label("▦", 29, GOLD, true);
        icon.setGravity(Gravity.CENTER);
        contents.addView(icon);
        TextView name = label("جميع التطبيقات", 12, Color.WHITE, true);
        name.setGravity(Gravity.CENTER);
        contents.addView(name);

        
        FrameLayout allCard = new FrameLayout(activity);
        allCard.setFocusable(true);
        allCard.setClickable(true);
        allCard.setBackground(tileBackground(false));
        allCard.addView(contents, new FrameLayout.LayoutParams(-1, -1));
        allCard.setOnClickListener(v -> library.run());
        focusBorder(allCard);
        LinearLayout.LayoutParams morePos = new LinearLayout.LayoutParams(0, -1, 1);
        morePos.leftMargin = morePos.rightMargin = dp(3);
        apps.addView(allCard, 0, morePos);
        // The all-apps tile is the last item in the one row, at its left end in RTL.
        allApps = allCard;
        if (firstApp == null) firstApp = allCard;
    }

    private View appCard(PackageManager pm, ResolveInfo ri, String kind) {
        String pkg = ri.activityInfo.packageName;
        String name = pkg.equals("com.tcl.tv") ? "البث المباشر" : Cards.cleanLabel(String.valueOf(ri.loadLabel(pm)), pkg);
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(3), dp(5), dp(3), dp(5));
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(tileBackground(false));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(ri.loadIcon(pm));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(icon, new LinearLayout.LayoutParams(dp(39), dp(39)));
        TextView label = label(name, 12, Color.WHITE, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelPos = new LinearLayout.LayoutParams(-1, -2);
        labelPos.topMargin = dp(4);
        card.addView(label, labelPos);

        card.setContentDescription(name+"، "+kind);
        card.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_MAIN)
                    .setComponent(new ComponentName(pkg, ri.activityInfo.name))
                    .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                activity.startActivity(intent);
                LastOpened.record(activity, pkg);
            } catch (Exception e) {
                Toast.makeText(activity, "تعذر فتح " + name, Toast.LENGTH_SHORT).show();
            }
        });
        focusBorder(card);
        return card;
    }

    private void focusBorder(View view) {
        view.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(tileBackground(focused));
            v.setScaleX(focused ? 1.045f : 1f);
            v.setScaleY(focused ? 1.045f : 1f);
        });
    }

    private GradientDrawable tileBackground(boolean focused) {
        return gradient(focused ? 0xFF1B4B50 : 0xff062925,
                focused ? 0xFF173B43 : 0xff03221f, 0xff011c19,
                focused ? 0xFFF5D391 : 0x99cfbb93, 11);
    }

    private TextView action(String text, boolean primary) {
        TextView v = label(text, 13, primary ? 0xFF10232A : Color.WHITE, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(13), dp(8), dp(13), dp(8));
        v.setFocusable(true);
        v.setClickable(true);
        v.setBackground(gradient(primary ? GOLD : 0xaa07211b, primary ? 0xFFE9CB8E : 0x99031312,
                primary ? GOLD : 0xaa07211b, primary ? 0xFFEED7AA : 0x99D3DAD3, 8));
        v.setOnFocusChangeListener((view, focused) -> {
            view.setAlpha(focused?1f:0.92f);
            v.setTextColor(focused?Color.BLACK:primary?0xff10232a:Color.WHITE);
            v.setBackground(gradient(focused?Color.WHITE:primary?GOLD:0x99031312,focused?Color.WHITE:primary?0xffffdfa0:0xaa07211b,focused?Color.WHITE:primary?GOLD:0x99031312,focused?GOLD:0x99d3dad3,8));
            view.setScaleX(focused ? 1.06f : 1f);
            view.setScaleY(focused ? 1.06f : 1f);
        });
        return v;
    }

    private LinearLayout.LayoutParams actionPosition() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(7);
        return p;
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView v = new TextView(activity);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        v.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        if (bold) v.setTypeface(null, android.graphics.Typeface.BOLD);
        return v;
    }

    private LinearLayout.LayoutParams line() { return new LinearLayout.LayoutParams(-1, -2); }

    private GradientDrawable gradient(int a, int b, int c, int stroke, int radius) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[]{a, b, c});
        bg.setCornerRadius(dp(radius));
        if (stroke != 0) bg.setStroke(dp(1), stroke);
        return bg;
    }

    private int dp(int n) { return Math.round(n * activity.getResources().getDisplayMetrics().density); }
}
