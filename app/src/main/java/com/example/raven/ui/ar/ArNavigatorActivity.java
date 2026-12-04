package com.example.raven.ui.ar;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.raven.R;
import com.example.raven.sensors.HeadingProvider;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.common.util.concurrent.ListenableFuture;

/**
 * AR Navigator (View): kamera live + panah ke tujuan, petunjuk belok, pin mengambang, dan deteksi sampai.
 * Perhitungan arah/jarak/sampai ada di ArViewModel; Activity mengurus kamera, izin, GPS, dan sensor.
 */
public class ArNavigatorActivity extends AppCompatActivity implements HeadingProvider.Listener {
    private static final String EXTRA_NAME = "tName", EXTRA_LAT = "tLat", EXTRA_LNG = "tLng";
    private static final float HALF_FOV_DEG = 30f;

    private ArViewModel vm;
    private PreviewView preview;
    private View camDeniedBox, pinBox, tvCalibrate, tvArrived;
    private ImageView imgArrow;
    private TextView tvTarget, tvDistance, tvHint, btnGrantCam;

    private HeadingProvider heading;
    private FusedLocationProviderClient fused;
    private boolean camAskedOnce;

    private final ActivityResultLauncher<String> camPerm = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), ok -> { camAskedOnce = true; updateCamera(); });

    private final LocationCallback locCb = new LocationCallback() {
        @Override public void onLocationResult(@NonNull LocationResult r) {
            if (r.getLastLocation() != null && vm.onLocation(r.getLastLocation())) heading.setLocation(r.getLastLocation());
        }
    };

    public static Intent intent(Context ctx, String name, double lat, double lng) {
        return new Intent(ctx, ArNavigatorActivity.class)
            .putExtra(EXTRA_NAME, name).putExtra(EXTRA_LAT, lat).putExtra(EXTRA_LNG, lng);
    }

    /** Tanpa tujuan: panah menunjuk Utara. */
    public static Intent intent(Context ctx) { return new Intent(ctx, ArNavigatorActivity.class); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_ar);
        vm = new ViewModelProvider(this).get(ArViewModel.class);

        preview = findViewById(R.id.preview);
        camDeniedBox = findViewById(R.id.camDeniedBox);
        pinBox = findViewById(R.id.pinBox);
        tvCalibrate = findViewById(R.id.tvCalibrate);
        tvArrived = findViewById(R.id.tvArrived);
        imgArrow = findViewById(R.id.imgArrow);
        tvTarget = findViewById(R.id.tvTarget);
        tvDistance = findViewById(R.id.tvDistance);
        tvHint = findViewById(R.id.tvHint);
        btnGrantCam = findViewById(R.id.btnGrantCam);

        heading = new HeadingProvider(this, this);
        getLifecycle().addObserver(heading);
        heading.setLocation(vm.location()); // setelah layar diputar: koreksi deklinasi dari lokasi yang sudah ada

        Intent in = getIntent();
        vm.init(in.hasExtra(EXTRA_LAT) && in.hasExtra(EXTRA_LNG), in.getStringExtra(EXTRA_NAME),
            in.getDoubleExtra(EXTRA_LAT, 0), in.getDoubleExtra(EXTRA_LNG, 0), heading.isSupported());

        tvTarget.setText(vm.hasTarget() ? vm.targetName() : "Utara");
        ((TextView) findViewById(R.id.tvPinLabel)).setText(vm.targetName());

        fused = LocationServices.getFusedLocationProviderClient(this);
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        btnGrantCam.setOnClickListener(v -> requestCamera());

        vm.state().observe(this, this::render);
        vm.calibrate().observe(this, low -> tvCalibrate.setVisibility(Boolean.TRUE.equals(low) ? View.VISIBLE : View.GONE));
        vm.vibrate().observe(this, e -> { if (e.getIfNotHandled() != null) vibrateOnce(); });

        if (hasCameraPermission()) startCamera();
        else camPerm.launch(Manifest.permission.CAMERA);
    }

    @Override protected void onResume() {
        super.onResume();
        startLocation();
        if (camDeniedBox.getVisibility() == View.VISIBLE && hasCameraPermission()) updateCamera(); // kembali dari Settings
    }

    @Override protected void onPause() {
        super.onPause();
        fused.removeLocationUpdates(locCb);
    }

    // ---------- Render ----------
    private void render(ArViewModel.ArState s) {
        imgArrow.setVisibility(s.arrowVisible ? View.VISIBLE : View.GONE);
        if (s.arrowRotation != null) imgArrow.setRotation(s.arrowRotation);

        if (s.distanceText != null) tvDistance.setText(s.distanceText);
        else if (s.distanceRes != 0) tvDistance.setText(s.distanceRes);

        if (s.hintText != null) tvHint.setText(s.hintText);
        else if (s.hintRes != 0) tvHint.setText(s.hintRes);

        tvArrived.setVisibility(s.arrived ? View.VISIBLE : View.GONE);
        pinBox.setVisibility(s.pinVisible ? View.VISIBLE : View.GONE);
        if (s.pinVisible) {
            float halfWidth = ((View) pinBox.getParent()).getWidth() / 2f;
            pinBox.setTranslationX(s.pinDiff / HALF_FOV_DEG * halfWidth);
        }
    }

    // ---------- Sensor arah (diteruskan ke ViewModel) ----------
    @Override public void onHeading(float deg) { vm.onHeading(deg); }

    @Override public void onAccuracyLow(boolean low) { vm.onAccuracyLow(low); }

    // ---------- Kamera ----------
    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void updateCamera() {
        if (hasCameraPermission()) { camDeniedBox.setVisibility(View.GONE); startCamera(); }
        else camDeniedBox.setVisibility(View.VISIBLE);
    }

    private void requestCamera() {
        boolean permanentlyDenied = camAskedOnce && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        if (permanentlyDenied) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
        } else camPerm.launch(Manifest.permission.CAMERA);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview p = new Preview.Builder().build();
                p.setSurfaceProvider(preview.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, p);
            } catch (Exception e) {
                Log.e("RAVEN", "camera", e);
                camDeniedBox.setVisibility(View.VISIBLE);
                btnGrantCam.setVisibility(View.GONE);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    // ---------- Lokasi ----------
    private void startLocation() {
        boolean fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) {
            vm.onLocationPermissionMissing();
            return;
        }
        try {
            fused.getLastLocation().addOnSuccessListener(this, l -> {
                if (l != null && vm.location() == null && vm.onLocation(l)) heading.setLocation(l);
            });
            fused.requestLocationUpdates(new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000).build(),
                locCb, Looper.getMainLooper());
        } catch (SecurityException ignored) {}
    }

    private void vibrateOnce() {
        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(400);
    }
}
