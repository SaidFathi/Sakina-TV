package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Recreate the next alarm after Android has cleared alarms on reboot. */
public final class PrayerBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && HomeWidgets.isEnabled(context)) {
            MatchReminder.restore(context);
            PendingResult pending = goAsync();
            PrayerSchedule.refresh(context, pending::finish);
        }
    }
}
