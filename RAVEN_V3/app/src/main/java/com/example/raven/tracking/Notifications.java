package com.example.raven.tracking;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.ServiceCompat;

import com.example.raven.ui.main.MainActivity;
import com.example.raven.R;
import com.example.raven.util.Fmt;

/** Pembuat channel, notifikasi progres, dan helper foreground service. */
public final class Notifications {

    public static final String CHANNEL_TRACKING = "raven_tracking";
    public static final String CHANNEL_GAME = "raven_game";
    public static final String CHANNEL_EMERGENCY = "raven_emergency";
    public static final int TRACKING_ID = 1001;
    public static final int FALL_ID = 1003;

    private Notifications() {
    }

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel tracking = new NotificationChannel(
                CHANNEL_TRACKING,
                context.getString(R.string.notification_channel_tracking),
                NotificationManager.IMPORTANCE_LOW);
        tracking.setDescription(context.getString(R.string.notification_channel_tracking_desc));
        manager.createNotificationChannel(tracking);

        NotificationChannel game = new NotificationChannel(
                CHANNEL_GAME, "RAVEN", NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(game);

        NotificationChannel emergency = new NotificationChannel(
                CHANNEL_EMERGENCY,
                context.getString(R.string.notification_channel_emergency),
                NotificationManager.IMPORTANCE_HIGH);
        emergency.setDescription(context.getString(R.string.notification_channel_emergency_desc));
        manager.createNotificationChannel(emergency);
    }

    public static Notification tracking(Context context, TrackingState state) {
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(context, CHANNEL_TRACKING)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("RAVEN • " + state.type)
                .setContentText(Fmt.distance(state.distanceM)
                        + " • " + Fmt.duration(state.durationSec)
                        + " • " + Fmt.pace(state.paceSecPerKm()))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pending)
                .build();
    }

    public static void finished(Context context, String title, String body) {
        Notification notification = new NotificationCompat.Builder(context, CHANNEL_GAME)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build();
        try {
            NotificationManagerCompat.from(context).notify(TRACKING_ID + 1, notification);
        } catch (SecurityException ignored) {
            // Izin notifikasi belum diberikan — tidak masalah.
        }
    }

    /**
     * Peringatan jatuh saat aplikasi di background (sesi rekam): heads-up + full-screen intent
     * ke layar darurat. Ketukan pada notifikasi membuka layar yang sama.
     */
    public static void fallAlert(Context context, Intent emergencyIntent) {
        PendingIntent pending = PendingIntent.getActivity(
                context, FALL_ID, emergencyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(context.getString(R.string.notification_fall_title))
                .setContentText(context.getString(R.string.notification_fall_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setFullScreenIntent(pending, true)
                .build();
        try {
            NotificationManagerCompat.from(context).notify(FALL_ID, notification);
        } catch (SecurityException ignored) {
            // Izin notifikasi belum diberikan; layar darurat tetap dicoba dibuka langsung.
        }
    }

    public static void startForeground(Service service, Notification notification) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                : 0;
        ServiceCompat.startForeground(service, TRACKING_ID, notification, type);
    }

    public static void stopForeground(Service service) {
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }
}
