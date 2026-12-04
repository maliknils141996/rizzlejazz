package com.jazzcash.notifier;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class PermissionHelper {

    public static final int REQ_CODE_PERMISSIONS = 901;
    private static final String PREF_PERMS = "PayVoxPerms";
    private static final String KEY_SMS_ASKED = "sms_asked_once";

    public static boolean hasAllRequiredPermissions(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
            if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    public static void requestAppPermissions(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            List<String> perms = new ArrayList<>();
            if (activity.checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.RECEIVE_SMS);
            }
            if (activity.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_SMS);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    perms.add(Manifest.permission.POST_NOTIFICATIONS);
                }
            }

            if (!perms.isEmpty()) {
                activity.getSharedPreferences(PREF_PERMS, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_SMS_ASKED, true)
                        .apply();
                activity.requestPermissions(perms.toArray(new String[0]), REQ_CODE_PERMISSIONS);
            }
        }
    }

    /**
     * Option B Smart Flow:
     * 1. Tries native in-app Allow popup first (works directly on Android <= 12 & Play Store installs).
     * 2. If Android 13+ Restricted Settings blocks the popup, shows a 2-step Urdu guide and opens App Info directly.
     */
    public static void handleSmartSmsPermission(Activity activity) {
        if (hasAllRequiredPermissions(activity)) {
            Toast.makeText(activity, "SMS Permission pehle se Allow hai!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            SharedPreferences prefs = activity.getSharedPreferences(PREF_PERMS, Context.MODE_PRIVATE);
            boolean askedBefore = prefs.getBoolean(KEY_SMS_ASKED, false);
            boolean canShowRationale = activity.shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS);

            if (askedBefore && !canShowRationale) {
                showRestrictedSettingsGuide(activity);
                return;
            }
        }

        requestAppPermissions(activity);
    }

    public static void onPermissionResult(Activity activity) {
        if (hasAllRequiredPermissions(activity)) {
            Toast.makeText(activity, "SMS Permission Allow ho gayi! ✅", Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            boolean canShowRationale = activity.shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS);
            if (!canShowRationale) {
                showRestrictedSettingsGuide(activity);
            }
        }
    }

    public static void showRestrictedSettingsGuide(Activity activity) {
        String msg = "نئے موبائلز (Android 13+) میں سیکیورٹی کی وجہ سے SMS پرمیشن ایک بار سیٹنگ سے آن کرنی پڑتی ہے:\n\n"
                + "1️⃣ نیچے 'Open Settings' بٹن دبائیں۔\n"
                + "2️⃣ اوپر کونے میں 3 نقطے (⋮) دبا کر 'Allow restricted settings' پر کلک کریں۔\n"
                + "3️⃣ پھر Permissions → SMS → Allow کر دیں۔";

        new AlertDialog.Builder(activity)
                .setTitle("🔓 SMS پرمیشن آن کرنے کا آسان طریقہ")
                .setMessage(msg)
                .setPositiveButton("Open Settings (سیٹنگ کھولیں)", (d, w) -> openAppInfoSettings(activity))
                .setNegativeButton("Popup Dobara Try Karein", (d, w) -> requestAppPermissions(activity))
                .show();
    }

    public static void openAppInfoSettings(Activity activity) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
            Toast.makeText(activity, "Upar 3 dots (⋮) -> Allow restricted settings -> Permissions -> SMS Allow karein", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
