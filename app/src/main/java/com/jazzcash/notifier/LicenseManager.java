package com.jazzcash.notifier;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class LicenseManager {
    private static final String TAG = "LicenseManager";
    public static final String SECRET_SALT = "RIZZLE_MERCHANT_SECRET_KEY_2026_PK";
    public static final String BLACKLIST_URL = "https://payvox.shop/api/blacklist.php";

    private static final String PREF_NAME = "RizzleLicensePrefs";
    private static final String KEY_LICENSE = "active_license_key";
    private static final String KEY_EXPIRY = "license_expiry_time";
    private static final String KEY_LAST_SEEN = "last_clock_seen";
    private static final String KEY_BLACKLISTED = "is_device_blacklisted";
    private static final String KEY_LAST_BLACKLIST_CHECK = "last_blacklist_check";

    // Generate unique Device ID for this phone (e.g. PV-9A4B-88F1)
    public static String getDeviceId(Context context) {
        String androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (androidId == null || androidId.isEmpty()) {
            androidId = Build.SERIAL != null ? Build.SERIAL : "UNKNOWN99";
        }
        String clean = androidId.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (clean.length() < 8) {
            clean = (clean + "00000000").substring(0, 8);
        }
        return "PV-" + clean.substring(0, 4) + "-" + clean.substring(4, 8);
    }

    public static boolean isLicenseActive(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_BLACKLISTED, false)) {
            return false;
        }

        long expiry = prefs.getLong(KEY_EXPIRY, 0);
        long now = System.currentTimeMillis();

        // Anti Clock Tampering Check
        long lastSeen = prefs.getLong(KEY_LAST_SEEN, 0);
        if (now < (lastSeen - 3600000)) { // Clock set back more than 1 hour
            Log.w(TAG, "Clock tampering detected!");
            return false;
        }
        prefs.edit().putLong(KEY_LAST_SEEN, now).apply();

        return (expiry > now);
    }

    public static long getRemainingDays(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long expiry = prefs.getLong(KEY_EXPIRY, 0);
        long diff = expiry - System.currentTimeMillis();
        if (diff <= 0) return 0;
        return (diff / (1000L * 60 * 60 * 24)) + 1;
    }

    public static ValidationResult activateLicense(Context context, String inputKey) {
        if (inputKey == null) return new ValidationResult(false, "License key cannot be empty.");
        String rawKey = inputKey.trim();
        String upperKey = rawKey.toUpperCase(Locale.ROOT);

        // MASTER DEVELOPER / VIP TESTING KEYS (Works on ANY device for 10 years)
        if ("PV-MASTER-2026-VIP".equalsIgnoreCase(upperKey) || 
            "PV-MASTER-TEST-786".equalsIgnoreCase(upperKey) || 
            "PV-TEST-MASTER".equalsIgnoreCase(upperKey)) {
            long lifetimeExpiry = System.currentTimeMillis() + (3650L * 24 * 60 * 60 * 1000); // 10 years (3,650 days)
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString(KEY_LICENSE, upperKey)
                    .putLong(KEY_EXPIRY, lifetimeExpiry)
                    .putLong(KEY_LAST_SEEN, System.currentTimeMillis())
                    .putBoolean(KEY_BLACKLISTED, false)
                    .apply();

            return new ValidationResult(true, "👑 Master License Activated! (10 Years VIP Access)");
        }

        if (!upperKey.startsWith("PV-") && !upperKey.startsWith("RJ-")) {
            return new ValidationResult(false, "Invalid format. Key must start with PV-");
        }

        int firstDash = rawKey.indexOf('-');
        int lastDash = rawKey.lastIndexOf('-');
        if (firstDash == -1 || lastDash == -1 || firstDash == lastDash) {
            return new ValidationResult(false, "Invalid key structure.");
        }

        String payloadStr = rawKey.substring(firstDash + 1, lastDash).trim();
        String providedSig = rawKey.substring(lastDash + 1).trim().toUpperCase(Locale.ROOT);

        try {
            byte[] decodedBytes = null;

            // 1. Try Hex decode if payload is pure hexadecimal
            if (payloadStr.matches("^[0-9A-Fa-f]+$") && payloadStr.length() % 2 == 0) {
                try {
                    int len = payloadStr.length();
                    byte[] hexBytes = new byte[len / 2];
                    for (int i = 0; i < len; i += 2) {
                        hexBytes[i / 2] = (byte) ((Character.digit(payloadStr.charAt(i), 16) << 4)
                                             + Character.digit(payloadStr.charAt(i + 1), 16));
                    }
                    String testPayload = new String(hexBytes, StandardCharsets.UTF_8);
                    if (testPayload.contains("|")) {
                        decodedBytes = hexBytes;
                    }
                } catch (Exception ignored) {}
            }

            // 2. Fallback to standard / URL-safe Base64 decode
            if (decodedBytes == null) {
                String b64 = payloadStr.replace("-", "+").replace("_", "/");
                int mod = b64.length() % 4;
                if (mod == 2) b64 += "==";
                else if (mod == 3) b64 += "=";
                decodedBytes = Base64.decode(b64, Base64.DEFAULT);
            }

            String payload = new String(decodedBytes, StandardCharsets.UTF_8);

            String[] dataParts = payload.split("\\|");
            if (dataParts.length != 2) {
                return new ValidationResult(false, "Corrupt license data.");
            }

            String keyDeviceId = dataParts[0].trim();
            long expiryTime = Long.parseLong(dataParts[1].trim());

            // 1. Check Device ID match
            String myDeviceId = getDeviceId(context).replace("-", "").trim();
            String cleanKeyDevice = keyDeviceId.replace("-", "").trim();
            if (!myDeviceId.equalsIgnoreCase(cleanKeyDevice)) {
                return new ValidationResult(false, "This license is registered for a different device! (Key Device: " + keyDeviceId + ", Your Phone: " + getDeviceId(context) + ")");
            }

            // 2. Cryptographic HMAC Signature check
            String expectedSig = computeHmac(payload, SECRET_SALT);
            if (!expectedSig.equalsIgnoreCase(providedSig)) {
                return new ValidationResult(false, "Invalid cryptographic signature! Counterfeit key.");
            }

            // 3. Expiry Check
            if (expiryTime <= System.currentTimeMillis()) {
                return new ValidationResult(false, "This license key has already expired!");
            }

            // Activation Success -> Save to secure prefs
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString(KEY_LICENSE, rawKey)
                    .putLong(KEY_EXPIRY, expiryTime)
                    .putLong(KEY_LAST_SEEN, System.currentTimeMillis())
                    .putBoolean(KEY_BLACKLISTED, false)
                    .apply();

            return new ValidationResult(true, "License Activated Successfully! Welcome.");

        } catch (Exception e) {
            Log.e(TAG, "Activation failed: " + e.getMessage());
            return new ValidationResult(false, "Failed to verify key: " + e.getMessage());
        }
    }

    private static String computeHmac(String data, String key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKeySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(secretKeySpec);
        byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString().substring(0, 16).toUpperCase(Locale.ROOT);
    }

    public static boolean isDeviceBlacklisted(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_BLACKLISTED, false);
    }

    public static void checkBlacklistAsync(Context context) {
        checkBlacklistAsync(context, null);
    }

    public static void checkBlacklistThrottled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_LAST_BLACKLIST_CHECK, 0);
        if (System.currentTimeMillis() - last > 180000) { // every 3 minutes max in background
            checkBlacklistAsync(context, null);
        }
    }

    // Background Check for Blacklist (Anti-cheating & Old Phone Auto-Block)
    public static void checkBlacklistAsync(Context context, Runnable onBlockedCallback) {
        new Thread(() -> {
            try {
                URL url = new URL(BLACKLIST_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);

                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder jsonStr = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) jsonStr.append(line);
                    reader.close();

                    SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                    prefs.edit().putLong(KEY_LAST_BLACKLIST_CHECK, System.currentTimeMillis()).apply();

                    JSONObject obj = new JSONObject(jsonStr.toString());
                    JSONArray blocked = obj.optJSONArray("blocked_devices");
                    boolean isBlockedNow = false;
                    if (blocked != null) {
                        String myDev = getDeviceId(context).replace("-", "");
                        for (int i = 0; i < blocked.length(); i++) {
                            String bDev = blocked.getString(i).replace("-", "");
                            if (myDev.equalsIgnoreCase(bDev)) {
                                isBlockedNow = true;
                                break;
                            }
                        }
                    }

                    if (isBlockedNow) {
                        // Blacklist match! Permanently wipe license on this device!
                        prefs.edit()
                                .putBoolean(KEY_BLACKLISTED, true)
                                .putLong(KEY_EXPIRY, 0)
                                .apply();
                        Log.w(TAG, "Device permanently blacklisted by payvox.shop!");
                        if (onBlockedCallback != null) {
                            onBlockedCallback.run();
                        }
                    } else if (prefs.getBoolean(KEY_BLACKLISTED, false)) {
                        // Unblocked by admin
                        prefs.edit().putBoolean(KEY_BLACKLISTED, false).apply();
                    }
                }
                conn.disconnect();
            } catch (Exception e) {
                // Offline is fine, fails silently
            }
        }).start();
    }

    public static class ValidationResult {
        public final boolean success;
        public final String message;

        public ValidationResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }
}
