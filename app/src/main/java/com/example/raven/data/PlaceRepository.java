package com.example.raven.data;

import android.location.Location;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import com.example.raven.data.Http;
import com.example.raven.data.model.Place;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Data tempat dari OpenStreetMap. Panggil dari background thread.
 * - Kategori terdekat: Overpass API (server utama, lalu mirror), radius melebar jika hasil sedikit, cache 10 menit.
 * - Cari nama: Photon dengan bias lokasi.
 * Gagal = exception dengan pesan untuk pengguna (getMessage()). Tidak pernah mengembalikan data karangan.
 */
public final class PlaceRepository {
    private static final String TAG = "RAVEN";
    private static final String[] OVERPASS = {
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    };
    private static final int[] OVERPASS_READ_MS = {25000, 25000, 25000, 35000};
    /** Mirror yang terakhir berhasil dicoba lebih dulu, supaya tidak terus membebani server yang sedang penuh. */
    private static volatile int preferredMirror = 0;
    private static final int[] RADII_M = {2000, 5000};
    private static final int MIN_RESULTS = 3, OUT_LIMIT = 100;
    private static final long CACHE_MS = 10 * 60 * 1000, MIN_GAP_MS = 1000;
    private static final double GRID_DEG = 0.005;   // ~550 m

    private static final Map<String, CacheEntry> cache = new LinkedHashMap<>();
    private static long lastOverpassAt;

    private static final class CacheEntry {
        final long at; final List<Place> places;
        CacheEntry(long at, List<Place> places) { this.at = at; this.places = places; }
    }

    /** Gagal mengambil data tempat. getMessage() aman ditampilkan ke pengguna. */
    public static class PlaceException extends Exception {
        public PlaceException(String userMessage) { super(userMessage); }
    }

    private static final PlaceRepository INSTANCE = new PlaceRepository();

    private PlaceRepository() {}

    public static PlaceRepository get() { return INSTANCE; }

    /** Versi async dari {@link #search}: jalan di AppExecutors.io(), hasil di main thread. */
    public void searchAsync(String text, double lat, double lng, RepoCallback<List<Place>> cb) {
        AppExecutors.io().execute(() -> {
            try {
                List<Place> r = search(text, lat, lng);
                AppExecutors.main(() -> cb.onSuccess(r));
            } catch (PlaceException e) {
                AppExecutors.main(() -> cb.onError(e.getMessage()));
            }
        });
    }

    /** Teks bebas: kategori yang dikenali -> Overpass, selain itu -> Photon (nama tempat). */
    /** Versi async dari {@link #searchNearby}: jalan di AppExecutors.io(), hasil di main thread. */
    public void searchNearbyAsync(OsmCategory category, double lat, double lng, RepoCallback<List<Place>> cb) {
        AppExecutors.io().execute(() -> {
            try {
                List<Place> r = searchNearby(category, lat, lng);
                AppExecutors.main(() -> cb.onSuccess(r));
            } catch (PlaceException e) {
                AppExecutors.main(() -> cb.onError(e.getMessage()));
            }
        });
    }

    public List<Place> search(String text, double lat, double lng) throws PlaceException {
        OsmCategory c = OsmCategory.fromText(text);
        return c != null ? searchNearby(c, lat, lng) : searchByName(text, lat, lng);
    }

    /**
     * Jumlah tempat kategori ini di cache untuk area sekitar (tanpa request jaringan).
     * -1 jika kategori ini belum pernah dicari di area ini dalam 10 menit terakhir.
     */
    public int cachedCount(OsmCategory category, double lat, double lng) {
        List<Place> cached = fromCache(cacheKey(category, lat, lng));
        return cached == null ? -1 : cached.size();
    }

    private static String cacheKey(OsmCategory category, double lat, double lng) {
        return category.key + "@" + Math.round(lat / GRID_DEG) + "," + Math.round(lng / GRID_DEG);
    }

