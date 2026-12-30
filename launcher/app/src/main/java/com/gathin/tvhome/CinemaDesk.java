package com.gathin.tvhome;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class CinemaDesk {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static String manage(){return Cinamana.BASE+"manage/";}
    private static String device="";
    private static volatile Rules current=new Rules(new JSONObject());
    private static final java.util.concurrent.atomic.AtomicBoolean running=new java.util.concurrent.atomic.AtomicBoolean();

    static void apple(Activity a,String url){
        try {
            int side=Math.round(206*a.getResources().getDisplayMetrics().density);
            BitMatrix code=new MultiFormatWriter().encode(url,BarcodeFormat.QR_CODE,side,side);
            Bitmap qr=Bitmap.createBitmap(side,side,Bitmap.Config.RGB_565);
            for(int y=0;y<side;y++)for(int x=0;x<side;x++)qr.setPixel(x,y,code.get(x,y)?Color.BLACK:Color.WHITE);
            ImageView image=new ImageView(a);
            image.setImageBitmap(qr);
            new AlertDialog.Builder(a).setTitle("Apple TV · ترجمة عربية")
                .setMessage("امسح الرمز لفتح صفحة الفيلم على هاتفك. قد يتطلب المشاهدة شراء أو اشتراكًا.")
                .setView(image).setPositiveButton("رجوع",null).show();
        }catch(Exception e){Toast.makeText(a,"تعذر عرض رابط الفيلم",Toast.LENGTH_SHORT).show();}
    }
    static final class Rules {
        final boolean child;
        final String mode;
        final Set<String> hidden,stations,picks;
        final List<String> terms=new ArrayList<>();
        final List<EntertainmentFeed.Item> cards=new ArrayList<>();
        final List<EntertainmentFeed.Item> personal=new ArrayList<>();
        Rules(JSONObject p){
            child=p.optBoolean("child");mode=p.optString("mode","auto");
            hidden=set(p,"hidden");hidden.addAll(set(p,"disabled"));
            stations=set(p,"stations");picks=set(p,"picks");
            for(String t:set(p,"terms"))add(t);
            JSONArray blocked=p.optJSONArray("blocked");
            for(int i=0;blocked!=null&&i<blocked.length();i++){
                JSONArray b=blocked.optJSONArray(i);
                if(b!=null)add(shortName(b.optString(1)));
            }
            JSONArray videos=p.optJSONArray("personal");
            for(int i=0;videos!=null&&i<videos.length();i++){
                JSONObject row=videos.optJSONObject(i);
                if(row==null)continue;
                String uid=row.optString("uid"),title=row.optString("title");
                if(!uid.matches("[0-9a-f]{16}")||title.isEmpty()||blocked(title))continue;
                String label=row.optString("summary","");
                if(label.isEmpty())label="من مكتبتك في سينمانا · لم تبدأ المشاهدة بعد";
                personal.add(new EntertainmentFeed.Item(title,row.optString("feature","فيديو"),
                    row.optString("year",""),row.optString("genre",""),label,"فيديوهاتي",
                    Cinamana.BASE+"videos.html?tv=1#"+uid,row.optString("poster","")));
            }
            personal.sort(java.util.Comparator.comparing(item->item.poster.isEmpty()));
            JSONArray a=p.optJSONArray("cards");
            for(int i=0;a!=null&&i<a.length();i++){
                JSONArray row=a.optJSONArray(i);
                if(row==null)continue;
                String id=row.optString(0),title=row.optString(1),kind=row.optString(2);
                if(!id.matches("[A-Za-z0-9_-]{11}")||hidden.contains(id)||blocked(title))continue;
                String type=kind.equals("full_film")?"فيلم":kind.startsWith("full_e")||kind.equals("full_series")?"مسلسل":"عرض";
                cards.add(new EntertainmentFeed.Item(title,type,"","","اختيار الأسرة من مكتبة سينمانا","سينمانا",
                    Cinamana.BASE+"?tv=1&watch="+id,"https://i.ytimg.com/vi/"+id+"/mqdefault.jpg"));
            }
        }
        private String shortName(String t){return t.split("\\s+[|–]| بطولة | كامل | بجودة | حصري ",2)[0];}
        private void add(String s){String term=CinaNames.clean(s);if(term.length()>=2)terms.add(term);}
        private boolean blocked(String title){
            String name=CinaNames.clean(title);
            for(String term:terms)if(name.contains(term))return true;
            return false;
        }
        private Set<String> set(JSONObject p,String key){
            Set<String> result=new LinkedHashSet<>();JSONArray a=p.optJSONArray(key);
            if(a!=null)for(int i=0;i<a.length();i++)result.add(a.optString(i));
            return result;
        }
        boolean allowed(EntertainmentFeed.Item item){
            if(blocked(item.title))return false;
            if(personal(item))return personal.stream().anyMatch(c->c.url.equals(item.url));
            if(item.url.startsWith(Cinamana.BASE)){
                String id=android.net.Uri.parse(item.url).getQueryParameter("watch");
                return id!=null&&!hidden.contains(id)&&(!child||cards.stream().anyMatch(c->c.url.equals(item.url)));
            }
            return !child;
        }
    }
    static boolean personal(EntertainmentFeed.Item item){
        return item!=null&&item.url.startsWith(Cinamana.BASE+"videos.html?tv=1#");
    }
    static boolean kids(){return current.child;}
    static boolean allowed(EntertainmentFeed.Item i){return i!=null&&current.allowed(i);}
    static boolean channel(String id){return !current.child||current.stations.contains(id);}
    static boolean hidden(String id){return current.hidden.contains(id);}
    static boolean off(){return current.mode.equals("off");}
    static void filter(List<EntertainmentFeed.Item> rows,int tab){
        Rules r=current;
        rows.removeIf(i->!r.allowed(i));
        if(tab==4)return;
        if(r.mode.equals("off")){rows.clear();return;}
        if(r.mode.equals("only")||r.child)rows.clear();
        if(tab>=GuideSections.ALL)return;
        int n=0;
        if(!r.mode.equals("only")&&(tab==0||tab==1||tab==2)){
            for(EntertainmentFeed.Item video:r.personal){
                if(tab==1&&!video.type.startsWith("فيلم")||tab==2&&!video.type.startsWith("مسلسل"))continue;
                rows.removeIf(i->i.key.equals(video.key));
                rows.add(n++,video);
            }
        }
        if(!r.child&&r.mode.equals("auto"))return;
        for(EntertainmentFeed.Item i:r.cards){
            if(r.mode.equals("only")&&!r.picks.contains(android.net.Uri.parse(i.url).getQueryParameter("watch")))continue;
            if(tab==1&&!i.type.equals("فيلم")||tab==2&&!i.type.equals("مسلسل"))continue;
            rows.add(n++,i);
        }
    }
    private static String credential(Activity a)throws IOException{
        if(!device.isEmpty())return device;
        File target=new File(a.getNoBackupFilesDir(),"cinema-device");
        File temp=new File(a.getExternalFilesDir(null),"cinema-pair.once");
        if(!target.exists()&&temp.isFile()&&temp.length()==64){
            String key=new String(Files.readAllBytes(temp.toPath()),StandardCharsets.US_ASCII);
            if(key.matches("[a-f0-9]{64}")){
                Files.write(target.toPath(),key.getBytes(StandardCharsets.US_ASCII));
                Files.delete(temp.toPath());
            }
        }
        device=new String(Files.readAllBytes(target.toPath()),StandardCharsets.US_ASCII);
        return device;
    }
    private static JSONObject post(Activity a,JSONObject body)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(manage()+"device").openConnection();
        c.setConnectTimeout(6500);c.setReadTimeout(8500);c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");c.setDoOutput(true);
        c.setRequestProperty("Content-Type","application/json");
        c.setRequestProperty("Authorization","Bearer "+credential(a));
        try{
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>800000)throw new IOException();out.write(b,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    static byte[] shelf(Activity a)throws Exception{
        return post(a,new JSONObject().put("op","shelf")).toString().getBytes(StandardCharsets.UTF_8);
    }
    private static boolean loaded;
    static void restore(Activity a){
        if(loaded)return;
        loaded=true;
        try{current=new Rules(new JSONObject(a.getSharedPreferences("desk",0).getString("policy","{}")));}
        catch(Exception ignored){}
    }
    private static volatile String lastSync="";
    static void sync(Activity a,Runnable refresh){
        if(!Cinamana.enabled()||!running.compareAndSet(false,true))return;
        IO.execute(()->{
            try{
                android.content.SharedPreferences prefs=a.getSharedPreferences("desk",0);
                JSONObject data=post(a,new JSONObject().put("op","sync").put("shelfVersion",1).put("rev",lastSync));
                if(!data.has("policy"))return;
                JSONObject p=data.getJSONObject("policy");Rules rule=new Rules(p);
                p.remove("personal");
                prefs.edit().putString("policy",p.toString()).apply();
                lastSync=data.getString("rev");
                a.runOnUiThread(()->{
                    current=rule;
                    if(!a.isDestroyed()&&!a.isFinishing()){
                        refresh.run();
                        Cinamana.invalidate(a,refresh);
                    }
                });
            }catch(Exception e){android.util.Log.w("CinemaDesk","Sync unavailable "+e.getClass().getSimpleName());}
            finally{running.set(false);}
        });
    }
    static AlertDialog show(Activity a,Runnable done){
        ImageView image=new ImageView(a);
        image.setAdjustViewBounds(true);image.setMaxHeight((int)(a.getResources().getDisplayMetrics().heightPixels*.45));
        AlertDialog d=new AlertDialog.Builder(a).setTitle("إدارة سينمانا · الموبايل والكمبيوتر")
            .setMessage("جارٍ إنشاء رمز خاص…").setView(image)
            .setPositiveButton("تم",null).setNegativeButton("إنهاء كل الجلسات",null).create();
        Handler h=new Handler(Looper.getMainLooper());
        final String[] ref={""};
        Runnable end=d::dismiss;
        d.setOnDismissListener(ignore->{
            h.removeCallbacks(end);
            if(!ref[0].isEmpty())cancel(a,ref[0]);
            if(!a.isDestroyed())sync(a,done);
        });
        d.show();
        d.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        d.getButton(-2).setOnClickListener(v->new AlertDialog.Builder(a).setMessage("تسجيل خروج كل الأجهزة من لوحة سينمانا؟")
            .setPositiveButton("إنهاء",(x,y)->IO.execute(()->{
                try{post(a,new JSONObject().put("op","reset"));a.runOnUiThread(()->{d.dismiss();Toast.makeText(a,"تم إنهاء الجلسات",0).show();});}
                catch(Exception e){a.runOnUiThread(()->Toast.makeText(a,"تعذر إنهاء الجلسات",0).show());}
            })).setNegativeButton("رجوع",null).show());
        IO.execute(()->{
            try{
                JSONObject response=post(a,new JSONObject().put("op","issue"));
                String code=response.getString("code"),key=response.getString("key");
                BitMatrix matrix=new MultiFormatWriter().encode(manage()+"#"+code,BarcodeFormat.QR_CODE,420,420);
                Bitmap qr=Bitmap.createBitmap(420,420,Bitmap.Config.RGB_565);
                for(int y=0;y<420;y++)for(int x=0;x<420;x++)qr.setPixel(x,y,matrix.get(x,y)?0xff001712:0xffffffff);
                a.runOnUiThread(()->{
                    if(!d.isShowing()){cancel(a,key);return;}
                    ref[0]=key;
                    d.setMessage("امسح الرمز أو افتح الرابط واكتب الكود خلال دقيقتين. لا تشاركه.\n‎"+manage()+"\nرمز لمرة واحدة   ‎"+code.substring(0,5)+"  "+code.substring(5));
                    image.setImageBitmap(qr);
                    h.postDelayed(end,118000);
                });
            }catch(Exception e){a.runOnUiThread(()->{if(d.isShowing())d.setMessage("تعذّر الاتصال بلوحة سينمانا. تأكد من الإنترنت وربط التلفزيون ثم أعد المحاولة.");});}
        });
        return d;
    }
    private static void cancel(Activity a,String key){
        IO.execute(()->{try{post(a,new JSONObject().put("op","cancel").put("key",key));}catch(Exception ignored){}});
    }
}
