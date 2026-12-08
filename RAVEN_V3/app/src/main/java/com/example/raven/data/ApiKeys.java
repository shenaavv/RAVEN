package com.example.raven.data;

import android.util.Log;
import com.example.raven.BuildConfig;

/**
 * Sumber tunggal API key (dari BuildConfig / secrets.properties) + validasi yang jelas.
 * Key yang formatnya janggal tidak "diperbaiki" diam-diam: dilog supaya diperbaiki di secrets.properties.
 * Catatan: data tempat & rute memakai OSM (tanpa key). MAPS_API_KEY hanya untuk tampilan peta (dibaca manifest).
 */
public final class ApiKeys {
    private static final String TAG = "RAVEN";

    private ApiKeys() {}

    /** Dipanggil sekali dari RavenApp: laporkan masalah konfigurasi saat start. */
    public static void checkAtStartup() {
        if (clean("MAPS_API_KEY", BuildConfig.MAPS_API_KEY, true) == null)
            Log.e(TAG, "MAPS_API_KEY kosong/tidak valid: peta tidak akan tampil. Isi di secrets.properties.");
        if (gemini() == null)
            Log.w(TAG, "GEMINI_API_KEY kosong/tidak valid: chat memakai AI lokal (mode offline).");
    }

    public static String gemini() {
        String k = clean("GEMINI_API_KEY", BuildConfig.GEMINI_API_KEY, false);
        if (k != null && !k.startsWith("AIza"))
            Log.w(TAG, "GEMINI_API_KEY tidak diawali 'AIza'. Tetap dicoba; jika Gemini menolak, buat key baru di Google AI Studio.");
        return k;
    }

    /** null jika kosong/placeholder/tidak valid. */
    private static String clean(String name, String raw, boolean expectAiza) {
        if (raw == null) return null;
        String k = raw.trim();
        if (k.length() >= 2 && (k.startsWith("\"") && k.endsWith("\"") || k.startsWith("'") && k.endsWith("'")))
            k = k.substring(1, k.length() - 1).trim();
        if (k.isEmpty() || k.equals("DEFAULT_API_KEY") || k.startsWith("YOUR_") || k.startsWith("PASTE_") || k.startsWith("<")) return null;
        if (k.matches(".*\\s.*")) {
            Log.e(TAG, name + " berisi spasi/baris baru. Perbaiki di secrets.properties.");
            return null;
        }
        if (expectAiza && !k.startsWith("AIza")) {
            Log.e(TAG, name + " tidak diawali 'AIza' (diawali '" + k.substring(0, Math.min(4, k.length()))
                + "'). Kemungkinan bukan API key yang benar; buat ulang di Google AI Studio / Cloud Console.");
            return null;
        }
        return k;
    }
}
