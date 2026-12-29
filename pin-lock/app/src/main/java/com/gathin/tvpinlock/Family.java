package com.gathin.tvpinlock;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.SystemClock;
import android.widget.Toast;
import java.time.*;
import java.util.*;

final class Family {
    static final String HOME="io.github.saidfathi.sakina";
    static final ZoneId ZONE=ZoneId.of("Asia/Qatar");
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("family",0);}
    static boolean eligible(String pkg){
        return !pkg.equals(HOME)&&!pkg.equals("io.github.saidfathi.sakina.lock")&&!pkg.equals("android")
            &&!pkg.contains("settings")&&!pkg.equals("com.android.systemui");
    }
    static Map<String,String> apps(Context c){
        Map<String,String> list=new TreeMap<>();
        PackageManager pm=c.getPackageManager();
        for(String cat:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER})
            for(ResolveInfo ri:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat),0)){
                String pkg=ri.activityInfo.packageName;
                if(ri.activityInfo.exported&&eligible(pkg))list.put(pkg,ri.loadLabel(pm).toString());
            }
        return list;
    }
    static void open(Activity a){
        SharedPreferences p=prefs(a);
        boolean enabled=p.getBoolean("kids",false);
        int limit=p.getInt("minutes",0), night=p.getInt("night",0);
        String[] rows={"قفل تطبيقات برقم التلفاز",enabled?"إيقاف وضع الأطفال":"تشغيل وضع الأطفال",
            "حد المشاهدة اليومي للأطفال  ·  "+(limit==0?"بدون حد":limit+" دقيقة"),
            "موعد النوم حتى السادسة صباحًا  ·  "+(night==0?"غير مفعّل":night+":00"),
            "استخدام آخر ٧ أيام في وضع الأطفال",VideoFilter.label(a)};
        new AlertDialog.Builder(a).setTitle("الأسرة  ·  سَكِينَة TV")
            .setItems(rows,(d,i)->{
                if(i==5){VideoFilter.toggle(a);return;}
                if(i==0){
                    Map<String,String> apps=apps(a);
                    List<String> packages=new ArrayList<>(apps.keySet());
                    Set<String> selected=new HashSet<>(p.getStringSet("locked",Collections.emptySet()));
                    boolean[] checked=new boolean[packages.size()];
                    for(int n=0;n<checked.length;n++)checked[n]=selected.contains(packages.get(n));
                    new AlertDialog.Builder(a).setTitle("اطلب الرقم عند فتح هذه التطبيقات")
                        .setMultiChoiceItems(apps.values().toArray(new String[0]),checked,(dlg,n,on)->{
                            if(on)selected.add(packages.get(n));else selected.remove(packages.get(n));
                        }).setPositiveButton("حفظ",(dlg,n)->{p.edit().putStringSet("locked",selected).apply();open(a);})
                        .setOnCancelListener(dialog->open(a)).show();
                }else if(i==1){
                    p.edit().putBoolean("kids",!enabled).apply();
                    Toast.makeText(a,enabled?"تم إيقاف وضع الأطفال":"وضع الأطفال مفعّل · اضبط الحد وموعد النوم",1).show();open(a);
                }else if(i==2||i==3){
                    int[] choices=i==2?new int[]{0,30,60,90,120,180}:new int[]{0,19,20,21,22,23};
                    String[] values=new String[choices.length];
                    for(int n=0;n<choices.length;n++)values[n]=n==0?"غير مفعّل":choices[n]+(i==2?" دقيقة":":00");
                    new AlertDialog.Builder(a).setTitle(i==2?"المدة اليومية لكل التطبيقات معًا":"موعد النوم بتوقيت الدوحة")
                        .setItems(values,(dlg,n)->{p.edit().putInt(i==2?"minutes":"night",choices[n]).apply();open(a);})
                        .setOnCancelListener(dialog->open(a)).show();
                }else{
                    StringBuilder report=new StringBuilder();
                    for(Map.Entry<String,String> entry:apps(a).entrySet()){
                        long seconds=0;
                        for(int day=0;day<7;day++)seconds+=p.getLong(LocalDate.now(ZONE).minusDays(day)+"/"+entry.getKey(),0);
                        if(seconds>0)report.append(entry.getValue()).append("  ·  ").append((seconds+59)/60).append(" دقيقة\n");
                    }
                    new AlertDialog.Builder(a).setTitle("مدة ظهور التطبيقات على الشاشة")
                       .setMessage(report.length()==0?"لا توجد بيانات بعد":report.toString())
                       .setPositiveButton("رجوع",(dlg,n)->open(a)).setOnCancelListener(dialog->open(a)).show();
                }
            }).setNegativeButton("تم",(d,n)->a.finish()).setOnCancelListener(d->a.finish()).show();
    }
    private final Context context;
    private final SharedPreferences p;
    private final ViewingSession session=new ViewingSession();
    enum Reason {
        OPEN(""), APP("تطبيق مقيّد"), LIMIT("انتهت مدة المشاهدة اليومية"), NIGHT("حان موعد النوم");
        final String label;
        Reason(String label){this.label=label;}
    }
    private Reason reason=Reason.OPEN;
    Reason reason(){return reason;}
    boolean restricted(String pkg){return p.getStringSet("locked",Collections.emptySet()).contains(pkg);}
    private long last;
    private Set<String> catalogue=Collections.emptySet();
    Family(Context c){context=c;p=prefs(c);}
    void reset(){session.reset();reason=Reason.OPEN;last=0;}
    void granted(){session.grant();reason=Reason.OPEN;last=SystemClock.elapsedRealtime();}
    void change(String pkg){
        if(!session.enter(pkg,true))return;
        last=SystemClock.elapsedRealtime();
        if(p.getBoolean("kids",false)&&eligible(pkg)&&!catalogue.contains(pkg))catalogue=apps(context).keySet();
    }
    boolean blocked(boolean count){
        reason=Reason.OPEN;
        String current=session.current();
        if(current.isEmpty()||!eligible(current)||session.granted())return false;
        if(restricted(current)){reason=Reason.APP;return true;}
        if(!p.getBoolean("kids",false)||!catalogue.contains(current))return false;
        ZonedDateTime now=ZonedDateTime.now(ZONE);
        String day=now.toLocalDate()+"/";
        long elapsed=SystemClock.elapsedRealtime();
        long total=p.getLong(day+"total",0);
        if(count&&last>0&&elapsed-last>=1000){
            long seconds=Math.min(16,(elapsed-last)/1000);
            last=elapsed;total+=seconds;
            SharedPreferences.Editor edit=p.edit().putLong(day+"total",total)
                .putLong(day+current,p.getLong(day+current,0)+seconds);
            if(!day.equals(p.getString("day",""))){
                String oldest=now.toLocalDate().minusDays(6).toString();
                for(String key:p.getAll().keySet())if(key.contains("/")&&key.compareTo(oldest)<0)edit.remove(key);
                edit.putString("day",day);
            }
            edit.apply();
        }
        int night=p.getInt("night",0),limit=p.getInt("minutes",0);
        if(limit>0&&total>=limit*60L)reason=Reason.LIMIT;
        else if(night>0&&(now.getHour()>=night||now.getHour()<6))reason=Reason.NIGHT;
        return reason!=Reason.OPEN;
    }
}
