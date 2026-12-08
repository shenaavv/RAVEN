package com.example.raven.ui.ar;

import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.example.raven.R;
import com.example.raven.ui.Event;
import com.example.raven.util.NavMath;

/**
 * State AR Navigator: tujuan, lokasi & arah hadap -> panah, jarak, petunjuk, pin, dan status sampai.
 * Kamera, izin, dan sensor tetap di Activity; ViewModel hanya menghitung dari input yang diteruskan.
 */
public class ArViewModel extends ViewModel {
    private static final float PIN_DEG = 15f;
    private static final float ARRIVE_M = 20f, LEAVE_M = 35f;  // histeresis agar banner tidak berkedip

    /** Apa yang harus ditampilkan. Field null / 0 = biarkan tampilan sebelumnya. */
    public static class ArState {
        public boolean arrowVisible;
        /** Rotasi panah (derajat); null = belum bisa dihitung. */
        public Float arrowRotation;
        /** Teks jarak; null jika memakai distanceRes. */
        public String distanceText;
        public int distanceRes;
        /** Teks petunjuk; null jika memakai hintRes. hintText null & hintRes 0 = biarkan. */
        public String hintText;
        public int hintRes;
        public boolean pinVisible;
        /** Selisih sudut ke tujuan (−180..180), untuk posisi pin. */
        public float pinDiff;
        public boolean arrived;
    }

    private final MutableLiveData<ArState> state = new MutableLiveData<>();
    private final MutableLiveData<Boolean> calibrate = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Boolean>> vibrate = new MutableLiveData<>();

    private boolean initialized, hasTarget, headingSupported, locationDenied, arrived;
    private double tLat, tLng;
    private String tName = "Tujuan";
    private Location myLoc;
    private float heading = Float.NaN;

    public LiveData<ArState> state() { return state; }
    public LiveData<Boolean> calibrate() { return calibrate; }
    /** Getar sekali saat sampai. */
    public LiveData<Event<Boolean>> vibrate() { return vibrate; }

    /** Panggil di onCreate; hanya berlaku sekali (aman setelah layar diputar). */
    public void init(boolean hasTarget, String name, double lat, double lng, boolean headingSupported) {
        if (initialized) return;
        initialized = true;
        this.hasTarget = hasTarget;
        this.tName = name == null || name.isEmpty() ? "Tujuan" : name;
        this.tLat = lat;
        this.tLng = lng;
        this.headingSupported = headingSupported;
        publish();
    }

    public boolean hasTarget() { return hasTarget; }
    /** Lokasi terakhir; null jika belum ada. */
    public Location location() { return myLoc; }
    public String targetName() { return tName; }

    public void onLocationPermissionMissing() {
        locationDenied = true;
        publish();
    }

    /** @return true jika ini lokasi pertama (untuk koreksi deklinasi kompas). */
    public boolean onLocation(Location l) {
        if (l == null) return false;
        boolean first = myLoc == null;
        myLoc = l;
        locationDenied = false;
        if (hasTarget) {
            float d = NavMath.distance(l, tLat, tLng);
            if (!arrived && d < ARRIVE_M) {
                arrived = true;
                vibrate.setValue(new Event<>(true));
            } else if (arrived && d > LEAVE_M) {
                arrived = false;
            }
        }
        publish();
        return first;
    }

    public void onHeading(float deg) {
        heading = deg;
        publish();
    }

    public void onAccuracyLow(boolean low) { calibrate.setValue(low); }

    private void publish() {
        ArState s = new ArState();
        s.arrowVisible = headingSupported;
        s.arrived = arrived;
        boolean hasHeading = !Float.isNaN(heading);

        // Jarak
        if (!hasTarget) s.distanceText = "";
        else if (myLoc != null) s.distanceText = NavMath.distanceText(NavMath.distance(myLoc, tLat, tLng)) + " lagi";
        else if (locationDenied) s.distanceText = "Izin lokasi belum diberikan";
        else s.distanceRes = R.string.ar_wait_gps;

        // Panah, petunjuk, pin
        if (!headingSupported) {
            s.hintRes = R.string.ar_no_compass;
        } else if (!hasTarget) {
            s.hintRes = R.string.ar_no_target;
            if (hasHeading) s.arrowRotation = -heading;   // tanpa tujuan: panah ke Utara
        } else if (myLoc == null) {
            if (hasHeading) s.hintRes = R.string.ar_wait_gps;
        } else if (hasHeading) {
            float diff = NavMath.diff(NavMath.bearing(myLoc, tLat, tLng), heading);
            s.arrowRotation = diff;
            if (arrived) s.hintRes = R.string.ar_arrived;
            else s.hintText = NavMath.hint(diff);
            s.pinVisible = Math.abs(diff) < PIN_DEG && !arrived;
            s.pinDiff = diff;
        }
        state.setValue(s);
    }
}
