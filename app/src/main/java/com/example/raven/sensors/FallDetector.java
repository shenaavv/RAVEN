package com.example.raven.sensors;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/**
 * Deteksi jatuh berbasis accelerometer dengan mesin status untuk menekan false positive:
 * IDLE --(benturan > ~3g)--> SETTLE (abaikan pantulan) --> STILL (HP harus relatif diam) --> jatuh.
 * Guncangan biasa (HP dikocok, dilempar ke kasur lalu diambil lagi) tidak lolos tahap STILL.
 * Lifecycle observer: sensor aktif otomatis saat layar pemilik di-resume, berhenti saat di-pause.
 * Event jatuh dikirim lewat Listener; pemilik layar yang memutuskan tindakan (buka layar darurat).
 */
public class FallDetector implements SensorEventListener, DefaultLifecycleObserver {
    public interface Listener { void onFall(); }

    private static final float G = SensorManager.GRAVITY_EARTH;
    private static final float IMPACT = 3f * G;          // ~29.4 m/s²
    private static final float STILL_TOLERANCE = 1.5f;    // |mag - g| maksimum saat diam
    private static final float STILL_MAX_STD = 0.6f;      // simpangan baku maksimum saat diam
    private static final long SETTLE_MS = 500;
    private static final long STILL_MS = 2500;
    private static final long COOLDOWN_MS = 30_000;

    private enum State { IDLE, SETTLE, STILL }

    private final SensorManager sm;
    private final Listener listener;
    private State state = State.IDLE;
    private long stateStart, lastTrigger = -COOLDOWN_MS;
    private double sum, sumSq;
    private int n;

    public FallDetector(Context ctx, Listener listener) {
        this.sm = (SensorManager) ctx.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
        this.listener = listener;
    }

    @Override public void onResume(@NonNull LifecycleOwner owner) { start(); }
    @Override public void onPause(@NonNull LifecycleOwner owner) { stop(); }

    public void start() {
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
        state = State.IDLE;
    }

    public void stop() {
        if (sm != null) sm.unregisterListener(this);
        state = State.IDLE;
    }

    /** Panggil saat alur darurat dimulai manual, agar sensor tidak memicu ulang sesaat setelahnya. */
    public void markTriggered() { lastTrigger = now(); state = State.IDLE; }

    @Override
    public void onSensorChanged(SensorEvent e) {
        float x = e.values[0], y = e.values[1], z = e.values[2];
        float mag = (float) Math.sqrt(x * x + y * y + z * z);
        long t = now();

        switch (state) {
            case IDLE:
                if (mag > IMPACT && t - lastTrigger > COOLDOWN_MS) enter(State.SETTLE, t);
                break;
            case SETTLE:
                if (t - stateStart >= SETTLE_MS) enter(State.STILL, t);
                break;
            case STILL:
                if (Math.abs(mag - G) > STILL_TOLERANCE) { state = State.IDLE; break; } // bergerak lagi
                sum += mag; sumSq += (double) mag * mag; n++;
                if (t - stateStart >= STILL_MS) {
                    double mean = sum / Math.max(1, n);
                    double std = Math.sqrt(Math.max(0, sumSq / Math.max(1, n) - mean * mean));
                    state = State.IDLE;
                    if (n >= 10 && std < STILL_MAX_STD) {
                        lastTrigger = t;
                        listener.onFall();
                    }
                }
                break;
        }
    }

    private void enter(State s, long t) {
        state = s; stateStart = t;
        sum = 0; sumSq = 0; n = 0;
    }

    private static long now() { return android.os.SystemClock.elapsedRealtime(); }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
