package com.gathin.tvpinlock;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class PinStore {
    private PinStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("pin", Context.MODE_PRIVATE);
    }

    static boolean exists(Context context) { return prefs(context).contains("hash"); }

    static boolean armed(Context context) { return prefs(context).getBoolean("armed", true); }

    static void arm(Context context, boolean value) { prefs(context).edit().putBoolean("armed", value).commit(); }

    // USER_UNLOCKED and BOOT_COMPLETED can arrive after the service is already connected.
    // A late broadcast must not undo a successful unlock for this boot.
    static void armForBoot(Context context,boolean bootBroadcast) {
        if(!exists(context))return;
        SharedPreferences p=prefs(context);
        int boot=android.provider.Settings.Global.getInt(context.getContentResolver(),
                android.provider.Settings.Global.BOOT_COUNT,-1);
        if(boot<0){
            if(bootBroadcast)arm(context,true);
            return;
        }
        int previous=p.getInt("bootNumber",-1);
        if(previous==boot)return;
        SharedPreferences.Editor edit=p.edit().putInt("bootNumber",boot);
        if(ViewingSession.newBoot(previous,boot,bootBroadcast))edit.putBoolean("armed",true);
        edit.commit();
    }

    static void set(Context context, String pin) {
        try {
            armForBoot(context,false);
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] hash = derive(pin, salt);
            boolean saved = prefs(context).edit()
                    .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putBoolean("armed", true).commit();
            if (!saved) throw new IllegalStateException("PIN could not be saved");
            Log.i("TvPinLock", "PIN saved");
        } catch (Exception e) { throw new IllegalStateException("PIN storage unavailable", e); }
    }

    static boolean verify(Context context, String pin) {
        try {
            SharedPreferences p = prefs(context);
            byte[] salt = Base64.decode(p.getString("salt", ""), Base64.NO_WRAP);
            byte[] hash = Base64.decode(p.getString("hash", ""), Base64.NO_WRAP);
            return salt.length == 16 && MessageDigest.isEqual(hash, derive(pin, salt));
        } catch (Exception e) { return false; }
    }

    static void clear(Context context) { prefs(context).edit().clear().commit(); }

    private static byte[] derive(String pin, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, 120_000, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        finally { spec.clearPassword(); }
    }
}
