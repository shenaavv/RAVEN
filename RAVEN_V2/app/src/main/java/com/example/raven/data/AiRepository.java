package com.example.raven.data;

import android.graphics.Bitmap;
import android.util.Base64;
import android.util.Log;
import com.example.raven.data.model.AiIntent;
import com.example.raven.data.model.PlaceQuery;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI concierge LOKASI (Gemini, teks & foto): memahami tempat apa yang dibutuhkan pengguna, bukan memberi diagnosis.
 * Jika key kosong / Gemini gagal -> fallback lokal berbasis kata kunci dengan struktur keluaran yang sama.
 */
public final class AiRepository {
    private static final String TAG = "RAVEN";
    private static final String MODEL = "gemini-2.5-flash";

    static final String SYS = "Kamu RAVEN, concierge LOKASI di Indonesia. Tugasmu HANYA memahami TEMPAT apa yang "
        + "dibutuhkan pengguna dari teks/fotonya. JANGAN memberi diagnosis medis, diagnosis kerusakan, langkah "
        + "pertolongan pertama, atau saran teknis. JANGAN menyebut nama tempat tertentu sebagai rekomendasi "
        + "(aplikasi yang mencari tempat nyata dari OpenStreetMap).\n"
        + "Balas HANYA JSON:\n"
        + "{\"intent\":\"cari_tempat|tanya_info|darurat|lainnya\","
        + "\"category\":\"apotek|rumah sakit|bengkel|makan|kafe|spbu|atm|toilet|musala|wisata|taman\" atau null,"
        + "\"name_query\":\"nama tempat spesifik yang disebut/terlihat\" atau null,"
        + "\"filters\":{\"open_now\":true|false,\"max_distance_m\":angka atau null,\"mode\":\"jalan|kendaraan\" atau null},"
        + "\"reply\":\"1 kalimat ramah bahasa Indonesia santai\","
        + "\"emergency\":true|false}\n"
        + "Aturan:\n"
        + "- Butuh obat / beli obat / apotek -> category apotek (BUKAN rumah sakit), walau pengguna bilang sakit.\n"
        + "- Sakit tanpa menyebut obat, butuh dokter/periksa -> rumah sakit.\n"
        + "- Kendaraan mogok, ban bocor, foto motor/mobil rusak -> bengkel. Bensin habis -> spbu.\n"
        + "- Lapar, foto makanan -> makan. Ngopi, foto kopi/minuman kafe -> kafe.\n"
        + "- Foto landmark/bangunan terkenal -> name_query berisi nama tempatnya (jika yakin), category wisata bila cocok.\n"
        + "- Pengguna menyebut nama tempat spesifik (mis. \"Tugu Pahlawan\") -> name_query itu, category null kecuali jelas.\n"
        + "- emergency true HANYA untuk kondisi mengancam nyawa: pingsan/tidak sadar, kecelakaan, sesak napas, "
        + "pendarahan hebat, nyeri dada, kejang. Maka intent darurat dan category rumah sakit.\n"
        + "- open_now true jika pengguna minta yang buka sekarang/malam ini/24 jam.\n"
        + "- max_distance_m hanya jika pengguna menyebut jarak (\"500 meter\" -> 500, \"2 km\" -> 2000).\n"
        + "- mode jalan jika pengguna jalan kaki, kendaraan jika naik motor/mobil, selain itu null.\n"
        + "- Vibe/suasana jalan (\"jalan sore santai\", \"healing\", \"piknik\") -> category taman atau kafe sesuai kata, mode jalan.\n"
        + "- Jika pengguna menyebut lebih dari satu kebutuhan (\"kafe & taman\"), pilih yang disebut paling dulu untuk category, "
        + "dan sebut di reply bahwa kebutuhan lain bisa dicari setelahnya.\n"
        + "- Obrolan biasa -> intent lainnya, category null, name_query null.\n"
        + "Contoh: \"aku sakit mau beli obat\" -> {\"intent\":\"cari_tempat\",\"category\":\"apotek\",\"name_query\":null,"
        + "\"filters\":{\"open_now\":false,\"max_distance_m\":null,\"mode\":null},"
        + "\"reply\":\"Semoga cepat pulih ya, aku carikan apotek terdekat.\",\"emergency\":false}";

    private static final AiRepository INSTANCE = new AiRepository();

    private AiRepository() {}

    public static AiRepository get() { return INSTANCE; }