    public List<Place> searchNearby(OsmCategory category, double lat, double lng) throws PlaceException {
        String key = cacheKey(category, lat, lng);
        List<Place> cached = fromCache(key);
        if (cached != null) return withDistance(cached, lat, lng);

        List<Place> found = null;
        for (int radius : RADII_M) {
            try {
                found = overpass(category, lat, lng, radius);
            } catch (PlaceException e) {
                if (found == null) throw e;   // radius pertama gagal -> error; radius lanjutan gagal -> pakai hasil sebelumnya
                break;
            }
            if (found.size() >= MIN_RESULTS) break;
        }
        putCache(key, found);
        return sortedByDistance(withDistance(found, lat, lng));
    }

    public List<Place> searchByName(String text, double lat, double lng) throws PlaceException {
        String q = text == null ? "" : text.trim();
        if (q.isEmpty()) return new ArrayList<>();
        String url = "https://photon.komoot.io/api/?q=" + Uri.encode(q)
            + String.format(Locale.US, "&lat=%.5f&lon=%.5f&limit=10", lat, lng);
        try {
            JSONArray features = new JSONObject(Http.get(url, null)).optJSONArray("features");
            List<Place> out = new ArrayList<>();
            if (features != null) for (int i = 0; i < features.length(); i++) {
                JSONObject f = features.optJSONObject(i);
                Place p = f == null ? null : fromPhoton(f);
                if (p != null) out.add(p);
            }
            return withDistance(out, lat, lng);   // urutan relevansi Photon dipertahankan
        } catch (Exception e) {
            Log.e(TAG, "Photon gagal: " + Http.describe(e));
            throw new PlaceException(userMessage(e));
        }
    }

    // ---------- Overpass ----------

    private static List<Place> overpass(OsmCategory c, double lat, double lng, int radius) throws PlaceException {
        StringBuilder q = new StringBuilder("[out:json][timeout:25];(");
        String around = String.format(Locale.US, "(around:%d,%.6f,%.6f);", radius, lat, lng);
        for (String f : c.overpassFilters) q.append("nwr").append(f).append(around);
        q.append(");out center tags ").append(OUT_LIMIT).append(';');

        Map<String, String> form = new HashMap<>();
        form.put("data", q.toString());
        Exception last = null;
        int start = preferredMirror;
        for (int k = 0; k < OVERPASS.length; k++) {
            int i = (start + k) % OVERPASS.length;
            throttle();
            long t0 = SystemClock.elapsedRealtime();
            try {
                String res = Http.postForm(OVERPASS[i], form, OVERPASS_READ_MS[i]);
                List<Place> out = parseOverpass(res, c);
                preferredMirror = i;
                Log.i(TAG, String.format(Locale.US, "Overpass %s r=%dm -> %d tempat (%d ms) via %s",
                    c.key, radius, out.size(), SystemClock.elapsedRealtime() - t0, Uri.parse(OVERPASS[i]).getHost()));
                return out;
            } catch (Exception e) {
                last = e;
                Log.w(TAG, "Overpass gagal di " + Uri.parse(OVERPASS[i]).getHost() + ": " + Http.describe(e));
            }
        }
        throw new PlaceException(userMessage(last));
    }

    private static List<Place> parseOverpass(String json, OsmCategory c) throws Exception {
        JSONArray els = new JSONObject(json).optJSONArray("elements");
        List<Place> out = new ArrayList<>();
        if (els == null) return out;
        for (int i = 0; i < els.length(); i++) {
            JSONObject e = els.optJSONObject(i);
            if (e == null) continue;
            JSONObject tags = e.optJSONObject("tags");
            if (tags == null) tags = new JSONObject();
            double lat, lon;
            if (e.has("lat")) { lat = e.optDouble("lat"); lon = e.optDouble("lon"); }
            else {
                JSONObject center = e.optJSONObject("center");
                if (center == null) continue;
                lat = center.optDouble("lat"); lon = center.optDouble("lon");
            }
            if (Double.isNaN(lat) || Double.isNaN(lon)) continue;

            Place p = new Place();
            p.osmId = e.optString("type") + "/" + e.optLong("id");
            p.name = firstNonEmpty(tags.optString("name"), tags.optString("brand"), tags.optString("operator"),
                c.label + " (tanpa nama)");
            p.category = c.key;
            p.lat = lat;
            p.lng = lon;
            p.address = address(tags.optString("addr:street"), tags.optString("addr:housenumber"),
                firstNonEmpty(tags.optString("addr:suburb"), tags.optString("addr:city"), ""));
            p.openingHours = tags.optString("opening_hours", "");
            p.openNow = OpeningHours.status(p.openingHours);
            out.add(p);
        }
        return out;
    }

