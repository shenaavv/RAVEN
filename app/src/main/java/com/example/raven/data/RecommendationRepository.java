package com.example.raven.data;

import com.example.raven.data.model.Place;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Rekomendasi tempat: cari di OSM (PlaceRepository), lalu pilih 3 teratas dengan alasan dari DATA:
 * "paling dekat", "buka sekarang", "⭐ favoritmu", "pernah kamu kunjungi".
 * Favorit/pernah dikunjungi diprioritaskan selama jaraknya masih wajar dibanding tempat terdekat.
 */
public final class RecommendationRepository {
    public static final int TOP_N = 3;
    /** Favorit/kunjungan didahulukan jika paling jauh selisih ini dari tempat terdekat. */
    static final float REASONABLE_EXTRA_M = 1000f;

    private static final RecommendationRepository INSTANCE = new RecommendationRepository();

    private final PlaceRepository places = PlaceRepository.get();
    private volatile PlaceHistory history = PlaceHistory.NONE;

    private RecommendationRepository() {}

    public static RecommendationRepository get() { return INSTANCE; }

    /** Dipasang saat tabel Favorite/Visit (Room) sudah ada. */
    public void setHistory(PlaceHistory h) { history = h == null ? PlaceHistory.NONE : h; }

    /** Riwayat favorit/kunjungan aktif (dipakai juga oleh chip filter peta). */
    public PlaceHistory history() { return history; }

    public void recommendAsync(PlaceQuery q, double lat, double lng, RepoCallback<Recommendation.Result> cb) {
        AppExecutors.io().execute(() -> {
            try {
                List<Place> found = q.category != null
                    ? places.searchNearby(q.category, lat, lng)
                    : places.searchByName(q.name, lat, lng);
                Recommendation.Result r = rank(q, found, history);
                AppExecutors.main(() -> cb.onSuccess(r));
            } catch (PlaceRepository.PlaceException e) {
                AppExecutors.main(() -> cb.onError(e.getMessage()));
            }
        });
    }

    /**
     * Logika murni (tanpa jaringan) agar mudah dites.
     * Hasil kategori sudah terurut jarak; hasil nama (Photon) terurut relevansi dan urutan itu dipertahankan.
     */
    static Recommendation.Result rank(PlaceQuery q, List<Place> found, PlaceHistory h) {
        List<Place> pool = new ArrayList<>(found);
        List<String> notes = new ArrayList<>();

        if (q.maxDistanceM != null && !pool.isEmpty()) {
            List<Place> near = new ArrayList<>();
            for (Place p : pool) if (p.distM <= q.maxDistanceM) near.add(p);
            if (near.isEmpty()) notes.add("Tidak ada dalam " + distText(q.maxDistanceM) + ", ini yang terdekat.");
            else pool = near;
        }
        if (q.openNow && !pool.isEmpty()) {
            List<Place> open = new ArrayList<>();
            for (Place p : pool) if (p.openNow == 1) open.add(p);
            if (open.isEmpty()) notes.add("Belum ada yang tercatat buka sekarang di OpenStreetMap, cek jam bukanya dulu ya.");
            else pool = open;
        }

        // Prioritas favorit/kunjungan (hanya untuk pencarian kategori; pencarian nama ikut relevansi).
        float nearest = Float.MAX_VALUE;
        for (Place p : pool) nearest = Math.min(nearest, p.distM);
        final float limit = nearest + REASONABLE_EXTRA_M;
        List<Place> ordered = new ArrayList<>(pool);
        if (q.category != null) {
            Collections.sort(ordered, (a, b) -> {
                int pa = priority(a, h, limit), pb = priority(b, h, limit);
                if (pa != pb) return Integer.compare(pb, pa);
                return Float.compare(a.distM, b.distM);
            });
        }

        Place closest = null;
        for (Place p : pool) if (closest == null || p.distM < closest.distM) closest = p;

        List<Recommendation> top = new ArrayList<>();
        for (int i = 0; i < Math.min(TOP_N, ordered.size()); i++) {
            Place p = ordered.get(i);
            List<String> reasons = new ArrayList<>();
            int stars = h.stars(p.osmId);
            if (stars > 0) reasons.add("⭐ favoritmu");
            if (h.visited(p.osmId)) reasons.add("pernah kamu kunjungi");
            if (p == closest) reasons.add("paling dekat");
            if (p.openNow == 1) reasons.add("buka sekarang");
            top.add(new Recommendation(p, reasons));
        }
        StringBuilder note = new StringBuilder();
        for (String n : notes) note.append(note.length() > 0 ? " " : "").append(n);
        return new Recommendation.Result(q, top, found, note.length() == 0 ? null : note.toString());
    }

    /** 2 = favorit dalam jarak wajar, 1 = pernah dikunjungi dalam jarak wajar, 0 = lainnya. */
    private static int priority(Place p, PlaceHistory h, float limit) {
        if (p.distM > limit) return 0;
        if (h.stars(p.osmId) > 0) return 2;
        return h.visited(p.osmId) ? 1 : 0;
    }

    private static String distText(int m) {
        return m < 1000 ? m + " m" : String.format(Locale.US, "%.1f km", m / 1000f);
    }
}
