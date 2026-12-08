package com.example.raven.sensors;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Membungkus SensorManager untuk sesi olahraga:
 *  1. TYPE_STEP_COUNTER   -> jumlah langkah (akumulatif sejak boot)
 *  2. TYPE_ACCELEROMETER  -> intensitas gerak & deteksi guncangan
 *  3. TYPE_LIGHT          -> intensitas cahaya
 *  Ditambah GPS (LocationTracker).
 */
public class SensorHub {

    public static final float SHAKE_THRESHOLD = 2.6f;

    private final SensorManager sensorManager;

    public SensorHub(Context context) {
        this.sensorManager = (SensorManager) context.getApplicationContext()
                .getSystemService(Context.SENSOR_SERVICE);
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
}
