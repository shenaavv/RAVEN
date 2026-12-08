package com.example.raven.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Format angka, waktu, dan tanggal untuk seluruh UI. */
public final class Fmt {

    private Fmt() {
    }

    public static String distance(double meters) {
        if (meters >= 1000) {
            return String.format(Locale.US, "%.2f km", meters / 1000.0);
        }
        return String.format(Locale.US, "%.0f m", meters);
    }

    public static String duration(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    /** {@code secPerKm} dalam detik per kilometer. */
    public static String pace(double secPerKm) {
        if (secPerKm <= 0 || Double.isInfinite(secPerKm) || Double.isNaN(secPerKm)) {
            return "--'--\"/km";
        }
        int total = (int) secPerKm;
        return String.format(Locale.US, "%d'%02d\"/km", total / 60, total % 60);
    }

    public static String timeAgo(long epochMillis) {
        long diff = System.currentTimeMillis() - epochMillis;
        long minute = 60_000L;
        long hour = 60 * minute;
        long day = 24 * hour;
        if (diff < minute) return "baru saja";
        if (diff < hour) return (diff / minute) + " menit lalu";
        if (diff < day) return (diff / hour) + " jam lalu";
        if (diff < 7 * day) return (diff / day) + " hari lalu";
        return date(epochMillis);
    }

    public static String date(long epochMillis) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, HH:mm", new Locale("id", "ID"));
        return sdf.format(new Date(epochMillis));
    }
}
