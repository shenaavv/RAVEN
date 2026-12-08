package com.example.raven.ui;

import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.raven.RavenApp;
import com.example.raven.R;
import com.example.raven.sensors.SensorHub;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.example.raven.ui.emergency.EmergencySettingsActivity;
import com.example.raven.data.LocationRepository;

import java.util.Locale;

/**
 * Dashboard sensor: menampilkan pembacaan langsung dari 5 sensor.
 * Listener dipasang di onResume dan dilepas di onPause agar hemat baterai.
 */
public class SensorsFragment extends Fragment {

    private GameViewModel viewModel;
    private SensorHub sensors;

    private TextView tvGps;
    private TextView tvGpsDetail;
    private TextView tvSteps;
    private TextView tvAccel;
    private TextView tvLight;
    private TextView tvLightHint;
    private TextView tvCompass;

    private final SensorEventListener stepListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (tvSteps != null) {
                tvSteps.setText(((int) event.values[0]) + " langkah");
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final SensorEventListener accelListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (tvAccel != null) {
                tvAccel.setText(String.format(Locale.US, "%.2f m/s²", SensorHub.magnitude(event)));
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final SensorEventListener lightListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (tvLight == null || tvLightHint == null) {
                return;
            }
            float lux = event.values[0];
            tvLight.setText(((int) lux) + " lux");
            if (lux < 20) {
                tvLightHint.setText("Gelap — pakai pakaian reflektif.");
            } else if (lux < 500) {
                tvLightHint.setText("Cahaya redup, nyaman untuk lari.");
            } else {
                tvLightHint.setText("Terang — jangan lupa tabir surya.");
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final SensorEventListener compassListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (tvCompass == null) {
                return;
            }
            float azimuth = SensorHub.azimuth(event);
            tvCompass.setText(String.format(Locale.US, "%.0f° • %s", azimuth, SensorHub.direction(azimuth)));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    public SensorsFragment() {
        super(R.layout.fragment_sensors);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GameViewModel.class);
        sensors = ((RavenApp) requireActivity().getApplication()).getSensors();

        tvGps = view.findViewById(R.id.tv_sensor_gps);
        tvGpsDetail = view.findViewById(R.id.tv_sensor_gps_detail);
        tvSteps = view.findViewById(R.id.tv_sensor_steps);
        tvAccel = view.findViewById(R.id.tv_sensor_accel);
        tvLight = view.findViewById(R.id.tv_sensor_light);
        tvLightHint = view.findViewById(R.id.tv_sensor_light_hint);
        tvCompass = view.findViewById(R.id.tv_sensor_compass);

        TextView report = view.findViewById(R.id.tv_sensor_report);
        report.setText(sensors.report());

        // Keselamatan: deteksi jatuh (FallDetector lewat SensorHub), kontak darurat, dan simulasi.
        TextView safety = view.findViewById(R.id.tv_safety_status);
        safety.setText(sensors.supportsFallDetection()
                ? R.string.safety_fall_detection
                : R.string.safety_fall_no_accel);
        view.findViewById(R.id.btn_emergency_settings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), EmergencySettingsActivity.class)));
        view.findViewById(R.id.btn_simulate_fall).setOnClickListener(v ->
                startActivity(EmergencyActivity.intent(requireContext(),
                        EmergencyActivity.REASON_SIMULATION, LocationRepository.get().last())));

        viewModel.currentLocation().observe(getViewLifecycleOwner(), location -> {
            if (location == null) {
                tvGps.setText("Menunggu sinyal GPS…");
                tvGpsDetail.setText("");
                return;
            }
            tvGps.setText(String.format(Locale.US, "Lat %.6f • Lng %.6f", location[0], location[1]));
            tvGpsDetail.setText("Mengecek zona rebutan di sekitar posisimu…");
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        sensors.register(Sensor.TYPE_STEP_COUNTER, stepListener);
        sensors.register(Sensor.TYPE_ACCELEROMETER, accelListener);
        sensors.register(Sensor.TYPE_LIGHT, lightListener);
        sensors.register(Sensor.TYPE_ROTATION_VECTOR, compassListener);
        viewModel.startLocation();
    }

    @Override
    public void onPause() {
        sensors.unregister(stepListener);
        sensors.unregister(accelListener);
        sensors.unregister(lightListener);
        sensors.unregister(compassListener);
        super.onPause();
    }
}
