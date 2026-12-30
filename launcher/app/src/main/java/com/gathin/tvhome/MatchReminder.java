package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;
import java.util.*;
import org.json.*;

public final class MatchReminder extends BroadcastReceiver {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("match_bells",0);}
    private static PendingIntent intent(Context c,String id){
        return PendingIntent.getBroadcast(c,0,new Intent(c,MatchReminder.class).setData(Uri.parse(id)),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void schedule(Context c,String id,long due){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        if(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms())am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,intent(c,id));
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,intent(c,id));
    }
    static void options(Activity a,SportsSchedule.Game g){
        AlertDialog.Builder d=new AlertDialog.Builder(a).setTitle(g.title()).setMessage((g.follow.isEmpty()?"":"★ "+g.follow+"\n")+g.league+"\n"+java.time.Instant.ofEpochMilli(g.kickoff).atZone(PrayerSchedule.ZONE)
           .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm",new Locale("ar","EG")))+" بتوقيت الدوحة"+
            (g.broadcaster.isEmpty()?"\nلم تتأكد القناة الناقلة":"\nالناقل حسب المصدر · "+g.broadcaster))
           .setNegativeButton("رجوع",null).setNeutralButton("التفاصيل",(dialog,i)->{
              try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(g.url)).setPackage("com.tcl.browser"));}
              catch(Exception e){Toast.makeText(a,"تعذر فتح المصدر",0).show();}
           });
        long due=g.kickoff-900000;
        boolean saved=prefs(a).contains(g.url);
        if(saved||due>System.currentTimeMillis())d.setPositiveButton(saved?"إلغاء التذكير":"ذكّرني قبلها بـ١٥ دقيقة",(dialog,i)->{
            if(saved){
                a.getSystemService(AlarmManager.class).cancel(intent(a,g.url));
                prefs(a).edit().remove(g.url).apply();
            }else{
                try {
                    schedule(a,g.url,due);
                    prefs(a).edit().putString(g.url,new JSONObject().put("due",due).put("name",g.title()).toString()).apply();
                }catch(Exception e){Toast.makeText(a,"تعذر ضبط التذكير",0).show();return;}
            }
            Toast.makeText(a,saved?"تم إلغاء التذكير":"تم ضبط التذكير",0).show();
        });
        String station=CinaNames.station(g.broadcaster);
        if(Cinamana.get(station)!=null)d.setNeutralButton("فتح القناة",(dialog,n)->Cinamana.select(a,station));
        d.show();
    }
    static void restore(Context c){
        for(String id:prefs(c).getAll().keySet())try{
            long due=new JSONObject(prefs(c).getString(id,"{}")).getLong("due");
            if(due>System.currentTimeMillis())schedule(c,id,due);else prefs(c).edit().remove(id).apply();
        }catch(Exception ignored){}
    }
    @Override public void onReceive(Context c,Intent i){
        String id=i.getDataString();
        if(id==null)return;
        try {
            JSONObject data=new JSONObject(prefs(c).getString(id,"{}"));
            long late=System.currentTimeMillis()-data.getLong("due");
            prefs(c).edit().remove(id).apply();
            if(late<0||late>120000)return;
            c.startForegroundService(new Intent(c,PrayerAlertService.class).putExtra("match",true)
                .putExtra("name","بعد ربع ساعة تقريبًا\n"+data.getString("name")));
        }catch(Exception e){android.util.Log.w("Sakina","Reminder not available",e);}
    }
}
