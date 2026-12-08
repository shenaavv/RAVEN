package com.example.raven.data.model;

import com.example.raven.data.OsmCategory;
import com.example.raven.data.RouteRepository;
import org.json.JSONObject;
import java.util.Locale;

/**
 * Hasil pemahaman AI (Gemini atau fallback lokal): apa yang dicari pengguna, bukan diagnosis.
 * Parsing toleran: field hilang / tipe salah tidak membuat crash.
 */
public class AiIntent {
    public static final String CARI_TEMPAT = "cari_tempat", TANYA_INFO = "tanya_info",
        DARURAT = "darurat", LAINNYA = "lainnya";

    public String intent = LAINNYA;
    public String reply = "";
    public boolean emergency;
    /** null jika tidak perlu mencari tempat. */
    public PlaceQuery query;
    /** true jika berasal dari AI lokal (key kosong / Gemini gagal / tanpa internet). */
    public boolean offline;

    public static AiIntent of(String intent, String reply, boolean emergency, PlaceQuery query) {
        AiIntent a = new AiIntent();
        a.intent = intent;
        a.reply = reply == null ? "" : reply;
        a.emergency = emergency;
        a.query = query != null && query.isValid() ? query : null;
        a.normalizeEmergency();
        return a;
    }

    public static AiIntent fromJson(JSONObject j) {
        AiIntent a = new AiIntent();
        if (j == null) return a;
        a.intent = normIntent(clean(j.optString("intent")));
        a.reply = clean(j.optString("reply"));
        a.emergency = optBool(j, "emergency");

        OsmCategory cat = normCategory(clean(j.optString("category")));
        String name = clean(j.optString("name_query"));
        JSONObject f = j.optJSONObject("filters");
        boolean openNow = f != null && optBool(f, "open_now");
        Integer maxDist = null;
        if (f != null) {
            double d = f.optDouble("max_distance_m", Double.NaN);
            if (!Double.isNaN(d) && d > 0) maxDist = (int) Math.round(d);
        }
        RouteRepository.Mode mode = f == null ? null : normMode(clean(f.optString("mode")));
        PlaceQuery q = new PlaceQuery(cat, cat == null ? name : null, openNow, maxDist, mode);
        a.query = q.isValid() ? q : null;
        a.normalizeEmergency();
        return a;
    }

    /** Darurat selalu mencari rumah sakit/IGD terdekat. */
    private void normalizeEmergency() {
        if (DARURAT.equals(intent)) emergency = true;
        if (!emergency) return;
        intent = DARURAT;
        boolean openNow = query != null && query.openNow;
        RouteRepository.Mode mode = query != null ? query.mode : null;
        query = new PlaceQuery(OsmCategory.RUMAH_SAKIT, null, openNow, null, mode);
    }

    public boolean isEmpty() { return reply.isEmpty() && query == null && !emergency; }

    // ---------- Normalisasi ----------

    private static String normIntent(String s) {
        s = s.toLowerCase(Locale.ROOT).replace(' ', '_');
        switch (s) {
            case CARI_TEMPAT: case TANYA_INFO: case DARURAT: return s;
            default: return LAINNYA;
        }
    }

    /** Terima key resmi ("rumah sakit") maupun variasi ("rs", "klinik", "restoran"). */
    static OsmCategory normCategory(String s) {
        if (s.isEmpty()) return null;
        String k = s.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
        OsmCategory c = OsmCategory.fromKey(k);
        return c != null ? c : OsmCategory.fromText(k);
    }

    private static RouteRepository.Mode normMode(String s) {
        s = s.toLowerCase(Locale.ROOT);
        if (s.contains("jalan") || s.contains("kaki") || s.contains("walk") || s.contains("foot")) return RouteRepository.Mode.JALAN;
        if (s.contains("kendara") || s.contains("motor") || s.contains("mobil") || s.contains("drive")) return RouteRepository.Mode.KENDARAAN;
        return null;
    }

    private static boolean optBool(JSONObject j, String key) {
        Object v = j.opt(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return "true".equalsIgnoreCase(((String) v).trim()) || "ya".equalsIgnoreCase(((String) v).trim());
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        return false;
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.trim();
        return s.equalsIgnoreCase("null") ? "" : s;
    }
}
