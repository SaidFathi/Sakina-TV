package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import fi.iki.elonen.NanoHTTPD;
import java.net.*;
import java.util.*;
import org.json.*;

final class PhonePanel extends NanoHTTPD {
    private final String key="/"+UUID.randomUUID();
    private final Activity app;
    private final String host;
    private volatile boolean active=true;
    private final Map<String,String> choices=new LinkedHashMap<>();
    private final Runnable refresh;
    private final SharedPreferences prefs,channels;
    private PhonePanel(Activity app,String host,Runnable refresh){
        super(host,0);this.app=app;this.host=host;this.refresh=refresh;
        prefs=app.getSharedPreferences("sakina",0);
        channels=app.getSharedPreferences("home_widget_choices",0);
        PackageManager pm=app.getPackageManager();
        for(ResolveInfo ri:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),0)){
            String pkg=ri.activityInfo.packageName;
            if(ri.activityInfo.exported&&!pkg.equals(app.getPackageName())&&!ShowcaseHome.hidden(pkg))
                choices.put(pkg,ri.loadLabel(pm).toString());
        }
    }
    static AlertDialog show(Activity app,Runnable refresh){
        PhonePanel server=null;
        try{
            String address=null;
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!n.isUp()||n.isLoopback()||!(n.getName().startsWith("wlan")||n.getName().startsWith("eth")))continue;
                for(InetAddress ip:Collections.list(n.getInetAddresses()))
                    if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())address=ip.getHostAddress();
            }
            if(address==null)throw new IllegalStateException();
            server=new PhonePanel(app,address,refresh);
            server.start(4000,true);
            final PhonePanel panel=server;
            String url="http://"+address+":"+panel.getListeningPort()+panel.key;
            BitMatrix matrix=new MultiFormatWriter().encode(url,BarcodeFormat.QR_CODE,420,420);
            Bitmap qr=Bitmap.createBitmap(420,420,Bitmap.Config.RGB_565);
            for(int y=0;y<420;y++)for(int x=0;x<420;x++)qr.setPixel(x,y,matrix.get(x,y)?0xff001712:0xffffffff);
            ImageView image=new ImageView(app);image.setImageBitmap(qr);
            AlertDialog dialog=new AlertDialog.Builder(app).setTitle("إدارة سَكِينَة من الهاتف")
                .setMessage("امسح الرمز من هاتف على نفس شبكة المنزل. تنتهي الجلسة بإغلاق النافذة أو بعد ٥ دقائق.")
                .setView(image).setNegativeButton("إنهاء الجلسة",null).create();
            Runnable timeout=dialog::dismiss;
            Handler handler=new Handler(Looper.getMainLooper());
            dialog.setOnDismissListener(d->{handler.removeCallbacks(timeout);panel.closePanel();});
            dialog.show();handler.postDelayed(timeout,300000);return dialog;
        }catch(Exception e){
            if(server!=null)server.closePanel();
            Toast.makeText(app,"تعذّر الربط، تأكد من الاتصال بالشبكة المحلية",1).show();return null;
        }
    }
    private void closePanel(){
        active=false;
        new Thread(this::stop,"SakinaStop").start();
    }
    private static String esc(String value){return android.text.TextUtils.htmlEncode(value);}
    private String sportsForm(){
        SharedPreferences f=SportsSchedule.settings(app);
        Set<String> selected=f.getStringSet("selected",Collections.emptySet());
        StringBuilder h=new StringBuilder("<form method=post><input type=hidden name=action value=sports><h3>★ أهم المباريات</h3><p>اختياراتك تظهر أولًا مع استمرار عرض المباريات المهمة.</p>");
        for(int i=0;i<FootballFollows.GROUPS.length;i++){
            h.append("<details><summary>").append(FootballFollows.HEADINGS[i]).append("</summary>");
            for(String[] row:FootballFollows.GROUPS[i]){
                h.append("<label><input type=checkbox name=fav_").append(row[0]).append(selected.contains(row[0])?" checked":"")
                    .append("> ").append(esc(row[1]));
                if(i==2&&selected.contains(row[0])){
                    String club=System.currentTimeMillis()-f.getLong("at"+row[0],0)<604800000L?f.getString("team"+row[0],""):"";
                    h.append("<small>").append(club.isEmpty()?"بانتظار بيانات النادي":esc(club)).append("</small>");
                }
                h.append("</label>");
            }
            if(i<2){
                String key=i==0?"leagues":"clubs";
                h.append("<label>أسماء إضافية كما تظهر في الجدول<input maxlength=350 name=").append(key)
                    .append(" placeholder='افصل بين الأسماء بفاصلة' value='").append(esc(f.getString(key,""))).append("'></label>");
            }
            h.append("</details>");
        }
        return h.append("<small>نتابع مباريات نادي اللاعب حسب ESPN. المشاركة غير مؤكدة. افتح الصفحة مجددًا بعد الحفظ لمعرفة النادي. المواعيد حسب تغطية المصدر.</small><button>حفظ المتابعة</button></form>").toString();
    }
    @Override public synchronized Response serve(IHTTPSession session){
        if(!active||!session.getUri().equals(key)||!(host+":"+getListeningPort()).equals(session.getHeaders().get("host")))
            return newFixedLengthResponse(Response.Status.NOT_FOUND,"text/plain","404");
        String message="";
        try{
            if(session.getMethod()==Method.POST){
                if(!("http://"+host+":"+getListeningPort()).equals(session.getHeaders().get("origin"))||
                   session.getHeaders().containsKey("transfer-encoding")||
                   Integer.parseInt(session.getHeaders().get("content-length"))>8192||
                   !session.getHeaders().get("content-type").startsWith("application/x-www-form-urlencoded"))throw new Exception();
                session.parseBody(new HashMap<>());
                Map<String,String> form=session.getParms();
                if(!active)throw new Exception();
                if("cinema".equals(form.get("action")))Cinamana.fromPhone(app,form);
                else if("channel".equals(form.get("action"))){
                    String name=form.get("name").trim(),url=form.get("url").trim();
                    Uri parsed=Uri.parse(url);
                    if(name.isEmpty()||name.length()>45||url.length()>1200||!"https".equals(parsed.getScheme())||parsed.getHost()==null)throw new Exception();
                    JSONArray list=new JSONArray(channels.getString("channels","[]"));
                    if(list.length()==0)list.put(new JSONObject().put("name","العربي أخبار").put("url",HomeWidgets.DEFAULT_URL));
                    if(list.length()>=60)throw new Exception();
                    list.put(new JSONObject().put("name",name).put("url",url));
                    channels.edit().remove("cina").putString("channels",list.toString()).putInt("selected",list.length()-1).apply();
                }else if("sports".equals(form.get("action"))){
                    Set<String> selected=new HashSet<>();
                    for(String[][] group:FootballFollows.GROUPS)for(String[] row:group)
                        if(form.containsKey("fav_"+row[0]))selected.add(row[0]);
                    String leagues=form.getOrDefault("leagues","").trim(),clubs=form.getOrDefault("clubs","").trim();
                    if(leagues.length()>350||clubs.length()>350)throw new Exception();
                    SportsSchedule.settings(app).edit().putStringSet("selected",selected)
                        .putString("leagues",leagues).putString("clubs",clubs).apply();
                }else if("apps".equals(form.get("action"))){
                    LinkedHashSet<String> apps=new LinkedHashSet<>();
                    for(int n=0;n<6;n++)if(choices.containsKey(form.get("a"+n)))apps.add(form.get("a"+n));
                    prefs.edit().putString("apps",String.join(",",apps)).putBoolean("plain",form.containsKey("plain")).apply();
                }else throw new Exception();
                boolean play="cinema".equals(form.get("action")) && "yes".equals(form.get("play")) && Cinamana.get(form.get("live"))!=null;
                app.runOnUiThread(()->{
                    if(!active)return;
                    refresh.run();
                    if(play && !app.isFinishing() && !app.isDestroyed())((MainActivity)app).playFromPhone(form.get("live"));
                });
                Response ok=newFixedLengthResponse(Response.Status.REDIRECT,"text/plain","");
                ok.addHeader("Location",key+"?saved=1");return ok;
            }else if(session.getMethod()!=Method.GET)throw new Exception();
            if(session.getParms().containsKey("saved"))message="تم الحفظ على التلفزيون";
        }catch(Exception e){return newFixedLengthResponse(Response.Status.BAD_REQUEST,"text/plain; charset=utf-8","تعذر الحفظ. تحقق من البيانات ثم ارجع وحاول مجددًا.");}
        StringBuilder html=new StringBuilder("<!doctype html><html lang=ar dir=rtl><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>سَكِينَة TV</title><style>body{background:#031f1b;color:white;font:17px/1.6 system-ui;margin:auto;padding:20px;max-width:540px}h1,strong{color:#ffdb93}form{padding:16px;background:#0d352f;border-radius:18px;margin:18px 0}input,select,button{box-sizing:border-box;font:inherit;padding:10px;border:0;border-radius:10px;width:100%;margin:5px 0}button{background:#ffdb93;font-weight:bold}input[type=checkbox]{width:auto;accent-color:#f6cc80}details{background:#092a25;border-radius:12px;padding:12px;margin-bottom:10px}summary{cursor:pointer;color:#ffdb93;font-weight:bold}details label{display:block;padding:8px 0;border-bottom:1px solid #18433c}small{display:block;color:#c4d9d4}</style><h1>سَكِينَة TV</h1><strong>"+message+"</strong>"+Cinamana.phone(app)+sportsForm()+"<form method=post><h3>ترتيب المقترحات بعد التطبيقات الأخيرة</h3><input type=hidden name=action value=apps>");
        String[] prior=prefs.getString("apps","").split(",");
        for(int i=0;i<6;i++){
            html.append("<select name=a"+i+"><option value=''>تلقائي</option>");
            for(Map.Entry<String,String> entry:choices.entrySet())
                html.append("<option value='"+esc(entry.getKey())+"'"+(i<prior.length&&entry.getKey().equals(prior[i])?" selected":"")+">"+esc(entry.getValue())+"</option>");
            html.append("</select>");
        }
        html.append("<label><input type=checkbox name=plain "+(prefs.getBoolean("plain",false)?"checked":"")+"> خلفية زمردية ثابتة بدل صور الأعمال والصحراء</label><button>حفظ المظهر والتطبيقات</button></form><form method=post><h3>إضافة قناة مباشرة</h3><input type=hidden name=action value=channel><input required name=name maxlength=45 placeholder='اسم القناة'><input required name=url type=url dir=ltr placeholder='https://' maxlength=1200><button>إضافة واختيار القناة</button></form></html>");
        Response page=newFixedLengthResponse(Response.Status.OK,"text/html; charset=utf-8",html.toString());
        page.addHeader("Cache-Control","no-store");page.addHeader("Referrer-Policy","no-referrer");
        page.addHeader("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'");
        return page;
    }
}
