package com.example.raven.util;

/** Utilitas koordinat: jarak (haversine) dan pergeseran titik. */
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

    /**
     * Geser sebuah titik sejauh {@code meters} ke arah {@code bearingDeg} (0 = utara).
     *
     * @return array dua elemen: {latitude, longitude}
     */
    public static double[] offset(double lat, double lng, double meters, double bearingDeg) {
        final double earthRadius = 6371000.0;
        double angular = meters / earthRadius;
        double bearing = Math.toRadians(bearingDeg);
        double lat1 = Math.toRadians(lat);
        double lng1 = Math.toRadians(lng);

        double lat2 = Math.asin(Math.sin(lat1) * Math.cos(angular)
                + Math.cos(lat1) * Math.sin(angular) * Math.cos(bearing));
        double lng2 = lng1 + Math.atan2(
                Math.sin(bearing) * Math.sin(angular) * Math.cos(lat1),
                Math.cos(angular) - Math.sin(lat1) * Math.sin(lat2));

        return new double[]{Math.toDegrees(lat2), Math.toDegrees(lng2)};
    }
}
