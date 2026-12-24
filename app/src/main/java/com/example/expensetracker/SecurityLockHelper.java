package com.example.expensetracker;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class SecurityLockHelper {

    private static final String PREFS_NAME = "smart_khata_lock_prefs";
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_LOCK_ENABLED = "lock_enabled";

    public static boolean isLockEnabled(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_LOCK_ENABLED, false) && sp.getString(KEY_PIN_HASH, null) != null;
    }

    public static boolean setPin(Context context, String pin) {
        if (pin == null || pin.trim().length() < 4) return false;
        String hash = sha256(context.getPackageName() + ":" + pin.trim());
        if (hash == null) return false;

        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit()
                .putString(KEY_PIN_HASH, hash)
                .putBoolean(KEY_LOCK_ENABLED, true)
                .apply();
        return true;
    }

    public static boolean verifyPin(Context context, String pin) {
        if (pin == null) return false;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String savedHash = sp.getString(KEY_PIN_HASH, null);
        if (savedHash == null) return true;
        String inputHash = sha256(context.getPackageName() + ":" + pin.trim());
        return savedHash.equals(inputHash);
    }

    public static void disableLock(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        sp.edit().putBoolean(KEY_LOCK_ENABLED, false).apply();
    }

    private static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }
}