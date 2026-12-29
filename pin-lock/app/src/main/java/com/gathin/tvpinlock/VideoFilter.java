package com.gathin.tvpinlock;

import android.app.*;
import android.content.*;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.widget.Toast;

/** A local sink. No sockets, packet inspection or forwarding. No INTERNET permission. */
public final class VideoFilter extends VpnService {
    private static final String TARGET="com.google.android.youtube.tv";
    private static final String FLAG="youtubeBlock";
    static final int REQUEST=71;
    private static volatile boolean active;
    private ParcelFileDescriptor tunnel;

    static boolean wanted(Context c){return Family.prefs(c).getBoolean(FLAG,false);}
    static String label(Context c){
        if(active)return "إنترنت YouTube محجوب  ·  السماح بالاتصال";
        return wanted(c)?"حجب YouTube متوقف  ·  إعادة المحاولة":"حجب الإنترنت عن YouTube فقط";
    }
    static void stop(Context c){
        Family.prefs(c).edit().putBoolean(FLAG,false).apply();
        c.stopService(new Intent(c,VideoFilter.class));
    }
    static void toggle(Activity a){
        boolean off=active;
        new AlertDialog.Builder(a).setTitle("إنترنت YouTube")
            .setMessage(off?"السماح لتطبيق YouTube بالاتصال بالإنترنت مجددًا؟":
              "يستخدم الحجب اتصال VPN محليًا لتطبيق YouTube وحده، ولا يرسل بيانات لخادم. قد يتوقف بث القنوات التي تفتح في YouTube. لا يعمل بالتزامن مع VPN آخر.")
            .setPositiveButton(off?"السماح":"حجب",(d,i)->{
                if(off){stop(a);Toast.makeText(a,"أُوقف الحجب",1).show();a.finish();return;}
                try{
                    Intent consent=VpnService.prepare(a);
                    if(consent!=null)a.startActivityForResult(consent,REQUEST);
                    else accepted(a,true);
                }catch(Exception e){Toast.makeText(a,"تعذر فتح موافقة النظام",1).show();Family.open(a);}
            }).setNegativeButton("رجوع",(d,i)->Family.open(a))
            .setOnCancelListener(d->Family.open(a)).show();
    }
    static void accepted(Activity a,boolean ok){
        if(ok && VpnService.prepare(a)==null){
            Family.prefs(a).edit().putBoolean(FLAG,true).apply();
            resume(a);a.finish();
        }else{
            Toast.makeText(a,"لم يُفعّل حجب الإنترنت",1).show();Family.open(a);
        }
    }
    static void resume(Context c){
        if(!wanted(c)||active)return;
        try{
            if(VpnService.prepare(c)==null)c.startForegroundService(new Intent(c,VideoFilter.class));
        }catch(Exception e){Log.w("SakinaFilter","Cannot resume "+e.getClass().getSimpleName());}
    }
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(!wanted(this)){stopSelf();return START_NOT_STICKY;}
        if(tunnel!=null)return START_STICKY;
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("family","حجب إنترنت YouTube",NotificationManager.IMPORTANCE_LOW));
            Notification n=new Notification.Builder(this,"family").setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("سَكِينَة  ·  حجب إنترنت YouTube").setContentText("التحكم من إعدادات الأطفال")
                .setOngoing(true).build();
            startForeground(37,n);
            if(VpnService.prepare(this)!=null)throw new SecurityException("Consent missing");
            Builder b=new Builder().setSession("سَكِينَة  ·  YouTube").setMtu(1500);
            // If this package disappears, abort. Never establish an unscoped VPN.
            b.addAllowedApplication(TARGET);
            b.addAddress("192.0.2.1",32).addAddress("2001:db8::1",128);
            b.addRoute("0.0.0.0",0).addRoute("::",0);
            tunnel=b.establish();
            if(tunnel==null)throw new IllegalStateException("Could not establish");
            active=true;
            Log.i("SakinaFilter","Local filter active for YouTube only");
            Toast.makeText(this,"تم حجب الإنترنت عن YouTube فقط",Toast.LENGTH_LONG).show();
            return START_STICKY;
        }catch(Exception e){
            Log.w("SakinaFilter","Filter inactive",e);
            Toast.makeText(this,"تعذر حجب الاتصال، راجع إعدادات الأطفال",1).show();
            stopSelf();return START_NOT_STICKY;
        }
    }
    @Override public void onRevoke(){
        Family.prefs(this).edit().putBoolean(FLAG,false).apply();
        super.onRevoke();
    }
    @Override public void onDestroy(){
        active=false;
        if(tunnel!=null)try{tunnel.close();}catch(java.io.IOException ignored){}
        tunnel=null;stopForeground(true);super.onDestroy();
    }
}