package com.example.raven.data.model;

import com.example.raven.data.OsmCategory;
import com.example.raven.data.RouteRepository;

/** Permintaan pencarian tempat dari AI: kategori ATAU nama tempat, plus filter. */
public class PlaceQuery {
    /** Kategori OSM; null jika mencari berdasarkan nama. */
    public final OsmCategory category;
    /** Nama tempat spesifik (Photon); dipakai jika category null. */
    public final String name;
    public final boolean openNow;
    /** Jarak maksimum dalam meter; null = bebas. */
    public final Integer maxDistanceM;
    /** Mode rute yang diminta pengguna; null = default (kendaraan). */
    public final RouteRepository.Mode mode;

    public PlaceQuery(OsmCategory category, String name, boolean openNow, Integer maxDistanceM, RouteRepository.Mode mode) {
        this.category = category;
        this.name = name == null || name.trim().isEmpty() ? null : name.trim();
        this.openNow = openNow;
        this.maxDistanceM = maxDistanceM != null && maxDistanceM > 0 ? maxDistanceM : null;
        this.mode = mode;
    }

    public boolean isValid() { return category != null || name != null; }

    /** Untuk teks UI: "apotek" atau "Tugu Pahlawan". */
    public String label() { return category != null ? category.label.toLowerCase(java.util.Locale.ROOT) : name; }

    public RouteRepository.Mode routeMode() { return mode != null ? mode : RouteRepository.Mode.KENDARAAN; }
}
