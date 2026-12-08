package com.example.raven.data.model;

import java.util.Locale;

public class Place {
    /** Contoh: "node/123456" atau "way/987". Kosong untuk hasil tanpa ID OSM. */
    public String osmId = "";
    public String name, address;
    /** Kunci OsmCategory (misal "apotek"), boleh null jika tidak diketahui. */
    public String category;
    /** Nilai mentah tag opening_hours, boleh kosong. */
    public String openingHours = "";
    public double lat, lng;
    public double rating = -1;        // OSM tidak punya rating; -1 = tidak ada
    public int openNow = -1;          // 1 buka, 0 tutup, -1 tidak diketahui
    public float distM;

    public Place copy() {
        Place p = new Place();
        p.osmId = osmId; p.name = name; p.address = address; p.category = category;
        p.openingHours = openingHours; p.lat = lat; p.lng = lng; p.rating = rating;
        p.openNow = openNow; p.distM = distM;
        return p;
    }

    public String distText() {
        return distM < 1000 ? ((int) distM) + " m" : String.format(Locale.US, "%.1f km", distM / 1000f);
    }

    public String meta() {
        return distText() + (rating > 0 ? "  •  ★ " + rating : "");
    }

    /** Teks status buka yang jujur: "Buka" / "Tutup" / "Jam buka tidak diketahui". */
    public String openText() {
        return openNow == 1 ? "Buka" : openNow == 0 ? "Tutup" : "Jam buka tidak diketahui";
    }
}
