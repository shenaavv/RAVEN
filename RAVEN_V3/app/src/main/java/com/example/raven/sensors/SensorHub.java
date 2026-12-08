package com.example.raven.sensors;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Membungkus SensorManager menjadi helper sederhana.
 *
 * Sensor yang dipakai:
 *  1. TYPE_STEP_COUNTER   -> jumlah langkah (akumulatif sejak boot)
 *  2. TYPE_ACCELEROMETER  -> intensitas gerak & deteksi guncangan
 *  3. TYPE_LIGHT          -> intensitas cahaya (rekomendasi waktu lari)
 *  4. TYPE_ROTATION_VECTOR-> kompas / azimuth
 *  Ditambah GPS (FusedLocationProviderClient) = 5 sumber data sensor.
 */
public class SensorHub {

    public static final float SHAKE_THRESHOLD = 2.6f;

    private final Context appContext;
    private final SensorManager sensorManager;

    public SensorHub(Context context) {
        this.appContext = context.getApplicationContext();
        this.sensorManager = (SensorManager) context.getApplicationContext()
                .getSystemService(Context.SENSOR_SERVICE);
    }

    public boolean has(int sensorType) {
        return sensorManager != null && sensorManager.getDefaultSensor(sensorType) != null;
    }

    /** Deteksi jatuh memakai akselerometer. */
    public boolean supportsFallDetection() {
        return has(Sensor.TYPE_ACCELEROMETER);
    }

    /** Detektor jatuh baru; pemanggil yang mengatur start()/stop() atau mendaftarkannya sebagai lifecycle observer. */
    public FallDetector newFallDetector(FallDetector.Listener listener) {
        return new FallDetector(appContext, listener);
    }

    public String report() {
        StringBuilder sb = new StringBuilder();
        sb.append(has(Sensor.TYPE_STEP_COUNTER) ? "Pedometer OK " : "Pedometer - ");
        sb.append(has(Sensor.TYPE_ACCELEROMETER) ? "• Akselerometer OK " : "• Akselerometer - ");
        sb.append(has(Sensor.TYPE_LIGHT) ? "• Cahaya OK " : "• Cahaya - ");
        sb.append(has(Sensor.TYPE_ROTATION_VECTOR) ? "• Kompas OK " : "• Kompas - ");
        sb.append(supportsFallDetection() ? "• Deteksi jatuh OK" : "• Deteksi jatuh -");
        return sb.toString();
    }

    /** @return true bila sensor tersedia dan listener terpasang. */
    public boolean register(int sensorType, SensorEventListener listener) {
        if (sensorManager == null) {
            return false;
        }
        Sensor sensor = sensorManager.getDefaultSensor(sensorType);
        if (sensor == null) {
            return false;
        }
        return sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI);
    }

    public void unregister(SensorEventListener listener) {
        if (sensorManager != null) {
            sensorManager.unregisterListener(listener);
        }
    }

    /** Panjang vektor akselerasi (m/s²). */
    public static float magnitude(SensorEvent event) {
        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public static boolean isShake(float previousMagnitude, float currentMagnitude) {
        return Math.abs(currentMagnitude - previousMagnitude) > SHAKE_THRESHOLD;
    }

    /** Azimuth perangkat dalam derajat (0–360). */
    public static float azimuth(SensorEvent event) {
        float[] rotation = new float[9];
        float[] orientation = new float[3];
        SensorManager.getRotationMatrixFromVector(rotation, event.values);
        SensorManager.getOrientation(rotation, orientation);
        float degrees = (float) Math.toDegrees(orientation[0]);
        return degrees < 0 ? degrees + 360f : degrees;
    }

    /** Arah mata angin dari azimuth. */
    public static String direction(float azimuth) {
        if (azimuth < 22.5f || azimuth >= 337.5f) return "Utara";
        if (azimuth < 67.5f) return "Timur Laut";
        if (azimuth < 112.5f) return "Timur";
        if (azimuth < 157.5f) return "Tenggara";
        if (azimuth < 202.5f) return "Selatan";
        if (azimuth < 247.5f) return "Barat Daya";
        if (azimuth < 292.5f) return "Barat";
        return "Barat Laut";
    }
}
