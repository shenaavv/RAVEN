package com.example.raven.ui.main;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import com.example.raven.R;
import com.example.raven.data.LocationRepository;
import com.example.raven.sensors.FallDetector;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.example.raven.ui.jejak.JejakFragment;
import com.example.raven.ui.map.MapFragment;
import com.example.raven.ui.saya.SayaFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Wadah tiga tab (Peta, Jejak, Saya). Fragment ditambah sekali lalu di-show/hide,
 * sehingga peta tidak dibuat ulang saat pindah tab. Deteksi jatuh aktif selama aplikasi terbuka.
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG_MAP = "tab_map", TAG_JEJAK = "tab_jejak", TAG_SAYA = "tab_saya";

    private FallDetector fallDetector;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);

        FragmentManager fm = getSupportFragmentManager();
        if (state == null) {
            fm.beginTransaction()
                .add(R.id.tabContainer, new MapFragment(), TAG_MAP)
                .add(R.id.tabContainer, new JejakFragment(), TAG_JEJAK)
                .add(R.id.tabContainer, new SayaFragment(), TAG_SAYA)
                .commitNow();
            showTab(R.id.tab_map);
        }

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> { showTab(item.getItemId()); return true; });
        nav.setOnItemReselectedListener(item -> { /* tetap di tab yang sama */ });

        fallDetector = new FallDetector(this, () -> openEmergency(EmergencyActivity.REASON_FALL));
        getLifecycle().addObserver(fallDetector);
    }

    private void showTab(int itemId) {
        String tag = itemId == R.id.tab_jejak ? TAG_JEJAK : itemId == R.id.tab_saya ? TAG_SAYA : TAG_MAP;
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        for (String t : new String[]{TAG_MAP, TAG_JEJAK, TAG_SAYA}) {
            Fragment f = fm.findFragmentByTag(t);
            if (f == null) continue;
            if (t.equals(tag)) tx.show(f); else tx.hide(f);
        }
        tx.commit();
    }

    public void navigateToTab(int itemId) {
        BottomNavigationView nav = findViewById(R.id.bottomNav);
        if (nav != null) {
            nav.setSelectedItemId(itemId);
        }
    }

    /** Dipakai tombol SOS di Peta dan oleh FallDetector. */
    public void openEmergency(String reason) {
        fallDetector.markTriggered();
        startActivity(EmergencyActivity.intent(this, reason, LocationRepository.get().last()));
    }
}
