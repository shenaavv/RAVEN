package com.example.raven.sensors;

import android.content.Context;
import com.example.raven.util.NavMath;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/**
 * Arah hadap perangkat terhadap Utara sejati, untuk mode AR (HP dipegang tegak).
 * - Pakai TYPE_ROTATION_VECTOR jika ada, kalau tidak accelerometer + magnetometer (low-pass).
 * - Arah = proyeksi horizontal dari (sumbu atas HP + arah kamera belakang). Saat HP tegak,
 *   arah kamera yang dominan; saat HP mendatar, arah atas HP yang dominan. Transisinya mulus.
 * - Koreksi deklinasi magnetik via GeomagneticField setelah lokasi diketahui.
 */
public class HeadingProvider implements SensorEventListener, DefaultLifecycleObserver {
    public interface Listener {
        void onHeading(float trueHeadingDeg);
        void onAccuracyLow(boolean low);
    }

    private static final float SENSOR_ALPHA = 0.15f;  // low-pass accel/mag
    private static final float ANGLE_ALPHA = 0.2f;    // low-pass sudut (melingkar)

    private final SensorManager sm;
    private final Sensor rotation, accel, magnet;
    private final Listener listener;
    private float[] grav, geo;
    private final float[] r = new float[9];
    private float declination = 0f, smoothed = Float.NaN;
    private boolean accuracyLow = false;

    public HeadingProvider(Context ctx, Listener listener) {
        this.listener = listener;
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        rotation = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accel = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnet = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    }

    /** False jika HP tidak punya magnetometer: arah ke Utara tidak bisa diketahui. */
    public boolean isSupported() { return magnet != null && (rotation != null || accel != null); }

    @Override public void onResume(@NonNull LifecycleOwner owner) { start(); }
    @Override public void onPause(@NonNull LifecycleOwner owner) { stop(); }

    public void start() {
        if (!isSupported()) return;
        if (rotation != null) sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_GAME);
        else sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME);
        // Magnetometer selalu didaftarkan: sumber data (mode fallback) sekaligus indikator kalibrasi.
        sm.registerListener(this, magnet, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() { if (sm != null) sm.unregisterListener(this); }

    public void setLocation(Location l) {
        if (l == null) return;
        declination = new GeomagneticField((float) l.getLatitude(), (float) l.getLongitude(),
            (float) l.getAltitude(), System.currentTimeMillis()).getDeclination();
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        int type = e.sensor.getType();
        if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            reportAccuracy(e.accuracy);
            if (rotation != null) return;              // hanya untuk akurasi
            geo = lowPass(e.values, geo);
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            grav = lowPass(e.values, grav);
        }

        if (type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(r, e.values);
        } else {
            if (grav == null || geo == null || !SensorManager.getRotationMatrix(r, null, grav, geo)) return;
        }

        // Kolom matriks = sumbu perangkat dalam koordinat dunia (East, North, Up).
        // Atas HP = (r[1], r[4]); kamera belakang = −Z = (−r[2], −r[5]).
        float east = r[1] - r[2], north = r[4] - r[5];
        if (east * east + north * north < 1e-4f) return;
        float magnetic = (float) Math.toDegrees(Math.atan2(east, north));
        float heading = (magnetic + declination + 360f) % 360f;

        if (Float.isNaN(smoothed)) smoothed = heading;
        else smoothed = (smoothed + ANGLE_ALPHA * NavMath.normalize(heading - smoothed) + 360f) % 360f;
        listener.onHeading(smoothed);
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) {
        // Hanya magnetometer: akurasi rotation vector tidak konsisten antar vendor.
        if (s.getType() == Sensor.TYPE_MAGNETIC_FIELD) reportAccuracy(accuracy);
    }

    private void reportAccuracy(int accuracy) {
        boolean low = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW;
        if (low != accuracyLow) { accuracyLow = low; listener.onAccuracyLow(low); }
    }

    private static float[] lowPass(float[] in, float[] out) {
        if (out == null) return in.clone();
        for (int i = 0; i < in.length; i++) out[i] = out[i] + SENSOR_ALPHA * (in[i] - out[i]);
        return out;
    }
}
