package com.example.raven;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

/** Magnetometer + Accelerometer -> kompas, panah menunjuk ke tempat tujuan (bearing GPS). */
public class CompassActivity extends AppCompatActivity implements SensorEventListener {
    private SensorManager sm;
    private ImageView imgArrow;
    private TextView tvHeading;
    private float[] grav, geo;
    private boolean hasTarget = false;
    private float bearing = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_compass);
        imgArrow = findViewById(R.id.imgArrow);
        tvHeading = findViewById(R.id.tvHeading);
        TextView tvTarget = findViewById(R.id.tvTarget);
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);

        double myLat = getIntent().getDoubleExtra("myLat", 0), myLng = getIntent().getDoubleExtra("myLng", 0);
        if (getIntent().hasExtra("tLat") && getIntent().hasExtra("myLat")) {
            Location a = new Location("me"); a.setLatitude(myLat); a.setLongitude(myLng);
            Location t = new Location("t");
            t.setLatitude(getIntent().getDoubleExtra("tLat", 0)); t.setLongitude(getIntent().getDoubleExtra("tLng", 0));
            bearing = (a.bearingTo(t) + 360) % 360;
            hasTarget = true;
            tvTarget.setText("Menuju: " + getIntent().getStringExtra("tName"));
        } else {
            tvTarget.setText("Cari tempat lewat Chat AI dulu agar panah menunjuk tujuan.\nSementara panah menunjuk Utara.");
        }
    }

    private float[] lowPass(float[] in, float[] out) {
        if (out == null) return in.clone();
        for (int i = 0; i < in.length; i++) out[i] = out[i] + 0.15f * (in[i] - out[i]);
        return out;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) grav = lowPass(e.values, grav);
        if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) geo = lowPass(e.values, geo);
        if (grav == null || geo == null) return;
        float[] r = new float[9], o = new float[3];
        if (SensorManager.getRotationMatrix(r, null, grav, geo)) {
            SensorManager.getOrientation(r, o);
            float heading = (float) ((Math.toDegrees(o[0]) + 360) % 360);
            tvHeading.setText(((int) heading) + "\u00B0");
            imgArrow.setRotation(hasTarget ? bearing - heading : -heading);
        }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override protected void onResume() {
        super.onResume();
        sm.registerListener(this, sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME);
        sm.registerListener(this, sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD), SensorManager.SENSOR_DELAY_GAME);
    }
    @Override protected void onPause() { super.onPause(); sm.unregisterListener(this); }
}
