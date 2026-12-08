package com.example.raven.data.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Satu tempat rekomendasi + alasan yang disusun dari data (bukan dikarang AI). */
public class Recommendation {
    public final Place place;
    public final List<String> reasons;

    public Recommendation(Place place, List<String> reasons) {
        this.place = place;
        this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
    }

    /** Hasil lengkap satu pencarian rekomendasi. */
    public static class Result {
        public final PlaceQuery query;
        /** Maksimal 3 tempat teratas. */
        public final List<Recommendation> top;
        /** Semua hasil (untuk "Lihat semua di peta"). */
        public final List<Place> all;
        /** Catatan jujur jika filter tidak bisa dipenuhi; null jika tidak ada. */
        public final String note;

        public Result(PlaceQuery query, List<Recommendation> top, List<Place> all, String note) {
            this.query = query;
            this.top = Collections.unmodifiableList(new ArrayList<>(top));
            this.all = Collections.unmodifiableList(new ArrayList<>(all));
            this.note = note;
        }
    }
}
