package com.jazzcash.notifier;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class PaymentNotificationListener extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // Notification-based detection disabled; PayVox detects payments strictly from SMS.
    }
}
