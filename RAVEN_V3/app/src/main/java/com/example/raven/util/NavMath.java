package com.example.raven.util;

import android.location.Location;
import java.util.Locale;

/** Hitungan navigasi murni: bearing, jarak, selisih sudut, dan petunjuk arah. */
public final class NavMath {
    private NavMath() {}

    public static final float STRAIGHT_DEG = 20f, U_TURN_DEG = 150f;

    /** Bearing (0–360°, dari Utara sejati) dari posisi ke tujuan. */
    public static float bearing(Location from, double lat, double lng) {
        return (from.bearingTo(target(lat, lng)) + 360f) % 360f;
    }

    public static float distance(Location from, double lat, double lng) {
        return from.distanceTo(target(lat, lng));
    }

    /** Selisih sudut target − heading, dinormalkan ke [−180, 180]. Positif = tujuan di kanan. */
    public static float diff(float targetDeg, float headingDeg) {
        return normalize(targetDeg - headingDeg);
    }

    public static float normalize(float deg) {
        deg %= 360f;
        if (deg > 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    public static String hint(float diff) {
        float a = Math.abs(diff);
        if (a < STRAIGHT_DEG) return "⬆️ Lurus terus";
        if (a > U_TURN_DEG) return "↩️ Putar balik";
        return diff > 0 ? "➡️ Belok kanan" : "⬅️ Belok kiri";
    }

    public static String distanceText(float m) {
        return m < 1000 ? ((int) m) + " m" : String.format(Locale.US, "%.1f km", m / 1000f);
    }

    private static Location target(double lat, double lng) {
        Location t = new Location("target");
        t.setLatitude(lat);
        t.setLongitude(lng);
        return t;
    }
}
