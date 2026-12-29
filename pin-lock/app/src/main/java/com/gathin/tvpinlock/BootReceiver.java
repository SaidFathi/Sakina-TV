package com.gathin.tvpinlock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        VideoFilter.resume(context);
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) || !PinStore.exists(context)) return;
        Log.i("TvPinLock", "Boot receiver found PIN");
        PinStore.armForBoot(context,true);
        if(PinStore.armed(context))PinLockService.lockNow();
    }
}
