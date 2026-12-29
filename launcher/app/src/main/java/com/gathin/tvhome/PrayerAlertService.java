package com.gathin.tvhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/** A quiet, centred overlay over TV apps for ten seconds at prayer time. */
public final class PrayerAlertService extends Service {
    private static final String CHANNEL = "prayer_alert_silent";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private final java.util.ArrayDeque<String> queue=new java.util.ArrayDeque<>();
    private boolean showing;
    private View overlay;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "تنبيه الصلاة", NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder notice = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        boolean match=intent!=null && intent.getBooleanExtra("match",false);
        boolean tv=intent!=null&&intent.getBooleanExtra("tv",false);
        notice.setSmallIcon(R.mipmap.ic_launcher).setContentTitle(tv?"تذكير بالعرض":match?"تذكير بالمباراة":"حان وقت الصلاة")
                .setContentText(intent != null ? intent.getStringExtra("name") : "")
                .setOngoing(true).setDefaults(0).setSound(null);
        startForeground(411, notice.build());
        String message=intent==null?"":intent.getStringExtra("name");
        queue.addLast(match||tv?String.valueOf(message):"حان وقت صلاة "+message);
        if(!showing)next();
        return START_NOT_STICKY;
    }

    private void next(){
        hide();
        if(queue.isEmpty()){
            showing=false;
            stopForeground(true);
            stopSelf();
            return;
        }
        showing=true;
        String message=queue.removeFirst();
        if(Settings.canDrawOverlays(this))show(message);
        else Log.w("TvHomePrayer","Overlay permission missing");
        handler.postDelayed(this::next,10000L);
    }

    private void show(String name) {
        hide();
        windows = getSystemService(WindowManager.class);
        TextView text = new TextView(this);
        text.setText(name);
        text.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels*.83f));
        text.setTextColor(Color.WHITE);
        text.setTextSize(name.length()>55?23:30);
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(34), dp(22), dp(34), dp(22));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0062527);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(2), 0xFFE5BA73);
        text.setBackground(bg);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.CENTER;
        try {
            windows.addView(text, params);
            overlay = text;
            Log.i("SakinaReminder","Overlay shown");
        } catch (RuntimeException e) {
            Log.w("TvHomePrayer", "Could not show overlay", e);
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void hide() {
        if (overlay != null && windows != null) {
            windows.removeView(overlay);
            overlay = null;
        }
    }
    @Override public void onDestroy() { handler.removeCallbacksAndMessages(null); hide(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
