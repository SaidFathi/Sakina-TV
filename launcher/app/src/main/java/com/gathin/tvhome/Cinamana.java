package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

final class Cinamana {
    static String BASE=CinaNames.BASE;
    static boolean enabled(){return !BASE.equals("https://cinamana.invalid/");}
    static synchronized void configure(Context context){
        if(enabled())return;
        try{
            java.io.File target=new java.io.File(context.getNoBackupFilesDir(),"cinema-origin");
            if(!target.exists()){
                java.io.File dir=context.getExternalFilesDir(null);
                if(dir==null)return;
                java.io.File temp=new java.io.File(dir,"cinema-origin.once");
                if(!temp.isFile()||temp.length()>300)return;
                String value=CinaNames.origin(new String(java.nio.file.Files.readAllBytes(temp.toPath()),java.nio.charset.StandardCharsets.US_ASCII).trim());
                if(value==null)return;
                java.nio.file.Files.write(target.toPath(),value.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                java.nio.file.Files.deleteIfExists(temp.toPath());
            }
            String value=CinaNames.origin(new String(java.nio.file.Files.readAllBytes(target.toPath()),java.nio.charset.StandardCharsets.US_ASCII));
            if(value!=null)BASE=CinaNames.BASE=value;
        }catch(java.io.IOException ignored){}
    }
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean busy=new AtomicBoolean();
    private static volatile long nextFetch;
    private static volatile Map<String,JSONObject> list=Collections.emptyMap();
    private static volatile JSONObject feed=new JSONObject();
    private static volatile Map<String,String> index=Collections.emptyMap();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("cinamana_v1",0);}
    static SharedPreferences choices(Context c){return c.getSharedPreferences("home_widget_choices",0);}
    static void invalidate(Activity a,Runnable done){
        prefs(a).edit().remove("last").apply();nextFetch=0;
        if(busy.get()){new Handler(Looper.getMainLooper()).postDelayed(()->{if(!a.isDestroyed())invalidate(a,done);},1200);return;}
        refresh(a,done);
    }
    static void refresh(Activity a,Runnable done){
        if(!enabled())return;
        if(SystemClock.elapsedRealtime()<nextFetch || !busy.compareAndSet(false,true))return;
        nextFetch=SystemClock.elapsedRealtime()+60000;
        SharedPreferences p=prefs(a);
        IO.execute(()->{
            try{
                if(list.isEmpty())try{load(p.getString("iptv",""),p.getString("feed",""));}catch(Exception ignored){}
                if(System.currentTimeMillis()-p.getLong("last",0)>600000 || list.isEmpty()){
                    String ip=EntertainmentFeed.readText(BASE+"data/iptv.json",160000);
                    String data=EntertainmentFeed.readText(BASE+"data/sakina.json",500000);
                    load(ip,data);
                    p.edit().putString("iptv",ip).putString("feed",data).putLong("last",System.currentTimeMillis()).apply();

                }
            }catch(Exception e){android.util.Log.w("SakinaCinema","Using cached directory "+e.getClass().getSimpleName());}
            finally{busy.set(false);a.runOnUiThread(()->{if(!a.isDestroyed()&&!a.isFinishing())done.run();});}
        });
    }
    private static void load(String ip,String raw)throws Exception{
        JSONArray rows=new JSONObject(ip).getJSONArray("channels");
        Map<String,JSONObject> map=new LinkedHashMap<>();
        for(int i=0;i<rows.length();i++){
            JSONObject c=rows.getJSONObject(i);
            if(c.optString("id").matches("[a-z0-9-]{1,60}") && !c.optString("name").isEmpty() && CinaNames.usable(c.optString("url")))
                map.put(c.getString("id"),c);
        }
        JSONObject g=new JSONObject(raw);
        JSONArray shows=g.getJSONArray("shows");
        Map<String,String> idx=new HashMap<>();
        for(int i=0;i<shows.length();i++){
            JSONArray item=shows.getJSONArray(i);
            String kind=item.optString(2);
            if(!kind.matches("full_film|full_series") || !item.optString(0).matches("[a-zA-Z0-9_-]{11}"))continue;
            String title=CinaNames.clean(item.optString(1));
            if(title.length()>=3)idx.putIfAbsent(kind+"|"+title,item.optString(0));
        }
        if(map.isEmpty())throw new IllegalArgumentException();
        list=map;feed=g;index=idx;
        android.util.Log.i("SakinaCinema","channels="+map.size()+" titles="+idx.size());
    }
    static String match(EntertainmentFeed.Item item){
        if(item==null)return "";
        if(item.url.startsWith(BASE)){
            String id=Uri.parse(item.url).getQueryParameter("watch");
            return id==null?"":id;
        }
        if(CinemaDesk.kids())return "";
        String kind=item.type.contains("فيلم")?"full_film":item.type.contains("مسلسل")?"full_series":"";
        String id=index.getOrDefault(kind+"|"+CinaNames.clean(item.title),"");
        return CinemaDesk.hidden(id)?"":id;
    }
    static String direct(EntertainmentFeed.Item item){
        if(item==null||item.start<=0||item.start>System.currentTimeMillis()||item.expired())return "";
        String id=CinaNames.station(item.genre);
        if(get(id)==null)return "";
        String on=now(id,false);
        return !on.isEmpty() && CinaNames.clean(on.substring(on.indexOf("·")+1)).equals(CinaNames.clean(item.title))?id:"";
    }
    static void browse(Activity a,String path){
        if(!enabled())return;
        String page=CinaNames.page(path);
        if(page==null){Toast.makeText(a,"رابط سينمانا غير صالح",0).show();return;}
        a.startActivity(new Intent(a,CinemaActivity.class).setData(Uri.parse(page)));
    }
    static JSONObject get(String id){return CinemaDesk.channel(id)?list.get(id):null;}
    static String url(String id){return "iptv.html?tv=1#ch="+Uri.encode(id);}
    static String now(String id,boolean next){
        JSONObject epg=feed.optJSONObject("epg");
        JSONArray rows=epg==null?null:epg.optJSONArray(id);
        long t=System.currentTimeMillis()/1000;
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject r=rows.optJSONObject(i);
            if(r==null || r.optLong("end")<=t || (r.optLong("start")>t)!=next)continue;
            return (next?"التالي "+ElCinema.clock.format(java.time.Instant.ofEpochSecond(r.optLong("start")))+" · ":"الآن · ")+r.optString("title");
        }
        return "";
    }
    static Set<String> stars(Context a){return new HashSet<>(prefs(a).getStringSet("stars",Collections.emptySet()));}
    static void saveStars(Context a,Set<String> ids){prefs(a).edit().putStringSet("stars",ids).apply();}
    static void recent(Context a,String id){
        List<String> ids=new ArrayList<>(Arrays.asList(prefs(a).getString("recent","").split(",")));
        ids.remove("");ids.remove(id);ids.add(0,id);
        prefs(a).edit().putString("recent",String.join(",",ids.subList(0,Math.min(10,ids.size())))).apply();
    }
    static void select(Activity a,String id){
        if(get(id)==null)return;
        choices(a).edit().putString("cina",id).apply();
        ((MainActivity)a).playCinema(id);
    }
    static void change(Activity a,String id,int offset){
        List<String> ids=new ArrayList<>(list.keySet());ids.removeIf(k->!CinemaDesk.channel(k));
        if(!ids.isEmpty())select(a,ids.get(Math.floorMod(ids.indexOf(id)+offset,ids.size())));
    }
    static void directory(Activity a,int tab){
        Set<String> fav=stars(a);
        List<String> ids=new ArrayList<>(),text=new ArrayList<>();
        JSONObject health=feed.optJSONObject("health");
        Collection<String> keys=tab==2?Arrays.asList(prefs(a).getString("recent","").split(",")):list.keySet();
        for(String key:keys){
            JSONObject c=get(key);
            if(c==null || (tab==1&&!fav.contains(key)))continue;
            String live=now(key,false),next=now(key,true);
            if(tab==3 && live.isEmpty() && next.isEmpty())continue;
            JSONObject info=health==null?null:health.optJSONObject(key);
            boolean fail=info!=null && !info.optBoolean("ok") && System.currentTimeMillis()/1000-feed.optLong("checked")<7200;
            ids.add(key);
            text.add((fav.contains(key)?"★ ":"")+c.optString("name")+(fail?" · تعذّر الفحص":"")+
                    (live.isEmpty()?"":"   "+live)+(next.isEmpty()?"":"   "+next));
        }
        if(ids.isEmpty()){Toast.makeText(a,list.isEmpty()?"جارٍ تحميل الدليل، جرّب مجدداً":"لا توجد عناصر هنا الآن",0).show();return;}
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("سينمانا · OK للمشاهدة · ضغط مطوّل للمفضلة")
            .setItems(text.toArray(new String[0]),(d,n)->select(a,ids.get(n)))
            .setNegativeButton("رجوع",null).setNeutralButton("الدليل المصوّر",(d,n)->browse(a,"iptv.html?tv=1")).create();
        dialog.show();
        dialog.getListView().setOnItemLongClickListener((parent,v,pos,k)->{
            String id=ids.get(pos);
            if(!fav.add(id))fav.remove(id);
            saveStars(a,fav);dialog.dismiss();directory(a,tab);return true;
        });
    }
    static void menu(Activity a){
        if(!enabled())return;
        String[] labels={"إدارة سينمانا · QR","فيديوهاتي · الروابط المحفوظة","هوليوود · مترجم للعربية","القنوات المباشرة · "+list.keySet().stream().filter(CinemaDesk::channel).count(),"★ قنواتك المفضلة","آخر القنوات","يُعرض الآن والتالي","جديد سينمانا","أكمل المشاهدة","أفلام كاملة","المسلسلات والحلقات","قائمتي","دليل القنوات المصوّر","مسح آخر القنوات"};
        new AlertDialog.Builder(a).setTitle("سينمانا  •  سَكِينَة").setItems(labels,(d,n)->{
            if(n==0){((MainActivity)a).openDesk();return;}
            if(n==1){browse(a,"videos.html?tv=1");return;}
            if(n==2){browse(a,"hollywood.html?tv=1");return;}
            n-=3;
            if(n<4)directory(a,n);
            else if(n==9)browse(a,"iptv.html?tv=1");
            else if(n==10)prefs(a).edit().remove("recent").apply();
            else browse(a,"?tv=1&section="+new String[]{"all","resume","films","episodes","mine"}[n-4]);
        }).setNegativeButton("إغلاق",null).show();
    }
    static String phone(Context a){
        if(!enabled())return "";
        Set<String> fav=stars(a);
        StringBuilder h=new StringBuilder("<form method=post><h3>سينمانا · القنوات والمفضلة</h3><input type=hidden name=action value=cinema><select name=live><option value=''>اترك القناة الحالية</option>");
        for(Map.Entry<String,JSONObject> row:list.entrySet())h.append("<option value='").append(row.getKey()).append("'>").append(android.text.TextUtils.htmlEncode(row.getValue().optString("name"))).append("</option>");
        h.append("</select><details><summary>تعديل القنوات المفضلة</summary>");
        for(Map.Entry<String,JSONObject> row:list.entrySet())h.append("<label><input type=checkbox name='star_").append(row.getKey()).append("' ").append(fav.contains(row.getKey())?"checked":"").append("> ").append(android.text.TextUtils.htmlEncode(row.getValue().optString("name"))).append("</label>");
        return h.append("</details><button>حفظ واختيار القناة على الرئيسية</button><button name=play value=yes>حفظ وتشغيل القناة المختارة الآن</button><small>التشغيل الفوري ينهي جلسة الهاتف. لإضافة رابط خاص استخدم نموذج إضافة قناة أدناه.</small></form>").toString();
    }
    static void fromPhone(Context a,Map<String,String> form){
        if(list.isEmpty())throw new IllegalStateException();
        Set<String> ids=new HashSet<>();
        for(String id:list.keySet())if(form.containsKey("star_"+id))ids.add(id);
        saveStars(a,ids);
        String id=form.get("live");
        if(list.containsKey(id))choices(a).edit().putString("cina",id).apply();
    }
}
