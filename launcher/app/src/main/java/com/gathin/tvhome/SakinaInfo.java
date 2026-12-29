package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class SakinaInfo {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity app;
    private final SharedPreferences prefs;
    private final TextView weather, ticker;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int index;
    private boolean visible;

    SakinaInfo(Activity app,TextView weather,TextView ticker){
        this.app=app;this.weather=weather;this.ticker=ticker;
        prefs=app.getSharedPreferences("sakina",0);
        weather.setOnClickListener(v->new AlertDialog.Builder(app).setTitle("حالة الطقس في الدوحة")
                .setMessage(weather.getText()+"\n"+prefs.getString("sky","")+"\nOpen-Meteo")
                .setPositiveButton("إغلاق",null).show());
        ticker.setOnClickListener(v->{
            List<NewsHeadlines.Item> items=NewsHeadlines.current(app);
            if(items.isEmpty())return;
            String[] rows=new String[items.size()];
            for(int i=0;i<items.size();i++)rows[i]=items.get(i).source+"  ·  "+items.get(i).title;
            new AlertDialog.Builder(app).setTitle("آخر الأخبار").setItems(rows,(d,i)->{
                try{app.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(items.get(i).url)).setPackage("com.tcl.browser"));}
                catch(ActivityNotFoundException e){Toast.makeText(app,"تعذّر فتح الخبر",Toast.LENGTH_SHORT).show();}
            }).show();
        });
    }
    void start(){
        stop();visible=true;
        news.run();
        update.run();
    }
    void stop(){visible=false;handler.removeCallbacksAndMessages(null);ticker.animate().cancel();}
    private final Runnable news=new Runnable(){
        public void run(){
            if(!visible)return;
            List<NewsHeadlines.Item> items=NewsHeadlines.current(app);
            if(items.size()>0){
                NewsHeadlines.Item item=items.get(index++%items.size());
                ticker.setText(item.source+"     ◆     "+item.title);
                ticker.setTranslationX(34f);
                ticker.setAlpha(.35f);
                ticker.animate().translationX(0).alpha(1).setDuration(540).start();
            }else ticker.setText("عناوين الأخبار غير متاحة حاليًا");
            handler.postDelayed(this,16000);
        }
    };
    private final Runnable update=new Runnable(){
        public void run(){
            if(!visible)return;
            NewsHeadlines.refresh(app,()->{if(visible && index==0){handler.removeCallbacks(news);news.run();}});
            long age=System.currentTimeMillis()-prefs.getLong("weather_at",0);
            weather.setText(age<10800000?prefs.getString("weather","الدوحة"):"الدوحة");
            if(age>=1200000)IO.execute(()->{
                try{
                    JSONObject current=new JSONObject(EntertainmentFeed.readText(
                        "https://api.open-meteo.com/v1/forecast?latitude=25.2854&longitude=51.531&current=temperature_2m,weather_code,is_day&timezone=Asia%2FQatar",32000)).getJSONObject("current");
                    int code=current.getInt("weather_code");
                    String symbol=code>=95?"⚡":code>=51?"☂":code>=2?"☁":current.getInt("is_day")==1?"☀":"☾";
                    String s=String.format(new Locale("ar","EG"),"الدوحة  %d°  %s",Math.round(current.getDouble("temperature_2m")),symbol);
                    prefs.edit().putString("weather",s).putString("sky",code>=95?"عواصف رعدية":code>=51?"هطول":code>=45?"ضباب":code>=2?"غائم":"صافٍ")
                        .putLong("weather_at",System.currentTimeMillis()).apply();
                    handler.post(()->{if(visible)weather.setText(s);});
                }catch(Exception e){android.util.Log.w("Sakina","Weather unavailable",e);}
            });
            handler.postDelayed(this,600000);
        }
    };
}
