package com.example.raven;

import android.location.Location;
import android.util.Log;
import com.google.android.gms.maps.model.LatLng;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rute jalan raya: Google Routes API -> OSRM -> garis lurus.
 * Garis lurus TIDAK disembunyikan: RouteResult.straight = true beserta alasannya, agar UI bisa memberi tahu pengguna.
 */
public class DirectionsClient {
    private static final String TAG = "RAVEN";

    public static class RouteResult {
        public final List<LatLng> points;
        public final double distanceMeters;
        public final double durationSeconds;
        /** true jika semua sumber rute gagal dan ini hanya garis lurus. */
        public final boolean straight;
        /** Ringkasan alasan gagal (untuk log/debug), null jika sukses. */
        public final String failReason;
        /** "Google" / "OSRM" / null untuk garis lurus. */
        public final String source;

        RouteResult(List<LatLng> points, double distanceMeters, double durationSeconds,
                    boolean straight, String failReason, String source) {
            this.points = points;
            this.distanceMeters = distanceMeters;
            this.durationSeconds = durationSeconds;
            this.straight = straight;
            this.failReason = failReason;
            this.source = source;
        }
    }

    public static RouteResult getRoadRoute(double startLat, double startLng, double destLat, double destLng) {
        String googleFail, osrmFail;

        // 1. Google Routes API
        String key = ApiKeys.routes();
        if (key == null) {
            googleFail = "tidak ada API key Maps/Directions yang valid";
        } else {
            try {
                RouteResult r = google(key, startLat, startLng, destLat, destLng);
                if (r != null) return r;
                googleFail = "Routes API tidak menemukan rute (respons kosong)";
            } catch (Exception e) {
                googleFail = Http.googleError(e);
            }
        }
        Log.w(TAG, "Rute Google gagal -> coba OSRM. Alasan: " + googleFail);

        // 2. OSRM
        try {
            RouteResult r = osrm(startLat, startLng, destLat, destLng);
            if (r != null) return r;
            osrmFail = "OSRM tidak menemukan rute";
        } catch (Http.HttpError e) {
            osrmFail = "HTTP " + e.code + ": " + Http.shorten(e.body);
        } catch (Exception e) {
            osrmFail = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        Log.e(TAG, "Rute OSRM juga gagal -> garis lurus. Alasan: " + osrmFail);

        // 3. Garis lurus (ditandai, bukan diam-diam)
        List<LatLng> straight = new ArrayList<>();
        straight.add(new LatLng(startLat, startLng));
        straight.add(new LatLng(destLat, destLng));
        float[] d = new float[1];
        Location.distanceBetween(startLat, startLng, destLat, destLng, d);
        return new RouteResult(straight, d[0], (d[0] / 1000.0 / 30.0) * 3600.0, true,
            "Google: " + googleFail + " | OSRM: " + osrmFail, null);
    }

    private static RouteResult google(String key, double sLat, double sLng, double dLat, double dLng) throws Exception {
        JSONObject body = new JSONObject()
            .put("origin", waypoint(sLat, sLng))
            .put("destination", waypoint(dLat, dLng))
            .put("travelMode", "DRIVE")
            .put("polylineEncoding", "ENCODED_POLYLINE")
            .put("languageCode", "id");
        Map<String, String> h = ApiKeys.androidHeaders(key);
        h.put("X-Goog-FieldMask", "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline");
        JSONObject json = new JSONObject(Http.post("https://routes.googleapis.com/directions/v2:computeRoutes", body, h));

        JSONArray routes = json.optJSONArray("routes");
        if (routes == null || routes.length() == 0) return null;
        JSONObject route = routes.getJSONObject(0);
        JSONObject poly = route.optJSONObject("polyline");
        String encoded = poly == null ? "" : poly.optString("encodedPolyline", "");
        List<LatLng> points = decodePolyline(encoded);
        if (points.isEmpty()) return null;
        double dist = route.optDouble("distanceMeters", 0);
        double dur = parseDuration(route.optString("duration", "0s"));
        return new RouteResult(points, dist, dur, false, null, "Google");
    }

    private static RouteResult osrm(double sLat, double sLng, double dLat, double dLng) throws Exception {
        String url = String.format(Locale.US,
            "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            sLng, sLat, dLng, dLat);
        JSONObject json = new JSONObject(Http.get(url, null));
        if (!"Ok".equals(json.optString("code"))) {
            throw new Exception("OSRM code=" + json.optString("code") + " " + json.optString("message"));
        }
        JSONArray routes = json.optJSONArray("routes");
        if (routes == null || routes.length() == 0) return null;
        JSONObject route = routes.getJSONObject(0);
        JSONArray coords = route.getJSONObject("geometry").getJSONArray("coordinates");
        List<LatLng> points = new ArrayList<>();
        for (int i = 0; i < coords.length(); i++) {
            JSONArray pt = coords.getJSONArray(i);
            points.add(new LatLng(pt.getDouble(1), pt.getDouble(0)));
        }
        if (points.isEmpty()) return null;
        return new RouteResult(points, route.optDouble("distance", 0), route.optDouble("duration", 0), false, null, "OSRM");
    }

    private static JSONObject waypoint(double lat, double lng) throws Exception {
        return new JSONObject().put("location", new JSONObject()
            .put("latLng", new JSONObject().put("latitude", lat).put("longitude", lng)));
    }

    /** Durasi Routes API berformat "1234s". */
    private static double parseDuration(String s) {
        try { return Double.parseDouble(s.replace("s", "").trim()); }
        catch (Exception e) { return 0; }
    }

    /** Decode encoded polyline format Google. */
    private static List<LatLng> decodePolyline(String encoded) {
        List<LatLng> poly = new ArrayList<>();
        int index = 0, len = encoded.length();
        int lat = 0, lng = 0;
        try {
            while (index < len) {
                int b, shift = 0, result = 0;
                do {
                    b = encoded.charAt(index++) - 63;
                    result |= (b & 0x1f) << shift;
                    shift += 5;
                } while (b >= 0x20);
                lat += ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));

                shift = 0;
                result = 0;
                do {
                    b = encoded.charAt(index++) - 63;
                    result |= (b & 0x1f) << shift;
                    shift += 5;
                } while (b >= 0x20);
                lng += ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));

                poly.add(new LatLng(lat / 1E5, lng / 1E5));
            }
        } catch (StringIndexOutOfBoundsException e) {
            Log.w(TAG, "Polyline terpotong/rusak, dipakai sebagian: " + poly.size() + " titik");
        }
        return poly;
    }
}
