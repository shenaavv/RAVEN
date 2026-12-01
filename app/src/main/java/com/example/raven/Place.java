package com.example.raven;

import java.util.Locale;

public class Place {
    public String name, address;
    public double lat, lng, rating;   // rating -1 kalau tidak ada
    public int openNow = -1;          // 1 buka, 0 tutup, -1 tidak diketahui
    public float distM;

    public String distText() {
        return distM < 1000 ? ((int) distM) + " m" : String.format(Locale.US, "%.1f km", distM / 1000f);
    }

    public String meta() {
        return distText() + (rating > 0 ? "  \u2022  \u2605 " + rating : "");
    }
}
