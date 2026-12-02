package com.example.raven;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * Sumber tunggal API key (dari BuildConfig / secrets.properties) + validasi yang jelas.
 * Key yang formatnya janggal tidak "diperbaiki" diam-diam: dilog supaya diperbaiki di file properties.
 */
public final class ApiKeys {
    private static final String TAG = "RAVEN";
    private static String pkg = "", certSha1 = "";

    private ApiKeys() {}

    /** Dipanggil sekali dari RavenApp. Menyiapkan header untuk key yang dibatasi ke aplikasi Android. */
    public static void init(Context ctx) {
        pkg = ctx.getPackageName();
        certSha1 = readCertSha1(ctx);
        // Laporkan masalah konfigurasi sekali saat start.
        maps(); places(); routes(); gemini();
    }

    /** Key untuk Places API (New): PLACES_API_KEY jika diisi, selain itu MAPS_API_KEY. */
    public static String places() { return firstValid("PLACES_API_KEY", BuildConfig.PLACES_API_KEY, true); }

    /** Key untuk Routes API: DIRECTIONS_API_KEY jika diisi, selain itu MAPS_API_KEY. */
    public static String routes() { return firstValid("DIRECTIONS_API_KEY", BuildConfig.DIRECTIONS_API_KEY, true); }

    public static String maps() { return clean("MAPS_API_KEY", BuildConfig.MAPS_API_KEY, true); }

    public static String gemini() { return clean("GEMINI_API_KEY", BuildConfig.GEMINI_API_KEY, false); }

    /** Header X-Android-Package / X-Android-Cert: wajib bila key dibatasi ke aplikasi Android, tidak berpengaruh jika tidak. */
    public static Map<String, String> androidHeaders(String key) {
        Map<String, String> h = new HashMap<>();
        h.put("X-Goog-Api-Key", key);
        if (!pkg.isEmpty()) h.put("X-Android-Package", pkg);
        if (!certSha1.isEmpty()) h.put("X-Android-Cert", certSha1);
        return h;
    }

    private static String firstValid(String name, String value, boolean googleMapsKey) {
        String k = clean(name, value, googleMapsKey);
        return k != null ? k : maps();
    }

    /** null jika kosong/placeholder/tidak valid. */
    private static String clean(String name, String raw, boolean googleMapsKey) {
        if (raw == null) return null;
        String k = raw.trim();
        if (k.length() >= 2 && (k.startsWith("\"") && k.endsWith("\"") || k.startsWith("'") && k.endsWith("'")))
            k = k.substring(1, k.length() - 1).trim();
        if (k.isEmpty() || k.equals("DEFAULT_API_KEY") || k.startsWith("YOUR_") || k.startsWith("<")) return null;
        if (k.matches(".*\\s.*")) {
            Log.e(TAG, name + " berisi spasi/baris baru. Perbaiki di secrets.properties.");
            return null;
        }
        if (googleMapsKey && !k.startsWith("AIza")) {
            Log.e(TAG, name + " tidak diawali 'AIza' (diawali '" + k.substring(0, Math.min(5, k.length()))
                + "'). Kemungkinan salah salin; perbaiki di secrets.properties.");
            return null;
        }
        return k;
    }

    @SuppressWarnings("deprecation")
    private static String readCertSha1(Context ctx) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Signature[] sigs;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(ctx.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                sigs = pi.signingInfo == null ? null
                    : pi.signingInfo.hasMultipleSigners() ? pi.signingInfo.getApkContentsSigners()
                    : pi.signingInfo.getSigningCertificateHistory();
            } else {
                sigs = pm.getPackageInfo(ctx.getPackageName(), PackageManager.GET_SIGNATURES).signatures;
            }
            if (sigs == null || sigs.length == 0) return "";
            byte[] d = MessageDigest.getInstance("SHA-1").digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02X", b));
            return sb.toString();
        } catch (Exception e) {
            Log.w(TAG, "Gagal membaca SHA-1 sertifikat aplikasi: " + e.getMessage());
            return "";
        }
    }
}
