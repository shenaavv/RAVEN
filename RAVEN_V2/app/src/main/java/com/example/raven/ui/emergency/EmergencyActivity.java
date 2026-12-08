package com.example.raven.ui.emergency;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.raven.R;
import com.example.raven.data.model.EmergencyContact;
import com.example.raven.data.model.Place;
import com.example.raven.ui.ar.ArNavigatorActivity;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import java.util.List;

/**
 * Layar darurat full-screen (View). State di EmergencyViewModel.
 * Fase 1: hitung mundur 10 detik + getar, bisa dibatalkan dengan "Saya Aman".
 * Fase 2: siapkan SMS/WhatsApp ke kontak darurat, telepon 112/119, dan 3 rumah sakit terdekat.
 */
public class EmergencyActivity extends AppCompatActivity {
    public static final String EXTRA_REASON = "reason", EXTRA_LAT = "lat", EXTRA_LNG = "lng";
    public static final String REASON_FALL = "fall", REASON_SOS = "sos", REASON_SIMULATION = "simulation";

    private EmergencyViewModel vm;
    private Vibrator vibrator;

    private View countdownBox, helpBox, btnSetup;
    private TextView tvCount, tvMessage, tvHospitalStatus;
    private LinearLayout contactsBox, hospitalsBox;

    public static Intent intent(Context ctx, String reason, Location loc) {
        Intent i = new Intent(ctx, EmergencyActivity.class).putExtra(EXTRA_REASON, reason);
        if (loc != null) i.putExtra(EXTRA_LAT, loc.getLatitude()).putExtra(EXTRA_LNG, loc.getLongitude());
        return i;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        showOverLockScreen();
        setContentView(R.layout.activity_emergency);
        vm = new ViewModelProvider(this).get(EmergencyViewModel.class);

        countdownBox = findViewById(R.id.countdownBox);
        helpBox = findViewById(R.id.helpBox);
        btnSetup = findViewById(R.id.btnSetup);
        tvCount = findViewById(R.id.tvCount);
        tvMessage = findViewById(R.id.tvMessage);
        tvHospitalStatus = findViewById(R.id.tvHospitalStatus);
        contactsBox = findViewById(R.id.contactsBox);
        hospitalsBox = findViewById(R.id.hospitalsBox);

        String reason = getIntent().getStringExtra(EXTRA_REASON);
        ((TextView) findViewById(R.id.tvReason)).setText(
            REASON_SOS.equals(reason) ? R.string.emg_reason_sos
                : REASON_SIMULATION.equals(reason) ? R.string.emg_reason_sim : R.string.emg_reason_fall);

        Location fromIntent = null;
        if (getIntent().hasExtra(EXTRA_LAT)) {
            fromIntent = new Location("intent");
            fromIntent.setLatitude(getIntent().getDoubleExtra(EXTRA_LAT, 0));
            fromIntent.setLongitude(getIntent().getDoubleExtra(EXTRA_LNG, 0));
        }
        vm.start(fromIntent);
        refreshLocation();

        findViewById(R.id.btnSafe).setOnClickListener(v -> cancel());
        findViewById(R.id.btnCall112).setOnClickListener(v -> EmergencyActions.dial(this, "112"));
        findViewById(R.id.btnCall119).setOnClickListener(v -> EmergencyActions.dial(this, "119"));
        btnSetup.setOnClickListener(v -> startActivity(new Intent(this, EmergencySettingsActivity.class)));
        findViewById(R.id.btnDone).setOnClickListener(v -> finish());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (vm.isHelpPhase()) finish();
                else Toast.makeText(EmergencyActivity.this, "Tekan \"SAYA AMAN\" untuk membatalkan.", Toast.LENGTH_SHORT).show();
            }
        });

        observe();
    }

    private void observe() {
        vm.secondsLeft().observe(this, s -> tvCount.setText(String.valueOf(s)));
        vm.phase().observe(this, p -> {
            boolean help = p == EmergencyViewModel.Phase.HELP;
            if (help) stopVibration(); else startVibration();
            countdownBox.setVisibility(help ? View.GONE : View.VISIBLE);
            helpBox.setVisibility(help ? View.VISIBLE : View.GONE);
        });
        vm.message().observe(this, m -> tvMessage.setText(m));
        vm.contacts().observe(this, this::renderContacts);
        vm.hospitals().observe(this, this::renderHospitals);
        vm.autoSms().observe(this, e -> {
            EmergencyViewModel.SmsRequest r = e.getIfNotHandled();
            if (r != null) EmergencyActions.sms(this, r.contacts, r.message);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        vm.refreshContacts(); // kontak mungkin baru diatur
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopVibration();
    }

    private void cancel() {
        vm.cancel();
        stopVibration();
        Toast.makeText(this, "Syukurlah kamu aman 🙏", Toast.LENGTH_SHORT).show();
        finish();
    }

    // ---------- Render ----------
    private void renderContacts(List<EmergencyContact> contacts) {
        if (!vm.isHelpPhase()) return;
        contactsBox.removeAllViews();
        btnSetup.setVisibility(contacts.isEmpty() ? View.VISIBLE : View.GONE);
        if (contacts.isEmpty()) {
            contactsBox.addView(label(getString(R.string.emg_no_contacts)));
            return;
        }
        contactsBox.addView(actionButton(getString(R.string.emg_send_sms), R.color.primary,
            v -> EmergencyActions.sms(this, contacts, vm.currentMessage())));
        for (EmergencyContact c : contacts) {
            contactsBox.addView(actionButton(getString(R.string.emg_send_wa, c.label()), R.color.success,
                v -> EmergencyActions.whatsapp(this, c, vm.currentMessage())));
        }
    }

    private void renderHospitals(EmergencyViewModel.HospitalState s) {
        if (s == null) return;
        hospitalsBox.removeAllViews();
        tvHospitalStatus.setVisibility(s.status == null ? View.GONE : View.VISIBLE);
        if (s.status != null) tvHospitalStatus.setText(s.status);
        tvHospitalStatus.setOnClickListener(s.retryable ? v -> vm.retryHospitals() : null);
        for (Place p : s.places) hospitalsBox.addView(hospitalRow(p));
    }

    private View hospitalRow(Place p) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_emergency_hospital, hospitalsBox, false);
        ((TextView) row.findViewById(R.id.tvName)).setText(p.name);
        String addr = p.address == null || p.address.isEmpty() ? "" : "  •  " + p.address;
        ((TextView) row.findViewById(R.id.tvMeta)).setText(p.distText() + addr);
        row.findViewById(R.id.btnNav).setOnClickListener(v -> EmergencyActions.navigate(this, p.lat, p.lng));
        row.findViewById(R.id.btnAr).setOnClickListener(v -> startActivity(ArNavigatorActivity.intent(this, p.name, p.lat, p.lng)));
        return row;
    }

    // ---------- Lokasi ----------
    private void refreshLocation() {
        boolean fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) return;
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(this, vm::onLocation);
        } catch (SecurityException ignored) {}
    }

    // ---------- Getar & layar ----------
    private void startVibration() {
        if (vibrator == null) vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) return;
        long[] pattern = {0, 600, 400};
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
        else vibrator.vibrate(pattern, 0);
    }

    private void stopVibration() { if (vibrator != null) vibrator.cancel(); }

    private void showOverLockScreen() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    }

    // ---------- Helper view ----------
    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(ContextCompat.getColor(this, R.color.on_surface_variant));
        t.setTextSize(13);
        return t;
    }

    private TextView actionButton(String text, int colorRes, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(ContextCompat.getColor(this, R.color.on_color));
        t.setTextSize(15);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_primary_button);
        t.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, colorRes)));
        int pad = dp(12);
        t.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);
        t.setOnClickListener(click);
        return t;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
