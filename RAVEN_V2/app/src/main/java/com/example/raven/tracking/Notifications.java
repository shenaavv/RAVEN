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

import com.example.raven.R;
import com.example.raven.ui.main.MainActivity;
import com.example.raven.util.Fmt;

/** Pembuat channel, notifikasi progres sesi, dan helper foreground service. */
public final class Notifications {

    public static final String CHANNEL_TRACKING = "raven_tracking";
    public static final String CHANNEL_RESULT = "raven_result";
    public static final int TRACKING_ID = 1001;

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

        NotificationChannel result = new NotificationChannel(
                CHANNEL_RESULT,
                context.getString(R.string.notification_channel_result),
                NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(result);
    }

    public static Notification tracking(Context context, TrackingState state) {
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(context, CHANNEL_TRACKING)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(TrackingState.labelFor(context, state.type))
                .setContentText(Fmt.distance(state.distanceM)
                        + " • " + Fmt.duration(state.durationSec)
                        + " • " + Fmt.pace(state.paceSecPerKm()))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pending)
                .build();
    }

    public static void finished(Context context, String title, String body) {
        Notification notification = new NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build();
        try {
            NotificationManagerCompat.from(context).notify(TRACKING_ID + 1, notification);
        } catch (SecurityException ignored) {
            // Izin notifikasi belum diberikan, tidak masalah.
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
