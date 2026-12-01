package com.example.raven;

import android.location.Location;
import android.util.Log;
import com.google.android.gms.maps.model.LatLng;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/** Helper rute jalan raya (Road Navigation) memakai Google Directions / OSRM. */
public class DirectionsClient {

    public static class RouteResult {
        public final List<LatLng> points;
        public final double distanceMeters;
        public final double durationSeconds;

        public RouteResult(List<LatLng> points, double distanceMeters, double durationSeconds) {
            this.points = points;
            this.distanceMeters = distanceMeters;
            this.durationSeconds = durationSeconds;
        }
    }

    public static RouteResult getRoadRoute(double startLat, double startLng, double destLat, double destLng) {
        // 1. Coba Google Directions API jika ada API Key yang valid
        String apiKey = BuildConfig.MAPS_API_KEY;
        if (apiKey != null) apiKey = apiKey.trim();
        if (apiKey != null && apiKey.startsWith("MAIzaSy")) apiKey = apiKey.substring(1);

        if (apiKey != null && !apiKey.isEmpty() && !apiKey.equals("DEFAULT_API_KEY")) {
            try {
                String urlStr = "https://maps.googleapis.com/maps/api/directions/json?origin="
                    + startLat + "," + startLng + "&destination=" + destLat + "," + destLng
                    + "&key=" + apiKey;
                String responseStr = getHttp(urlStr);
                JSONObject json = new JSONObject(responseStr);
                String status = json.optString("status");
                if ("OK".equals(status)) {
                    JSONArray routes = json.getJSONArray("routes");
                    if (routes.length() > 0) {
                        JSONObject route = routes.getJSONObject(0);
                        JSONObject overviewPoly = route.getJSONObject("overview_polyline");
                        String encodedPoints = overviewPoly.getString("points");
                        List<LatLng> decoded = decodePolyline(encodedPoints);

                        JSONArray legs = route.getJSONArray("legs");
                        double dist = 0;
                        double dur = 0;
                        if (legs.length() > 0) {
                            JSONObject leg = legs.getJSONObject(0);
                            dist = leg.getJSONObject("distance").getDouble("value");
                            dur = leg.getJSONObject("duration").getDouble("value");
                        }
                        if (!decoded.isEmpty()) {
                            return new RouteResult(decoded, dist, dur);
                        }
                    }
                }
            } catch (Exception e) {
                Log.w("RAVEN", "Google Directions API error, fallback to OSRM: " + e.getMessage());
            }
        }

        // 2. Fallback ke OSRM (Open Source Routing Machine) - Mengikuti belokan jalan raya asli
        try {
            String osrmUrl = String.format(Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
                startLng, startLat, destLng, destLat);
            String osrmRes = getHttp(osrmUrl);
            JSONObject json = new JSONObject(osrmRes);
            JSONArray routes = json.optJSONArray("routes");
            if (routes != null && routes.length() > 0) {
                JSONObject route = routes.getJSONObject(0);
                double dist = route.optDouble("distance", 0);
                double dur = route.optDouble("duration", 0);
                JSONArray coords = route.getJSONObject("geometry").getJSONArray("coordinates");
                List<LatLng> points = new ArrayList<>();
                for (int i = 0; i < coords.length(); i++) {
                    JSONArray pt = coords.getJSONArray(i);
                    double lng = pt.getDouble(0);
                    double lat = pt.getDouble(1);
                    points.add(new LatLng(lat, lng));
                }
                if (!points.isEmpty()) {
                    return new RouteResult(points, dist, dur);
                }
            }
        } catch (Exception e) {
            Log.e("RAVEN", "OSRM Route error", e);
        }

        // 3. Cadangan garis lurus jika jaringan bermasalah
        List<LatLng> straight = new ArrayList<>();
        straight.add(new LatLng(startLat, startLng));
        straight.add(new LatLng(destLat, destLng));
        float[] d = new float[1];
        Location.distanceBetween(startLat, startLng, destLat, destLng, d);
        return new RouteResult(straight, d[0], (d[0] / 1000.0 / 30.0) * 3600.0);
    }

    private static String getHttp(String urlStr) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        int code = conn.getResponseCode();
        InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        Scanner scanner = new Scanner(is, "UTF-8").useDelimiter("\\A");
        String res = scanner.hasNext() ? scanner.next() : "";
        conn.disconnect();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + res);
        return res;
    }

    /** Helper decode Polyline string terenkripsi Google Maps format. */
    private static List<LatLng> decodePolyline(String encoded) {
        List<LatLng> poly = new ArrayList<>();
        int index = 0, len = encoded.length();
        int lat = 0, lng = 0;

        while (index < len) {
            int b, shift = 0, result = 0;
            do {
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlat = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lat += dlat;

            shift = 0;
            result = 0;
            do {
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlng = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lng += dlng;

            LatLng p = new LatLng((((double) lat / 1E5)), (((double) lng / 1E5)));
            poly.add(p);
        }
        return poly;
    }
}