    // ---------- Photon ----------

    private static Place fromPhoton(JSONObject f) {
        JSONObject geom = f.optJSONObject("geometry"), props = f.optJSONObject("properties");
        JSONArray coord = geom == null ? null : geom.optJSONArray("coordinates");
        if (props == null || coord == null || coord.length() < 2) return null;
        String name = props.optString("name", "");
        if (name.isEmpty()) name = address(props.optString("street"), props.optString("housenumber"), "");
        if (name.isEmpty()) return null;

        Place p = new Place();
        String type = props.optString("osm_type", "");
        p.osmId = (type.equals("N") ? "node" : type.equals("W") ? "way" : type.equals("R") ? "relation" : type)
            + "/" + props.optLong("osm_id");
        p.name = name;
        p.lng = coord.optDouble(0);
        p.lat = coord.optDouble(1);
        OsmCategory c = OsmCategory.fromTag(props.optString("osm_key"), props.optString("osm_value"));
        p.category = c == null ? null : c.key;
        p.address = address(props.optString("street"), props.optString("housenumber"),
            firstNonEmpty(props.optString("district"), props.optString("city"), ""));
        return p;
    }

    // ---------- Helper ----------

    private static synchronized void throttle() {
        long wait = lastOverpassAt + MIN_GAP_MS - SystemClock.elapsedRealtime();
        if (wait > 0) SystemClock.sleep(wait);
        lastOverpassAt = SystemClock.elapsedRealtime();
    }

    private static synchronized List<Place> fromCache(String key) {
        long now = SystemClock.elapsedRealtime();
        for (Iterator<CacheEntry> it = cache.values().iterator(); it.hasNext(); )
            if (now - it.next().at > CACHE_MS) it.remove();
        CacheEntry e = cache.get(key);
        return e == null ? null : e.places;
    }

    private static synchronized void putCache(String key, List<Place> places) {
        cache.put(key, new CacheEntry(SystemClock.elapsedRealtime(), places));
    }

    /** Salinan (objek baru, aman dipakai lintas thread) dengan jarak & status buka dihitung ulang sekarang. */
    private static List<Place> withDistance(List<Place> src, double lat, double lng) {
        List<Place> out = new ArrayList<>(src.size());
        for (Place s : src) {
            Place p = s.copy();
            float[] d = new float[1];
            Location.distanceBetween(lat, lng, p.lat, p.lng, d);
            p.distM = d[0];
            p.openNow = OpeningHours.status(p.openingHours);
            out.add(p);
        }
        return out;
    }

    private static List<Place> sortedByDistance(List<Place> list) {
        Collections.sort(list, (a, b) -> Float.compare(a.distM, b.distM));
        return list;
    }

    private static String userMessage(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException)
            return "Tidak ada koneksi internet. Cek jaringanmu lalu coba lagi.";
        if (e instanceof java.net.SocketTimeoutException)
            return "Server peta lambat merespons. Coba lagi sebentar lagi.";
        if (e instanceof Http.HttpError && ((Http.HttpError) e).code == 429)
            return "Server peta sedang sibuk (terlalu banyak permintaan). Coba lagi sebentar lagi.";
        return "Gagal mengambil data tempat. Coba lagi.";
    }

    private static String address(String street, String number, String area) {
        StringBuilder sb = new StringBuilder();
        if (street != null && !street.isEmpty()) {
            sb.append(street);
            if (number != null && !number.isEmpty()) sb.append(" No. ").append(number);
        }
        if (area != null && !area.isEmpty()) sb.append(sb.length() > 0 ? ", " : "").append(area);
        return sb.toString();
    }

    private static String firstNonEmpty(String... s) {
        for (String x : s) if (x != null && !x.isEmpty()) return x;
        return "";
    }
}
