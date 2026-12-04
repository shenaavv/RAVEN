package com.example.raven;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.model.Place;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Layar darurat full-screen.
 * Fase 1: hitung mundur 10 detik + getar, bisa dibatalkan dengan "Saya Aman".
 * Fase 2: siapkan SMS/WhatsApp ke kontak darurat, telepon 112/119, dan 3 rumah sakit terdekat.
 */
public class EmergencyActivity extends AppCompatActivity {
    public static final String EXTRA_REASON = "reason", EXTRA_LAT = "lat", EXTRA_LNG = "lng";
    public static final String REASON_FALL = "fall", REASON_SOS = "sos", REASON_SIMULATION = "simulation";
    private static final int COUNTDOWN_S = 10;

    private EmergencyPrefs prefs;
    private Location loc;
    private Vibrator vibrator;
    private CountDownTimer timer;
    private boolean helpPhase = false, hospitalsLoaded = false;

    private View countdownBox, helpBox;
    private TextView tvCount, tvMessage, tvHospitalStatus;
    private LinearLayout contactsBox, hospitalsBox;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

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
        prefs = new EmergencyPrefs(this);

        countdownBox = findViewById(R.id.countdownBox);
        helpBox = findViewById(R.id.helpBox);
        tvCount = findViewById(R.id.tvCount);
        tvMessage = findViewById(R.id.tvMessage);
        tvHospitalStatus = findViewById(R.id.tvHospitalStatus);
        contactsBox = findViewById(R.id.contactsBox);
        hospitalsBox = findViewById(R.id.hospitalsBox);

        String reason = getIntent().getStringExtra(EXTRA_REASON);
        ((TextView) findViewById(R.id.tvReason)).setText(
            REASON_SOS.equals(reason) ? R.string.emg_reason_sos
                : REASON_SIMULATION.equals(reason) ? R.string.emg_reason_sim : R.string.emg_reason_fall);

        if (getIntent().hasExtra(EXTRA_LAT)) {
            loc = new Location("intent");
            loc.setLatitude(getIntent().getDoubleExtra(EXTRA_LAT, 0));
            loc.setLongitude(getIntent().getDoubleExtra(EXTRA_LNG, 0));
        }
        refreshLocation();

        findViewById(R.id.btnSafe).setOnClickListener(v -> cancel());
        findViewById(R.id.btnCall112).setOnClickListener(v -> EmergencyActions.dial(this, "112"));
        findViewById(R.id.btnCall119).setOnClickListener(v -> EmergencyActions.dial(this, "119"));
        findViewById(R.id.btnSetup).setOnClickListener(v -> startActivity(new Intent(this, EmergencySettingsActivity.class)));
        findViewById(R.id.btnDone).setOnClickListener(v -> finish());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (helpPhase) finish();
                else Toast.makeText(EmergencyActivity.this, "Tekan \"SAYA AMAN\" untuk membatalkan.", Toast.LENGTH_SHORT).show();
            }
        });

        startCountdown();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (helpPhase) renderContacts(); // kontak mungkin baru diatur
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timer != null) timer.cancel();
        stopVibration();
        io.shutdownNow();
    }

    // ---------- Fase 1: hitung mundur ----------
    private void startCountdown() {
        tvCount.setText(String.valueOf(COUNTDOWN_S));
        startVibration();
        timer = new CountDownTimer(COUNTDOWN_S * 1000L, 250) {
            @Override public void onTick(long ms) { tvCount.setText(String.valueOf((ms + 999) / 1000)); }
            @Override public void onFinish() { enterHelpPhase(); }
        }.start();
    }

    private void cancel() {
        if (timer != null) timer.cancel();
        stopVibration();
        Toast.makeText(this, "Syukurlah kamu aman 🙏", Toast.LENGTH_SHORT).show();
        finish();
    }

    // ---------- Fase 2: bantuan ----------
    private void enterHelpPhase() {
        helpPhase = true;
        stopVibration();
        countdownBox.setVisibility(View.GONE);
        helpBox.setVisibility(View.VISIBLE);
        renderContacts();
        loadHospitals();

        List<EmergencyPrefs.Contact> contacts = prefs.contacts();
        if (!contacts.isEmpty()) EmergencyActions.sms(this, contacts, prefs.message(loc));
    }

    private void renderContacts() {
        tvMessage.setText(prefs.message(loc));
        contactsBox.removeAllViews();
        List<EmergencyPrefs.Contact> contacts = prefs.contacts();
        findViewById(R.id.btnSetup).setVisibility(contacts.isEmpty() ? View.VISIBLE : View.GONE);
        if (contacts.isEmpty()) {
            contactsBox.addView(label(getString(R.string.emg_no_contacts)));
            return;
        }
        contactsBox.addView(actionButton(getString(R.string.emg_send_sms), R.color.primary,
            v -> EmergencyActions.sms(this, prefs.contacts(), prefs.message(loc))));
        for (EmergencyPrefs.Contact c : contacts) {
            contactsBox.addView(actionButton(getString(R.string.emg_send_wa, c.label()), R.color.green,
                v -> EmergencyActions.whatsapp(this, c, prefs.message(loc))));
        }
    }

    private void loadHospitals() {
        if (!helpPhase || hospitalsLoaded) return;
        if (loc == null) { tvHospitalStatus.setText("Menunggu lokasi GPS…"); return; }
        hospitalsLoaded = true;
        tvHospitalStatus.setText("Mencari rumah sakit terdekat…");
        final double lat = loc.getLatitude(), lng = loc.getLongitude();
        io.execute(() -> {
            List<Place> found = new ArrayList<>();
            String error = null;
            try { found = PlaceRepository.get().searchNearby(OsmCategory.RUMAH_SAKIT, lat, lng); }
            catch (PlaceRepository.PlaceException e) { error = e.getMessage(); }
            final List<Place> list = found;
            final String err = error;
            main.post(() -> {
                if (isFinishing()) return;
                hospitalsBox.removeAllViews();
                int max = Math.min(3, list.size());
                tvHospitalStatus.setVisibility(max == 0 ? View.VISIBLE : View.GONE);
                tvHospitalStatus.setOnClickListener(null);
                if (max == 0) {
                    String why = err != null ? err : "Tidak ada rumah sakit/klinik tercatat dalam 5 km.";
                    tvHospitalStatus.setText(why + "\nGunakan tombol telepon 112/119. Ketuk di sini untuk coba lagi.");
                    tvHospitalStatus.setOnClickListener(v -> { hospitalsLoaded = false; loadHospitals(); });
                }
                for (int i = 0; i < max; i++) hospitalsBox.addView(hospitalRow(list.get(i)));
            });
        });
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
                .addOnSuccessListener(l -> {
                    if (l == null || isFinishing()) return;
                    loc = l;
                    if (helpPhase) { tvMessage.setText(prefs.message(loc)); loadHospitals(); }
                });
        } catch (SecurityException ignored) {}
    }

    // ---------- Getar & layar ----------
    private void startVibration() {
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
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
        t.setTextColor(ContextCompat.getColor(this, R.color.grey));
        t.setTextSize(13);
        return t;
    }

    private TextView actionButton(String text, int colorRes, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(ContextCompat.getColor(this, R.color.white));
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
