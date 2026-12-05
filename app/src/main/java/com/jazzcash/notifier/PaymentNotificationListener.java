package com.jazzcash.notifier;

import android.app.Notification;
import android.content.ComponentName;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

public class PaymentNotificationListener extends NotificationListenerService {
    private static final String TAG = "PaymentNotification";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.d(TAG, "PayVox PaymentNotificationListener CONNECTED successfully!");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.w(TAG, "PayVox PaymentNotificationListener DISCONNECTED! Attempting rebind...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(new ComponentName(this, PaymentNotificationListener.class));
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        LicenseManager.checkBlacklistThrottled(this);
        if (!LicenseManager.isLicenseActive(this)) return;

        String pkg = sbn.getPackageName() != null ? sbn.getPackageName().toLowerCase() : "";

        // STRICTLY IGNORE SMS / Messaging / Chat apps (SmsReceiver handles all SMS directly!)
        if (pkg.isEmpty() ||
            pkg.contains("messaging") ||
            pkg.contains("mms") ||
            pkg.contains("sms") ||
            pkg.contains("whatsapp") ||
            pkg.contains("telegram") ||
            pkg.contains("dialer") ||
            pkg.contains("systemui")) {
            return;
        }

        // ONLY listen to actual Pakistani Banking & Wallet app packages
        String senderContext = detectBankAppPackage(pkg);
        if (senderContext == null) {
            return;
        }

        Notification notification = sbn.getNotification();
        Bundle extras = notification.extras;
        if (extras == null) return;

        String title = extras.getString(Notification.EXTRA_TITLE, "");
        CharSequence textChar = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence bigTextChar = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);

        String body = "";
        if (bigTextChar != null && bigTextChar.length() > 0) {
            body = bigTextChar.toString();
        } else if (textChar != null) {
            body = textChar.toString();
        }

        String messageContent = (body != null && !body.trim().isEmpty()) ? body.trim() : (title != null ? title.trim() : "");
        String fullContent = ((title != null ? title : "") + " " + (body != null ? body : "")).trim();
        String lowerContent = fullContent.toLowerCase();

        // Filter out non-financial system alerts (OTP, login, balance check, promos)
        if (lowerContent.isEmpty() ||
            lowerContent.contains("otp") ||
            lowerContent.contains("login") ||
            lowerContent.contains("verification code") ||
            lowerContent.contains("balance inquiry") ||
            lowerContent.contains("password") ||
            lowerContent.contains("downloading")) {
            return;
        }

        String txType = PaymentProcessor.detectTransactionType(fullContent);
        if (txType == null) {
            Log.d(TAG, "Ignoring non-financial app notification from " + pkg + ": " + fullContent);
            return;
        }

        Log.d(TAG, "Valid bank/wallet app (" + txType + ") notification from " + senderContext + " (" + pkg + "): " + messageContent);
        PaymentProcessor.processIncomingText(this, senderContext, messageContent, "notif");
    }

    private static String detectBankAppPackage(String pkg) {
        if (pkg.contains("mobilink") || pkg.contains("jazzcash")) return "8558";
        if (pkg.contains("telenor") || pkg.contains("easypaisa")) return "3737";
        if (pkg.contains("meezan")) return "8079";
        if (pkg.contains("alfalah")) return "2252";
        if (pkg.contains("alhabib") || pkg.contains("bahl")) return "alhabib";
        if (pkg.contains("hbl")) return "4250";
        if (pkg.contains("ubl")) return "8257";
        if (pkg.contains("mcb")) return "4722";
        if (pkg.contains("nbp")) return "nbp";
        if (pkg.contains("allied") || pkg.contains("abl")) return "allied";
        if (pkg.contains("faysal") || pkg.contains("fbl")) return "faysal";
        if (pkg.contains("askari") || pkg.contains("akbl")) return "askari";
        if (pkg.contains("bop")) return "bop";
        if (pkg.contains("jsbank") || pkg.contains("zindigi")) return "jsbank";
        if (pkg.contains("soneri")) return "soneri";
        if (pkg.contains("sadapay")) return "sadapay";
        if (pkg.contains("nayapay")) return "nayapay";
        if (pkg.contains("bankislami")) return "bankislami";
        if (pkg.contains("albaraka")) return "albaraka";
        if (pkg.contains("dib") || pkg.contains("dubaiislamic")) return "dib";
        if (pkg.contains("scb") || pkg.contains("standardchartered")) return "scb";
        return null;
    }
}
