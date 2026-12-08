package com.example.raven.tracking;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.location.Location;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import com.example.raven.RavenApp;
import com.example.raven.sensors.FallDetector;
import com.example.raven.sensors.LocationTracker;
import com.example.raven.sensors.SensorHub;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.example.raven.util.Fmt;
import com.example.raven.util.Geo;

import java.util.ArrayList;

/**
 * Foreground service yang merekam sesi olahraga walaupun aplikasi
 * di-background-kan (pola yang sama dengan Strava).
 *
 * Memakai 4 sensor sekaligus: GPS, step counter, akselerometer, sensor cahaya.
 */
public class TrackingService extends Service {

    public static final String ACTION_START = "com.example.raven.action.START";
    public static final String ACTION_STOP = "com.example.raven.action.STOP";
    public static final String EXTRA_TYPE = "extra_type";

    public static void start(Context context, String type) {
        Intent intent = new Intent(context, TrackingService.class)
                .setAction(ACTION_START)
                .putExtra(EXTRA_TYPE, type);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, TrackingService.class).setAction(ACTION_STOP);
        ContextCompat.startForegroundService(context, intent);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    private SensorHub sensors;
    private LocationTracker locationTracker;
    private FallDetector fallDetector;
    private Runnable ticker;

    private Float stepBaseline;
    private double[] lastPoint;
    private float lastMagnitude;
    private long lastShakeAt;
    private long lastNotificationAt;
    private String sessionType = "RUN";

    // ------------------------------------------------------------------
    // Listener sensor
    // ------------------------------------------------------------------

    private final SensorEventListener stepListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float raw = event.values[0];
            if (stepBaseline == null) {
                stepBaseline = raw;
                return;
            }
            final int steps = (int) Math.max(0, raw - stepBaseline);
            TrackingManager.update(state -> state.steps = steps);
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final SensorEventListener accelListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float magnitude = SensorHub.magnitude(event);
            float previous = lastMagnitude;
            lastMagnitude = magnitude;
            if (previous > 0f && SensorHub.isShake(previous, magnitude)) {
                long now = System.currentTimeMillis();
                if (now - lastShakeAt > 350L) {
                    lastShakeAt = now;
                    TrackingManager.update(state -> state.shakeCount = state.shakeCount + 1);
                }
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final SensorEventListener lightListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            final float lux = event.values[0];
            TrackingManager.update(state -> state.lightLux = lux);
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final LocationTracker.Listener locationListener = this::onNewLocation;

    // ------------------------------------------------------------------
    // Siklus hidup service
    // ------------------------------------------------------------------

    @Override
    public void onCreate() {
        super.onCreate();
        sensors = new SensorHub(this);
        locationTracker = new LocationTracker(this);
        fallDetector = sensors.newFallDetector(this::onFallDetected);
        Notifications.createChannels(this);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Wajib memanggil startForeground secepat mungkin, termasuk untuk ACTION_STOP.
        Notifications.startForeground(this, Notifications.tracking(this, TrackingManager.current()));

        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            String type = intent.getStringExtra(EXTRA_TYPE);
            sessionType = type == null ? "RUN" : type;
            if (!TrackingManager.current().active) {
                beginSession();
            }
        } else if (ACTION_STOP.equals(action)) {
            finishSession();
        }
        return START_NOT_STICKY;
    }

    private void beginSession() {
        TrackingManager.start(sessionType);
        Notifications.startForeground(this, Notifications.tracking(this, TrackingManager.current()));

        stepBaseline = null;
        lastPoint = null;
        lastMagnitude = 0f;
        lastShakeAt = 0L;

        sensors.register(Sensor.TYPE_STEP_COUNTER, stepListener);
        sensors.register(Sensor.TYPE_ACCELEROMETER, accelListener);
        sensors.register(Sensor.TYPE_LIGHT, lightListener);
        locationTracker.start(locationListener);
        fallDetector.start();
        startTicker();
    }

