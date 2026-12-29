package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Starts the ten-second silent overlay, then arranges the next prayer. */
public final class PrayerAlertReceiver extends BroadcastReceiver {
    static final String ACTION_ALERT = "com.gathin.tvhome.PRAYER_ALERT";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_ALERT.equals(intent.getAction())) return;
        long due = intent.getLongExtra("at", 0);
        long late = System.currentTimeMillis() - due;
        if (HomeWidgets.isEnabled(context) && late >= -10_000L && late <= 120_000L) {
            Intent service = new Intent(context, PrayerAlertService.class)
                    .putExtra("name", intent.getStringExtra("name"));
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
            else context.startService(service);
        }
        if (HomeWidgets.isEnabled(context)) PrayerSchedule.refresh(context, null);
    }
}
