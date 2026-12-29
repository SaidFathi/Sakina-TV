package com.gathin.tvpinlock;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public final class PinLockService extends AccessibilityService {
    private static PinLockService instance;
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!PinStore.exists(context)) return;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                Log.i("TvPinLock","Screen off; next wake requires PIN");
                if(appGate)hide();
                family.reset();
                PinStore.arm(context, true);
            }
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) show();
            if (Intent.ACTION_USER_UNLOCKED.equals(intent.getAction())) {
                PinStore.armForBoot(context,false);
                show();
            }
        }
    };
    private Family family;
    private boolean appGate;
    private final Runnable usage=new Runnable(){
        public void run(){
            if(overlay==null && family!=null && getSystemService(android.os.PowerManager.class).isInteractive()
                    && family.blocked(true)) showGate(true);
            handler.postDelayed(this,15000);
        }
    };
    private WindowManager windows;
    private View overlay;
    private PinPad pad;
    private int failures;
    private long blockedUntil;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static void lockNow() {
        PinLockService service = instance;
        if (service != null && PinStore.exists(service)) {
            PinStore.arm(service, true);
            service.show();
        }
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if(instance==this && windows!=null){show();return;}
        instance = this;
        family=new Family(this);
        VideoFilter.resume(this);
        handler.removeCallbacks(usage);
        handler.postDelayed(usage,15000);
        windows = getSystemService(WindowManager.class);
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_UNLOCKED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, filter);
        boolean hasPin = PinStore.exists(this);
        Log.i("TvPinLock", "Service connected; PIN configured=" + hasPin);
        if (hasPin) {
            PinStore.armForBoot(this,false);
            show();
        } else handler.postDelayed(() -> {
            Log.i("TvPinLock", "Delayed PIN configured=" + PinStore.exists(this));
            if (PinStore.exists(this)) {
                PinStore.armForBoot(this,false);
                show();
            }
        }, 5000);
    }

    private void show() {
        if (!PinStore.exists(this) || !PinStore.armed(this)) return;
        if(appGate)hide();
        if(overlay==null)showGate(false);
    }
    private void showGate(boolean appOnly){
        if(overlay!=null||!PinStore.exists(this))return;
        appGate=appOnly;
        String prompt=appOnly?family.reason().label+" · الرقم أو رجوع للخروج":"أدخل رقم PIN لفتح التلفاز";
        pad = new PinPad(this,prompt,this::unlock);
        pad.blockBack();
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.CENTER;
        try {
            windows.addView(pad, params);
            overlay = pad;
            Log.i("TvPinLock","Prompt reason="+(appOnly?family.reason().name():"DEVICE"));
            pad.requestFocus();
        } catch (RuntimeException e) { Log.e("TvPinLock", "Lock overlay unavailable", e); }
    }

    private void unlock(String pin) {
        if (SystemClock.elapsedRealtime() < blockedUntil) { pad.clear(); pad.message("انتظر ٣٠ ثانية ثم حاول مجدداً"); return; }
        if (PinStore.verify(this, pin)) {
            failures = 0;
            if(appGate)family.granted();
            else PinStore.arm(this, false);
            hide();
            if(family.blocked(false)) showGate(true);
        } else {
            failures++;
            pad.clear();
            if (failures >= 5) {
                blockedUntil = SystemClock.elapsedRealtime() + 30_000;
                failures = 0;
                pad.message("محاولات كثيرة؛ انتظر ٣٠ ثانية");
            } else pad.message("رقم غير صحيح");
        }
    }

    private void hide() {
        if (overlay != null) {
            windows.removeView(overlay);
            overlay = null;
            pad = null;
            appGate=false;
        }
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        if (overlay == null) return false;
        int code = event.getKeyCode();
        if(appGate&&(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_HOME)){
            if(event.getAction()==KeyEvent.ACTION_UP)performGlobalAction(GLOBAL_ACTION_HOME);
            return true;
        }
        return code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_ALL_APPS
                || code == KeyEvent.KEYCODE_TV || code == KeyEvent.KEYCODE_TV_INPUT
                || code == KeyEvent.KEYCODE_SETTINGS;
    }

    // Window state events include notifications, player controls and volume overlays.
    // An activity component is the evidence of an app switch. No window content is read.
    private boolean activityWindow(String pkg,CharSequence value){
        if(value==null)return false;
        String name=value.toString();
        if(name.startsWith("."))name=pkg+name;
        if(name.isEmpty()||name.startsWith("android.widget.")||name.startsWith("android.view."))return false;
        try{
            getPackageManager().getActivityInfo(new ComponentName(pkg,name),0);
            return true;
        }catch(PackageManager.NameNotFoundException|SecurityException ignored){return false;}
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if(family==null||event.getPackageName()==null||event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        String pkg=event.getPackageName().toString();
        if(pkg.equals(getPackageName())||pkg.equals("android")||pkg.equals("com.android.systemui"))return;
        if(overlay!=null&&!appGate)return;
        if(!PinStore.exists(this)||PinStore.armed(this)||!getSystemService(android.os.PowerManager.class).isInteractive())return;
        boolean activity=activityWindow(pkg,event.getClassName());
        if(appGate){
            if(activity&&pkg.equals(Family.HOME)){family.reset();hide();}
            return;
        }
        // Some TV apps report only a custom view. Still enforce an explicit app restriction
        // at first entry even when Android cannot resolve its activity component.
        if(!ViewingSession.isEntry(activity,family.restricted(pkg),event.getClassName()))return;
        family.blocked(true);
        family.change(pkg);
        if(family.blocked(false))showGate(true);
    }
    @Override public void onInterrupt() {}
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(screen); } catch (IllegalArgumentException ignored) {}
        hide();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}
