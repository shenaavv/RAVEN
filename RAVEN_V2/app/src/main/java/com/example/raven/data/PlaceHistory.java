package com.example.raven.data;

/**
 * Riwayat pribadi pengguna untuk memprioritaskan rekomendasi.
 * Diimplementasikan dengan Room (tabel Favorite & Visit) di P5/P6; sampai saat itu dipakai {@link #NONE}.
 * Dipanggil dari background thread.
 */
public interface PlaceHistory {
    /** Bintang 1–5 jika tempat ini favorit, 0 jika bukan. */
    int stars(String osmId);

    boolean visited(String osmId);

    PlaceHistory NONE = new PlaceHistory() {
        @Override public int stars(String osmId) { return 0; }
        @Override public boolean visited(String osmId) { return false; }
    };
}
