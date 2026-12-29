package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.JSONObject;

public final class TvReminder extends BroadcastReceiver {
    private static final String TEST="preview";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("tv_reminders_v1",0);}
    private static PendingIntent pending(Context c,String id){
        Intent i=new Intent(c,TvReminder.class).setData(new Uri.Builder().scheme("sakina")
                .authority("tv-reminder").appendPath(id).build());
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void arm(Context c,String id,long when){
        AlarmManager manager=c.getSystemService(AlarmManager.class);
        if(Build.VERSION.SDK_INT>=31&&!manager.canScheduleExactAlarms())throw new SecurityException("exact alarms");
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,pending(c,id));
    }
    private static void cancel(Context c,String id){
        prefs(c).edit().remove(id).apply();
        c.getSystemService(AlarmManager.class).cancel(pending(c,id));
    }
    private static void toast(Context c,String msg){Toast.makeText(c,msg,Toast.LENGTH_SHORT).show();}
    static boolean saved(Context c,EntertainmentFeed.Item item){return prefs(c).contains(item.slotId());}
    private static String stamp(long at){
        return DateTimeFormatter.ofPattern("EEE d MMM · HH:mm",new Locale("ar","EG"))
                .withZone(ElCinema.DOHA).format(Instant.ofEpochMilli(at));
    }
    static void toggle(Activity a,EntertainmentFeed.Item item){
        if(saved(a,item)){cancel(a,item.slotId());toast(a,"تم إلغاء التذكير");return;}
        if(!ReminderTime.available(item.start,System.currentTimeMillis())){
            toast(a,"فات موعد التذكير لهذا العرض");return;
        }
        add(a,item.slotId(),item.title,item.genre,item.start);
    }
    private static void add(Activity a,String id,String title,String channel,long start){
        if(!Settings.canDrawOverlays(a)){toast(a,"اسمح لسكينة بالظهور فوق التطبيقات أولًا");return;}
        try{
            String record=new JSONObject().put("title",title).put("channel",channel).put("start",start).toString();
            arm(a,id,ReminderTime.due(start));
            prefs(a).edit().putString(id,record).apply();
            toast(a,id.equals(TEST)?"سيظهر تنبيه تجريبي بعد ١٥ ثانية":"تم ضبط التذكير قبل العرض بخمس دقائق");
        }catch(Exception e){toast(a,"تعذّر ضبط التذكير، تحقّق من إذن المنبّهات الدقيقة");}
    }
    static void manage(Activity a,Runnable changed){
        List<String> ids=new ArrayList<>();
        Map<String,JSONObject> values=new HashMap<>();
        for(String id:prefs(a).getAll().keySet()){
            try{
                JSONObject data=new JSONObject(prefs(a).getString(id,""));
                if(data.getLong("start")<=System.currentTimeMillis()){cancel(a,id);continue;}
                ids.add(id);values.put(id,data);
            }catch(Exception e){cancel(a,id);}
        }
        ids.sort(Comparator.comparingLong(id->values.get(id).optLong("start")));
        String[] labels=new String[ids.size()];
        for(int i=0;i<ids.size();i++){
            JSONObject v=values.get(ids.get(i));
            labels[i]=v.optString("title")+"  ·  "+v.optString("channel")+"\n"+stamp(v.optLong("start"));
        }
        AlertDialog.Builder menu=new AlertDialog.Builder(a).setTitle("تذكيراتي  ·  بتوقيت الدوحة")
                .setNegativeButton("رجوع",null);
        if(ids.isEmpty())menu.setMessage("لا توجد تذكيرات. اختر «ذكّرني» في بنر أي عرض تلفزيوني قادم.");
        else menu.setItems(labels,(dialog,n)->new AlertDialog.Builder(a).setTitle("إلغاء التذكير؟")
                .setMessage(labels[n]).setNegativeButton("احتفاظ",null)
                .setPositiveButton("إلغاء التذكير",(d,x)->{cancel(a,ids.get(n));changed.run();manage(a,changed);}).show());
        if(!values.containsKey(TEST))menu.setPositiveButton("تجربة التنبيه",(d,n)->
                add(a,TEST,"تجربة تذكير سَكِينَة","تنبيه تجريبي",System.currentTimeMillis()+ReminderTime.LEAD+15000));
        menu.show();
    }
    static void restore(Context c){
        long now=System.currentTimeMillis();
        for(String id:prefs(c).getAll().keySet()){
            try{
                long start=new JSONObject(prefs(c).getString(id,"")).getLong("start");
                if(id.equals(TEST)||start<=now){cancel(c,id);continue;}
                arm(c,id,Math.max(now+1000,ReminderTime.due(start)));
            }catch(Exception e){Log.w("SakinaReminder","Could not restore alarm",e);}
        }
    }
    @Override public void onReceive(Context c,Intent i){
        if(i==null)return;
        if(i.getData()==null){restore(c);return;}
        String id=i.getData().getLastPathSegment();
        if(id==null||!prefs(c).contains(id))return;
        try{
            JSONObject v=new JSONObject(prefs(c).getString(id,""));
            long start=v.getLong("start"),now=System.currentTimeMillis();
            if(now<ReminderTime.due(start)){arm(c,id,ReminderTime.due(start));return;}
            prefs(c).edit().remove(id).apply();
            if(now>=start)return;
            String heading=id.equals(TEST)?"تنبيه تجريبي  ·  قبل العرض بخمس دقائق":
                    (start-now>=240000?"بعد ٥ دقائق":"يبدأ قريبًا")+"  ·  "+v.getString("channel")+"  ·  "+ElCinema.clock.format(Instant.ofEpochMilli(start));
            c.startForegroundService(new Intent(c,PrayerAlertService.class).putExtra("tv",true)
                    .putExtra("name",heading+"\n"+v.getString("title")));
        }catch(Exception e){Log.w("SakinaReminder","Alert delivery failed",e);}
    }
}