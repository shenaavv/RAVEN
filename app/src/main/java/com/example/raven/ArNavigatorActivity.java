package com.example.raven;

import android.Manifest;
import com.example.raven.sensors.HeadingProvider;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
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
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.common.util.concurrent.ListenableFuture;

/** AR Navigator: kamera live + panah ke tujuan, petunjuk belok, pin mengambang, dan deteksi sampai. */
public class ArNavigatorActivity extends AppCompatActivity implements HeadingProvider.Listener {
    private static final String EXTRA_NAME = "tName", EXTRA_LAT = "tLat", EXTRA_LNG = "tLng";
    private static final float PIN_DEG = 15f, HALF_FOV_DEG = 30f;
    private static final float ARRIVE_M = 20f, LEAVE_M = 35f;  // histeresis agar banner tidak berkedip

    private PreviewView preview;
    private View camDeniedBox, pinBox, tvCalibrate, tvArrived;
    private ImageView imgArrow;
    private TextView tvTarget, tvDistance, tvHint, btnGrantCam;

    private HeadingProvider heading;
    private FusedLocationProviderClient fused;
    private Location myLoc;
    private boolean hasTarget, arrived, camAskedOnce;
    private double tLat, tLng;
    private String tName;
    private float lastHeading = Float.NaN;

    private final ActivityResultLauncher<String> camPerm = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), ok -> { camAskedOnce = true; updateCamera(); });

    private final LocationCallback locCb = new LocationCallback() {
        @Override public void onLocationResult(@NonNull LocationResult r) {
            if (r.getLastLocation() != null) onLocation(r.getLastLocation());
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

        hasTarget = getIntent().hasExtra(EXTRA_LAT) && getIntent().hasExtra(EXTRA_LNG);
        tLat = getIntent().getDoubleExtra(EXTRA_LAT, 0);
        tLng = getIntent().getDoubleExtra(EXTRA_LNG, 0);
        tName = getIntent().getStringExtra(EXTRA_NAME);
        if (tName == null || tName.isEmpty()) tName = "Tujuan";

        tvTarget.setText(hasTarget ? tName : "Utara");
        ((TextView) findViewById(R.id.tvPinLabel)).setText(tName);
        tvDistance.setText(hasTarget ? getString(R.string.ar_wait_gps) : "");

        heading = new HeadingProvider(this, this);
        if (!heading.isSupported()) {
            imgArrow.setVisibility(View.GONE);
            tvHint.setText(R.string.ar_no_compass);
        } else if (!hasTarget) {
            tvHint.setText(R.string.ar_no_target);
        }

        fused = LocationServices.getFusedLocationProviderClient(this);
        findViewById(R.id.btnClose).setOnClickListener(v -> finish());
        btnGrantCam.setOnClickListener(v -> requestCamera());

        if (hasCameraPermission()) startCamera();
        else camPerm.launch(Manifest.permission.CAMERA);
    }

    @Override protected void onResume() {
        super.onResume();
        heading.start();
        startLocation();
        if (camDeniedBox.getVisibility() == View.VISIBLE && hasCameraPermission()) updateCamera(); // kembali dari Settings
    }

    @Override protected void onPause() {
        super.onPause();
        heading.stop();
        fused.removeLocationUpdates(locCb);
    }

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
            if (hasTarget) tvDistance.setText("Izin lokasi belum diberikan");
            return;
        }
        try {
            fused.getLastLocation().addOnSuccessListener(l -> { if (l != null && myLoc == null) onLocation(l); });
            fused.requestLocationUpdates(new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000).build(),
                locCb, Looper.getMainLooper());
        } catch (SecurityException ignored) {}
    }

    private void onLocation(Location l) {
        boolean first = myLoc == null;
        myLoc = l;
        if (first) heading.setLocation(l);
        if (!hasTarget) return;

        float d = NavMath.distance(l, tLat, tLng);
        tvDistance.setText(NavMath.distanceText(d) + " lagi");
        if (!arrived && d < ARRIVE_M) {
            arrived = true;
            vibrateOnce();
        } else if (arrived && d > LEAVE_M) {
            arrived = false;
        }
        tvArrived.setVisibility(arrived ? View.VISIBLE : View.GONE);
        if (!Float.isNaN(lastHeading)) render(lastHeading);
    }

    // ---------- Sensor arah ----------
    @Override public void onHeading(float deg) {
        lastHeading = deg;
        render(deg);
    }

    @Override public void onAccuracyLow(boolean low) {
        tvCalibrate.setVisibility(low ? View.VISIBLE : View.GONE);
    }

    private void render(float deg) {
        if (!hasTarget) {               // tanpa tujuan: panah ke Utara
            imgArrow.setRotation(-deg);
            pinBox.setVisibility(View.GONE);
            return;
        }
        if (myLoc == null) {
            tvHint.setText(R.string.ar_wait_gps);
            return;
        }
        float diff = NavMath.diff(NavMath.bearing(myLoc, tLat, tLng), deg);
        imgArrow.setRotation(diff);
        tvHint.setText(arrived ? getString(R.string.ar_arrived) : NavMath.hint(diff));

        boolean ahead = Math.abs(diff) < PIN_DEG && !arrived;
        pinBox.setVisibility(ahead ? View.VISIBLE : View.GONE);
        if (ahead) {
            float halfWidth = ((View) pinBox.getParent()).getWidth() / 2f;
            pinBox.setTranslationX(diff / HALF_FOV_DEG * halfWidth);
        }
    }

    private void vibrateOnce() {
        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(400);
    }
}
