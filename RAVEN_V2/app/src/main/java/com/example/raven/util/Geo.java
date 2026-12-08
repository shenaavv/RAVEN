package com.example.raven.util;

/** Utilitas koordinat: jarak (haversine) antara dua titik. */
public final class Geo {

    private Geo() {
    }

    /** Jarak dua koordinat dalam meter. */
    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        final double earthRadius = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * earthRadius * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}
