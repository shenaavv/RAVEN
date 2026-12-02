package com.example.raven;

import android.location.Location;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/**
 * Google Places API (New) - Text Search di sekitar koordinat.
 * - Ada key + API gagal  -> lempar exception (pemanggil menampilkan error). TIDAK ada data palsu.
 * - Tidak ada key sama sekali -> data contoh berlabel "(contoh offline)" hanya jika allowDemo = true.
 */
public class PlacesClient {
    private static final String DEMO_SUFFIX = " (contoh offline)";

    public static List<Place> search(String q, double lat, double lng) throws Exception {
        return search(q, lat, lng, true);
    }

    /** @param allowDemo false untuk konteks darurat: tanpa key lebih baik error daripada tempat karangan. */
    public static List<Place> search(String q, double lat, double lng, boolean allowDemo) throws Exception {
        String apiKey = ApiKeys.places();
        if (apiKey == null) {
            if (allowDemo) {
                Log.w("RAVEN", "Places: tidak ada API key valid -> data contoh offline.");
                return getFallbackPlaces(q, lat, lng);
            }
            throw new Exception("Tidak ada API key Places yang valid");
        }
        try {
            JSONObject body = new JSONObject().put("textQuery", q).put("maxResultCount", 10).put("languageCode", "id")
                .put("locationBias", new JSONObject().put("circle", new JSONObject()
                    .put("center", new JSONObject().put("latitude", lat).put("longitude", lng))
                    .put("radius", 5000.0)));
            Map<String, String> h = ApiKeys.androidHeaders(apiKey);
            h.put("X-Goog-FieldMask", "places.displayName,places.formattedAddress,places.location,places.rating,places.currentOpeningHours.openNow");
            JSONObject res = new JSONObject(Http.post("https://places.googleapis.com/v1/places:searchText", body, h));
            JSONArray arr = res.optJSONArray("places");
            List<Place> out = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    JSONObject l = o == null ? null : o.optJSONObject("location");
                    JSONObject dn = o == null ? null : o.optJSONObject("displayName");
                    if (l == null || dn == null) continue;
                    Place p = new Place();
                    p.name = dn.optString("text", "Tanpa nama");
                    p.address = o.optString("formattedAddress");
                    p.lat = l.optDouble("latitude");
                    p.lng = l.optDouble("longitude");
                    p.rating = o.optDouble("rating", -1);
                    JSONObject coh = o.optJSONObject("currentOpeningHours");
                    if (coh != null && coh.has("openNow")) p.openNow = coh.optBoolean("openNow") ? 1 : 0;
                    float[] d = new float[1];
                    Location.distanceBetween(lat, lng, p.lat, p.lng, d);
                    p.distM = d[0];
                    out.add(p);
                }
                Collections.sort(out, (a, b) -> Float.compare(a.distM, b.distM));
            }
            return out;   // bisa kosong: memang tidak ada hasil
        } catch (Exception e) {
            Log.e("RAVEN", "Places API gagal: " + Http.googleError(e));
            throw e;
        }
    }

    private static List<Place> getFallbackPlaces(String query, double userLat, double userLng) {
        String q = query.toLowerCase();
        List<Place> list = new ArrayList<>();

        if (q.contains("its") || q.contains("sepuluh nopember") || q.contains("kampus") || q.contains("institut")) {
            list.add(createPlace("Institut Teknologi Sepuluh Nopember", "Jl. Raya ITS, Sukolilo, Surabaya", -7.2819, 112.7953, 4.8, 1, userLat, userLng));
            list.add(createPlace("Perpustakaan ITS", "Kampus ITS Sukolilo, Surabaya", -7.2822, 112.7949, 4.7, 1, userLat, userLng));
            list.add(createPlace("Kantin Pusat ITS", "Kampus ITS Sukolilo, Surabaya", -7.2840, 112.7935, 4.6, 1, userLat, userLng));
            list.add(createPlace("Departemen Teknik Elektro ITS", "Kampus ITS Sukolilo, Surabaya", -7.2850, 112.7960, 4.8, 1, userLat, userLng));
        } else if (q.contains("sakit") || q.contains("darurat") || q.contains("medis") || q.contains("klinik")) {
            list.add(createPlace("RS Universitas Airlangga", "Jl. Dr. Ir. H. Soekarno, Mulyorejo, Surabaya", -7.2705, 112.7845, 4.6, 1, userLat, userLng));
            list.add(createPlace("RSUD Dr. Soetomo", "Jl. Mayjen Prof. Dr. Moestopo No.6-8, Surabaya", -7.2680, 112.7588, 4.5, 1, userLat, userLng));
            list.add(createPlace("Medical Center ITS", "Kampus ITS Sukolilo, Surabaya", -7.2810, 112.7930, 4.4, 1, userLat, userLng));
        } else if (q.contains("apotek") || q.contains("obat")) {
            list.add(createPlace("Apotek Kimia Farma Mulyosari", "Jl. Raya Mulyosari No. 12, Surabaya", -7.2610, 112.7915, 4.5, 1, userLat, userLng));
            list.add(createPlace("Apotek K-24 Gebang", "Jl. Gebang Putih No. 5, Sukolilo, Surabaya", -7.2835, 112.7890, 4.6, 1, userLat, userLng));
        } else if (q.contains("makan") || q.contains("restoran") || q.contains("lapar") || q.contains("kuliner")) {
            list.add(createPlace("Kantin Pusat ITS", "Kampus ITS Sukolilo, Surabaya", -7.2840, 112.7935, 4.6, 1, userLat, userLng));
            list.add(createPlace("Warung Bu Hamim ITS", "Jl. Gebang Anom No. 1, Surabaya", -7.2830, 112.7960, 4.7, 1, userLat, userLng));
            list.add(createPlace("Bebek Gebang", "Jl. Gebang Putih No. 18, Surabaya", -7.2825, 112.7895, 4.5, 1, userLat, userLng));
        } else if (q.contains("kopi") || q.contains("cafe") || q.contains("nongkrong")) {
            list.add(createPlace("Point Coffee Mulyosari", "Jl. Raya Mulyosari No. 45, Surabaya", -7.2625, 112.7905, 4.6, 1, userLat, userLng));
            list.add(createPlace("Warkop Kopi Anom", "Jl. Gebang Anom No. 12, Surabaya", -7.2838, 112.7955, 4.4, 1, userLat, userLng));
        } else if (q.contains("bengkel") || q.contains("mogok") || q.contains("servis")) {
            list.add(createPlace("Bengkel AHASS Motor Sukolilo", "Jl. Raya Gebang No. 8, Surabaya", -7.2845, 112.7880, 4.5, 1, userLat, userLng));
            list.add(createPlace("Bengkel Mobil Sukolilo", "Jl. Keputih Kepulungan No. 3, Surabaya", -7.2910, 112.7970, 4.3, 1, userLat, userLng));
        } else if (q.contains("spbu") || q.contains("bensin")) {
            list.add(createPlace("SPBU Pertamina Mulyosari", "Jl. Raya Mulyosari No. 100, Surabaya", -7.2590, 112.7930, 4.6, 1, userLat, userLng));
            list.add(createPlace("SPBU Pertamina Ir. H. Soekarno", "Jl. Dr. Ir. H. Soekarno No. 22, Surabaya", -7.2760, 112.7830, 4.5, 1, userLat, userLng));
        } else if (q.contains("atm") || q.contains("bank")) {
            list.add(createPlace("ATM Mandiri Kampus ITS", "Gedung Rektorat ITS, Surabaya", -7.2820, 112.7940, 4.4, 1, userLat, userLng));
            list.add(createPlace("ATM BNI ITS Sukolilo", "Plaza Dr. Angka ITS, Surabaya", -7.2825, 112.7945, 4.5, 1, userLat, userLng));
        } else {
            String title = capitalize(query);
            list.add(createPlace(title + " (Dekat)", "Sekitar lokasi kamu", userLat + 0.002, userLng + 0.002, 4.5, 1, userLat, userLng));
            list.add(createPlace(title + " Utama", "Pusat Kota, Surabaya", userLat - 0.003, userLng - 0.002, 4.6, 1, userLat, userLng));
            list.add(createPlace(title + " Sukolilo", "Sukolilo, Surabaya", userLat + 0.004, userLng - 0.001, 4.4, 1, userLat, userLng));
        }

        Collections.sort(list, (a, b) -> Float.compare(a.distM, b.distM));
        return list;
    }

    private static Place createPlace(String name, String address, double lat, double lng, double rating, int openNow, double uLat, double uLng) {
        Place p = new Place();
        p.name = name + DEMO_SUFFIX;
        p.address = address;
        p.lat = lat;
        p.lng = lng;
        p.rating = rating;
        p.openNow = openNow;
        float[] d = new float[1];
        Location.distanceBetween(uLat, uLng, lat, lng, d);
        p.distM = d[0];
        return p;
    }

    private static String capitalize(String str) {
        if (str == null || str.isEmpty()) return "Tempat";
        return str.substring(0, 1).toUpperCase() + str.substring(1);
    }
}