    /** Jatuh saat sesi rekam: buka layar darurat (jika boleh) dan selalu tampilkan notifikasi peringatan. */
    private void onFallDetected() {
        double[] last = lastPoint;
        android.location.Location loc = null;
        if (last != null) {
            loc = new android.location.Location("tracking");
            loc.setLatitude(last[0]);
            loc.setLongitude(last[1]);
        }
        Intent intent = EmergencyActivity.intent(this, EmergencyActivity.REASON_FALL, loc)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notifications.fallAlert(this, intent);
        try {
            startActivity(intent);
        } catch (RuntimeException ignored) {
            // Android membatasi start Activity dari background; notifikasi di atas jadi jalurnya.
        }
    }

    private void startTicker() {
        stopTicker();
        ticker = new Runnable() {
            @Override
            public void run() {
                TrackingState state = TrackingManager.current();
                if (!state.active) {
                    return;
                }
                final long elapsed = (System.currentTimeMillis() - state.startTime) / 1000L;
                TrackingManager.update(s -> s.durationSec = elapsed);
                handler.postDelayed(this, 1000L);
            }
        };
        handler.postDelayed(ticker, 1000L);
    }

    private void stopTicker() {
        if (ticker != null) {
            handler.removeCallbacks(ticker);
            ticker = null;
        }
    }

    private void onNewLocation(Location location) {
        double lat = location.getLatitude();
        double lng = location.getLongitude();

        double added = 0.0;
        if (lastPoint != null) {
            double d = Geo.distanceMeters(lastPoint[0], lastPoint[1], lat, lng);
            if (d >= 2.0) {
                added = d;
            }
        }
        final boolean addPoint = lastPoint == null || added > 0.0;
        if (addPoint) {
            lastPoint = new double[]{lat, lng};
        }

        final double addedMeters = added;
        final double pointLat = lat;
        final double pointLng = lng;

        TrackingManager.update(state -> {
            state.distanceM += addedMeters;
            if (addPoint) {
                state.points.add(new double[]{pointLat, pointLng});
            }
        });
        maybeUpdateNotification();
    }

    private void maybeUpdateNotification() {
        long now = System.currentTimeMillis();
        if (now - lastNotificationAt < 3000L) {
            return;
        }
        lastNotificationAt = now;
        try {
            Notifications.startForeground(this, Notifications.tracking(this, TrackingManager.current()));
        } catch (RuntimeException ignored) {
            // Abaikan: notifikasi hanya informasi progres.
        }
    }

    // ------------------------------------------------------------------
    // Akhir sesi
    // ------------------------------------------------------------------

    private void finishSession() {
        stopTicker();
        sensors.unregister(stepListener);
        sensors.unregister(accelListener);
        sensors.unregister(lightListener);
        locationTracker.stop();
        fallDetector.stop();

        TrackingState state = TrackingManager.current();
        if (!state.active) {
            Notifications.stopForeground(this);
            stopSelf();
            return;
        }

        TrackingManager.update(s -> s.active = false);
        final long endTime = System.currentTimeMillis();
        final ArrayList<double[]> route = new ArrayList<>(state.points);
        final TrackingService service = this;

        ((RavenApp) getApplication()).getRepository().saveActivity(
                state.type,
                state.startTime,
                endTime,
                state.distanceM,
                state.durationSec,
                state.steps,
                route,
                record -> {
                    Notifications.finished(service,
                            "Sesi " + record.type + " tersimpan",
                            Fmt.distance(record.distanceM) + " • +" + record.xpEarned + " XP • +" + record.coinsEarned + " koin");
                    TrackingManager.notifyMessage(
                            "Sesi selesai! " + Fmt.distance(record.distanceM) + " • +" + record.xpEarned + " XP");
                    Notifications.stopForeground(service);
                    service.stopSelf();
                });
    }

    @Override
    public void onDestroy() {
        stopTicker();
        if (sensors != null) {
            sensors.unregister(stepListener);
            sensors.unregister(accelListener);
            sensors.unregister(lightListener);
        }
        if (locationTracker != null) {
            locationTracker.stop();
        }
        if (fallDetector != null) {
            fallDetector.stop();
        }
        super.onDestroy();
    }
}