    /** Versi async dari {@link #ask}: jalan di AppExecutors.io(), hasil di main thread. Tidak pernah gagal (fallback lokal). */
    public void askAsync(String text, Bitmap img, Consumer<AiIntent> cb) {
        AppExecutors.io().execute(() -> {
            AiIntent r = ask(text, img);
            AppExecutors.main(() -> cb.accept(r));
        });
    }

    public AiIntent ask(String text, Bitmap img) {
        String t = text == null ? "" : text.trim();
        String key = ApiKeys.gemini();
        if (key == null) {
            Log.w(TAG, "Gemini: GEMINI_API_KEY kosong/tidak valid -> AI lokal.");
            return local(t, img != null);
        }
        try {
            JSONArray parts = new JSONArray().put(new JSONObject().put("text",
                t.isEmpty() ? "Tempat apa yang aku butuhkan berdasarkan foto ini?" : t));
            if (img != null) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                img.compress(Bitmap.CompressFormat.JPEG, 80, bos);
                parts.put(new JSONObject().put("inline_data", new JSONObject()
                    .put("mime_type", "image/jpeg")
                    .put("data", Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP))));
            }
            JSONObject body = new JSONObject()
                .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", SYS))))
                .put("contents", new JSONArray().put(new JSONObject().put("parts", parts)))
                .put("generationConfig", new JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.2));
            String res = Http.post("https://generativelanguage.googleapis.com/v1beta/models/" + MODEL
                + ":generateContent?key=" + key, body, null);
            String out = new JSONObject(res).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            AiIntent a = AiIntent.fromJson(parseJsonObject(out));
            if (a.isEmpty()) {
                Log.w(TAG, "Gemini: balasan JSON tanpa isi -> AI lokal. Mentah: " + Http.shorten(out));
                return local(t, img != null);
            }
            if (a.reply.isEmpty()) a.reply = defaultReply(a);
            return a;
        } catch (Exception e) {
            Log.e(TAG, "Gemini gagal -> AI lokal. Alasan: " + Http.describe(e));
            return local(t, img != null);
        }
    }

    /** Ambil objek JSON dari balasan model: buang pagar ```json dan teks di luar { ... }. */
    static JSONObject parseJsonObject(String s) throws Exception {
        s = s == null ? "" : s.trim();
        int start = s.indexOf('{'), end = s.lastIndexOf('}');
        if (start < 0 || end <= start) throw new Exception("bukan JSON: " + Http.shorten(s));
        return new JSONObject(s.substring(start, end + 1));
    }

    private static String defaultReply(AiIntent a) {
        if (a.emergency) return "Ini terdengar darurat, aku carikan rumah sakit/IGD terdekat.";
        if (a.query != null) return "Oke, aku carikan " + a.query.label() + " terdekat ya.";
        return "Ceritain aja kamu lagi butuh tempat apa, nanti aku carikan.";
    }

    // ---------- Fallback lokal (tanpa key / tanpa internet) ----------

    private static final String[] EMERGENCY_WORDS = {"pingsan", "tidak sadar", "gak sadar", "nggak sadar", "kecelakaan",
        "tabrakan", "sesak", "sesak napas", "pendarahan", "berdarah banyak", "nyeri dada", "kejang", "darurat"};

    /** Kata spesifik diperiksa lebih dulu, berurutan ("obat" -> apotek sebelum kata umum "sakit"). */
    private static final Object[][] SPECIFIC = {
        {OsmCategory.APOTEK, new String[]{"apotek", "apotik", "obat", "farmasi"}},
        {OsmCategory.RUMAH_SAKIT, new String[]{"rumah sakit", "rs", "klinik", "puskesmas", "igd", "ugd", "dokter"}},
        {OsmCategory.BENGKEL, new String[]{"bengkel", "tambal ban", "ban bocor", "bocor", "montir", "servis", "mogok"}},
        {OsmCategory.SPBU, new String[]{"spbu", "bensin", "pom bensin", "pertamina", "bbm"}},
        {OsmCategory.KAFE, new String[]{"kafe", "cafe", "kopi", "ngopi", "nongkrong", "coffee"}},
        {OsmCategory.MAKAN, new String[]{"makan", "restoran", "resto", "warung", "kuliner", "lapar", "laper"}},
        {OsmCategory.ATM, new String[]{"atm", "bank", "tarik tunai"}},
        {OsmCategory.TOILET, new String[]{"toilet", "wc", "kamar mandi", "kamar kecil"}},
        {OsmCategory.MUSALA, new String[]{"musala", "mushola", "musholla", "masjid", "salat", "sholat", "shalat"}},
        {OsmCategory.TAMAN, new String[]{"taman"}},
        {OsmCategory.WISATA, new String[]{"wisata", "museum", "heritage", "sejarah", "bersejarah", "monumen"}},
    };

    /** Kata umum, hanya dipakai jika tidak ada kata spesifik. */
    private static final Object[][] GENERAL = {
        {OsmCategory.RUMAH_SAKIT, new String[]{"sakit", "luka", "demam", "pusing", "jatuh", "mual"}},
        {OsmCategory.BENGKEL, new String[]{"rusak", "ban", "mesin", "aki"}},
        {OsmCategory.WISATA, new String[]{"liburan", "jalan-jalan", "tersesat", "nyasar"}},
        {OsmCategory.ATM, new String[]{"uang"}},
    };

    /** Vibe jalan santai: dipakai setelah kata spesifik & umum tidak cocok. */
    private static final Object[][] VIBE = {
        {OsmCategory.TAMAN, new String[]{"santai", "sore", "healing", "piknik", "adem", "hijau"}},
    };

    /** Kata yang menandakan jalan kaki (walking tour), dipakai jika tidak ada motor/mobil. */
    private static final String[] WALK_WORDS = {"jalan kaki", "jalan santai", "jalan sore", "jalan-jalan", "walking", "jalan"};

    private static final Pattern DISTANCE = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(km|kilo|m|meter)\\b");

    static AiIntent local(String text, boolean hasImage) {
        AiIntent a = localRules(text == null ? "" : text.toLowerCase(Locale.ROOT), hasImage);
        a.offline = true;
        return a;
    }

    private static AiIntent localRules(String s, boolean hasImage) {
        boolean openNow = hasWord(s, "buka", "24 jam", "malam ini");
        boolean vehicle = hasWord(s, "motor", "mobil");
        RouteRepository.Mode mode = hasWord(s, "jalan kaki") ? RouteRepository.Mode.JALAN
            : vehicle ? RouteRepository.Mode.KENDARAAN
            : hasWord(s, WALK_WORDS) ? RouteRepository.Mode.JALAN : null;
        Integer maxDist = distance(s);

        if (hasWord(s, EMERGENCY_WORDS)) {
            return AiIntent.of(AiIntent.DARURAT, "Ini terdengar darurat, aku carikan rumah sakit/IGD terdekat.", true,
                new PlaceQuery(OsmCategory.RUMAH_SAKIT, null, openNow, null, mode));
        }
        List<OsmCategory> specific = matchAll(s, SPECIFIC);
        OsmCategory c = !specific.isEmpty() ? specific.get(0) : match(s, GENERAL);
        if (c == null) c = match(s, VIBE);
        if (c != null) {
            String reply = "Oke, aku carikan " + c.label.toLowerCase(Locale.ROOT) + " terdekat ya.";
            if (specific.size() > 1) {
                reply += " Setelah itu, " + specific.get(1).label.toLowerCase(Locale.ROOT) + " juga bisa kubantu cari.";
            }
            return AiIntent.of(AiIntent.CARI_TEMPAT, reply, false, new PlaceQuery(c, null, openNow, maxDist, mode));
        }
        String hint = hasImage
            ? "Mode offline belum bisa membaca foto. Ketik tempat yang kamu cari, misal \"apotek\" atau \"bengkel\"."
            : "Aku belum nangkep kamu butuh tempat apa. Coba sebut, misal \"apotek\", \"bengkel\", atau \"tempat makan\".";
        return AiIntent.of(AiIntent.LAINNYA, hint, false, null);
    }

    private static OsmCategory match(String s, Object[][] table) {
        List<OsmCategory> all = matchAll(s, table);
        return all.isEmpty() ? null : all.get(0);
    }

    /** Semua kategori yang cocok, urut sesuai tabel (kata spesifik didahulukan). */
    private static List<OsmCategory> matchAll(String s, Object[][] table) {
        List<OsmCategory> out = new ArrayList<>();
        for (Object[] row : table) {
            if (hasWord(s, (String[]) row[1])) out.add((OsmCategory) row[0]);
        }
        return out;
    }

    /** Cocok sebagai kata/frasa utuh (agar "rs" tidak cocok dengan "kursus"). */
    private static boolean hasWord(String s, String... words) {
        for (String w : words) {
            if (Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(w) + "(?![\\p{L}\\p{N}])").matcher(s).find()) return true;
        }
        return false;
    }

    private static Integer distance(String s) {
        Matcher m = DISTANCE.matcher(s);
        if (!m.find()) return null;
        try {
            double v = Double.parseDouble(m.group(1).replace(',', '.'));
            boolean km = m.group(2).startsWith("k");
            return (int) Math.round(km ? v * 1000 : v);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
