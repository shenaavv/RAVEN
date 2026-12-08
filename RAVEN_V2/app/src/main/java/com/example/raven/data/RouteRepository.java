package com.example.raven.data;

import android.location.Location;
import android.net.Uri;
import android.util.Log;
import com.example.raven.data.Http;
import com.google.android.gms.maps.model.LatLng;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Rute jalan dari layanan OSRM (OpenStreetMap). Panggil dari background thread.
 * Kendaraan: OSRM demo -> routed-car (FOSSGIS). Jalan kaki: routed-foot (FOSSGIS).
 * Semua gagal -> garis lurus yang DITANDAI (straight = true), tidak pernah diam-diam.
 */
public final class RouteRepository {
    private static final String TAG = "RAVEN";

    public enum Mode {
        KENDARAAN("🚗", "Kendaraan", 30.0,
            "https://router.project-osrm.org/route/v1/driving/",
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/"),
        JALAN("🚶", "Jalan kaki", 4.5,
            "https://routing.openstreetmap.de/routed-foot/route/v1/foot/");

        public final String emoji, label;
        final double straightKmh;     // hanya untuk estimasi kasar garis lurus
        final String[] servers;
        Mode(String emoji, String label, double straightKmh, String... servers) {
            this.emoji = emoji; this.label = label; this.straightKmh = straightKmh; this.servers = servers;
        }
    }

    public static class RouteResult {
        public final List<LatLng> points;
        public final double distanceMeters, durationSeconds;
        public final Mode mode;
        /** true jika semua server gagal dan ini hanya garis lurus. */
        public final boolean straight;
        /** Ringkasan alasan gagal (untuk log), null jika sukses. */
        public final String failReason;

        RouteResult(List<LatLng> points, double distanceMeters, double durationSeconds, Mode mode,
                    boolean straight, String failReason) {
            this.points = points;
            this.distanceMeters = distanceMeters;
            this.durationSeconds = durationSeconds;
            this.mode = mode;
            this.straight = straight;
            this.failReason = failReason;
        }
    }

    private static final RouteRepository INSTANCE = new RouteRepository();

    private RouteRepository() {}

    public static RouteRepository get() { return INSTANCE; }

    /** Versi async dari {@link #route}: jalan di AppExecutors.io(), hasil di main thread. Tidak pernah gagal (garis lurus ditandai). */
    public void routeAsync(double sLat, double sLng, double dLat, double dLng, Mode mode, java.util.function.Consumer<RouteResult> cb) {
        AppExecutors.io().execute(() -> {
            RouteResult r = route(sLat, sLng, dLat, dLng, mode);
            AppExecutors.main(() -> cb.accept(r));
        });
    }

    public RouteResult route(double sLat, double sLng, double dLat, double dLng, Mode mode) {
        StringBuilder fails = new StringBuilder();
        for (String server : mode.servers) {
            String host = Uri.parse(server).getHost();
            try {
                RouteResult r = osrm(server, sLat, sLng, dLat, dLng, mode);
                if (r != null) {
                    Log.i(TAG, String.format(Locale.US, "Rute %s via %s: %.1f km, %d titik",
                        mode.label, host, r.distanceMeters / 1000, r.points.size()));
                    return r;
                }
                fails.append(host).append(": tidak ada rute; ");
            } catch (Exception e) {
                fails.append(host).append(": ").append(Http.describe(e)).append("; ");
            }
        }
        Log.e(TAG, "Semua server rute gagal (" + mode.label + ") -> garis lurus. " + fails);

        List<LatLng> straight = new ArrayList<>();
        straight.add(new LatLng(sLat, sLng));
        straight.add(new LatLng(dLat, dLng));
        float[] d = new float[1];
        Location.distanceBetween(sLat, sLng, dLat, dLng, d);
        return new RouteResult(straight, d[0], d[0] / 1000.0 / mode.straightKmh * 3600.0, mode, true, fails.toString());
    }

    private static RouteResult osrm(String base, double sLat, double sLng, double dLat, double dLng, Mode mode) throws Exception {
        String url = base + String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            sLng, sLat, dLng, dLat);
        JSONObject json = new JSONObject(Http.get(url, null));
        if (!"Ok".equals(json.optString("code"))) {
            throw new Exception("OSRM code=" + json.optString("code") + " " + json.optString("message"));
        }
        JSONArray routes = json.optJSONArray("routes");
        if (routes == null || routes.length() == 0) return null;
        JSONObject route = routes.getJSONObject(0);
        JSONObject geom = route.optJSONObject("geometry");
        JSONArray coords = geom == null ? null : geom.optJSONArray("coordinates");
        if (coords == null) return null;
        List<LatLng> points = new ArrayList<>();
        for (int i = 0; i < coords.length(); i++) {
            JSONArray pt = coords.optJSONArray(i);
            if (pt != null && pt.length() >= 2) points.add(new LatLng(pt.optDouble(1), pt.optDouble(0)));
        }
        if (points.size() < 2) return null;
        return new RouteResult(points, route.optDouble("distance", 0), route.optDouble("duration", 0), mode, false, null);
    }
}
