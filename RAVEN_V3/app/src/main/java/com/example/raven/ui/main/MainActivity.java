package com.example.raven.ui.main;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.raven.R;
import com.example.raven.data.LocationRepository;
import com.example.raven.sensors.FallDetector;
import com.example.raven.tracking.TrackingManager;
import com.example.raven.ui.CoachFragment;
import com.example.raven.ui.GameViewModel;
import com.example.raven.ui.HistoryFragment;
import com.example.raven.ui.HomeFragment;
import com.example.raven.ui.MapFragment;
import com.example.raven.ui.MissionsFragment;
import com.example.raven.ui.SensorsFragment;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.ArrayList;
import java.util.List;

/**
 * Satu Activity, lima tab di BottomNavigationView (Beranda, Peta, Misi, Coach, Riwayat) plus layar
 * Sensor yang dibuka dari Beranda. Tombol SOS selalu tampil di atas semua layar, dan deteksi jatuh
 * aktif selama aplikasi terbuka (saat sesi rekam berjalan, TrackingService yang menjaganya).
 */
public class MainActivity extends AppCompatActivity {

    private ActivityResultLauncher<String[]> permissionLauncher;
    private GameViewModel viewModel;
    private FallDetector fallDetector;
    private BottomNavigationView nav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        viewModel = new ViewModelProvider(this).get(GameViewModel.class);

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    if (hasLocationPermission()) {
                        viewModel.startLocation();
                    }
                });

        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(item -> {
            showTab(item.getItemId());
            return true;
        });
        nav.setOnItemReselectedListener(item -> {
            // Tab sama ditekan lagi saat layar Sensor terbuka: kembali ke tab itu.
            if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                showTab(item.getItemId());
            }
        });

        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_home);
        }

        View sos = findViewById(R.id.btn_sos);
        sos.setOnClickListener(v -> openEmergency(EmergencyActivity.REASON_SOS));
        sos.setOnLongClickListener(v -> {
            openEmergency(EmergencyActivity.REASON_SIMULATION);
            return true;
        });

        fallDetector = new FallDetector(this, () -> {
            // Saat sesi rekam aktif, detektor di TrackingService yang bertugas (hindari pemicu ganda).
            if (!TrackingManager.current().active) {
                openEmergency(EmergencyActivity.REASON_FALL);
            }
        });
        getLifecycle().addObserver(fallDetector);

        if (!hasLocationPermission()) {
            permissionLauncher.launch(requiredPermissions());
        }
    }

    private void showTab(int itemId) {
        // Pindah tab = mulai dari layar tab itu; buang layar Sensor yang mungkin ada di back stack.
        getSupportFragmentManager().popBackStackImmediate(null,
                androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);

        Fragment fragment;
        if (itemId == R.id.nav_map) {
            fragment = new MapFragment();
        } else if (itemId == R.id.nav_missions) {
            fragment = new MissionsFragment();
        } else if (itemId == R.id.nav_coach) {
            fragment = new CoachFragment();
        } else if (itemId == R.id.nav_history) {
            fragment = new HistoryFragment();
        } else {
            fragment = new HomeFragment();
        }

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    public void openMapTab() {
        nav.setSelectedItemId(R.id.nav_map);
    }

    public void openHistoryTab() {
        nav.setSelectedItemId(R.id.nav_history);
    }

    /** Layar Sensor & Keselamatan: di atas tab yang sedang aktif, tombol Back kembali ke tab itu. */
    public void openSensors() {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, new SensorsFragment())
                .addToBackStack("sensors")
                .commit();
    }

    /** Dipakai tombol SOS dan oleh FallDetector. */
    public void openEmergency(String reason) {
        fallDetector.markTriggered();
        startActivity(EmergencyActivity.intent(this, reason, LocationRepository.get().last()));
    }

    public void requestPermissionsAgain() {
        permissionLauncher.launch(requiredPermissions());
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String[] requiredPermissions() {
        List<String> permissions = new ArrayList<>();
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        return permissions.toArray(new String[0]);
    }
}
