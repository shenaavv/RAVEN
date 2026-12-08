package com.example.raven.data;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Kategori tempat RAVEN -> filter tag OpenStreetMap (Overpass).
 * Urutan enum penting untuk fromText(): kategori spesifik diperiksa lebih dulu
 * (mis. "obat" -> APOTEK sebelum "sakit" -> RUMAH_SAKIT).
 */
public enum OsmCategory {
    APOTEK("apotek", "Apotek", "💊",
        new String[]{"[\"amenity\"=\"pharmacy\"]"},
        "apotek", "apotik", "obat", "farmasi", "pharmacy", "drugstore"),
    RUMAH_SAKIT("rumah sakit", "Rumah sakit/klinik", "🏥",
        new String[]{"[\"amenity\"=\"hospital\"]", "[\"amenity\"=\"clinic\"]", "[\"amenity\"=\"doctors\"]"},
        "rumah sakit", "rs", "klinik", "puskesmas", "igd", "ugd", "dokter", "hospital", "clinic", "sakit", "luka", "darurat"),
    BENGKEL("bengkel", "Bengkel", "🔧",
        new String[]{"[\"shop\"=\"car_repair\"]", "[\"shop\"=\"motorcycle_repair\"]", "[\"shop\"=\"tyres\"]"},
        "bengkel", "tambal ban", "ban", "mogok", "servis", "service", "montir", "tyre", "repair"),
    SPBU("spbu", "SPBU", "⛽",
        new String[]{"[\"amenity\"=\"fuel\"]"},
        "spbu", "bensin", "pom bensin", "pertamina", "bbm", "fuel", "gas station"),
    KAFE("kafe", "Kafe", "☕",
        new String[]{"[\"amenity\"=\"cafe\"]"},
        "kafe", "cafe", "kopi", "coffee", "ngopi", "nongkrong"),
    MAKAN("makan", "Tempat makan", "🍜",
        new String[]{"[\"amenity\"=\"restaurant\"]", "[\"amenity\"=\"fast_food\"]", "[\"amenity\"=\"food_court\"]"},
        "makan", "restoran", "restaurant", "resto", "warung", "rumah makan", "lapar", "laper", "kuliner", "food"),
    ATM("atm", "ATM/bank", "🏧",
        new String[]{"[\"amenity\"=\"atm\"]", "[\"amenity\"=\"bank\"]"},
        "atm", "bank", "tarik tunai", "uang"),
    TOILET("toilet", "Toilet umum", "🚻",
        new String[]{"[\"amenity\"=\"toilets\"]"},
        "toilet", "wc", "kamar mandi", "kamar kecil"),
    MUSALA("musala", "Musala/masjid", "🕌",
        new String[]{"[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"]"},
        "musala", "mushola", "musholla", "mushalla", "masjid", "salat", "sholat", "shalat"),
    TAMAN("taman", "Taman", "🌳",
        new String[]{"[\"leisure\"=\"park\"]"},
        "taman", "park"),
    WISATA("wisata", "Wisata/heritage", "🏛",
        new String[]{"[\"tourism\"=\"attraction\"]", "[\"tourism\"=\"museum\"]", "[\"historic\"]"},
        "wisata", "tempat wisata", "museum", "heritage", "sejarah", "bersejarah", "monumen", "liburan", "attraction");

    public final String key, label, emoji;
    /** Satu atau lebih filter Overpass; hasilnya digabung (OR). */
    public final String[] overpassFilters;
    private final Pattern pattern;

    OsmCategory(String key, String label, String emoji, String[] overpassFilters, String... synonyms) {
        this.key = key;
        this.label = label;
        this.emoji = emoji;
        this.overpassFilters = overpassFilters;
        StringBuilder sb = new StringBuilder("(?<![\\p{L}\\p{N}])(");
        for (int i = 0; i < synonyms.length; i++) {
            if (i > 0) sb.append('|');
            sb.append(Pattern.quote(synonyms[i]));
        }
        sb.append(")(?![\\p{L}\\p{N}])");
        pattern = Pattern.compile(sb.toString());
    }

    /** Kategori pertama yang sinonimnya muncul sebagai kata utuh di teks, atau null. */
    public static OsmCategory fromText(String text) {
        if (text == null) return null;
        String s = text.toLowerCase(Locale.ROOT);
        for (OsmCategory c : values()) if (c.pattern.matcher(s).find()) return c;
        return null;
    }

    public static OsmCategory fromKey(String key) {
        if (key == null) return null;
        for (OsmCategory c : values()) if (c.key.equals(key)) return c;
        return null;
    }

    /** Menebak kategori dari tag OSM (dipakai untuk hasil Photon). */
    public static OsmCategory fromTag(String osmKey, String osmValue) {
        if (osmKey == null || osmValue == null) return null;
        switch (osmKey + "=" + osmValue) {
            case "amenity=pharmacy": return APOTEK;
            case "amenity=hospital": case "amenity=clinic": case "amenity=doctors": return RUMAH_SAKIT;
            case "shop=car_repair": case "shop=motorcycle_repair": case "shop=tyres": return BENGKEL;
            case "amenity=fuel": return SPBU;
            case "amenity=cafe": return KAFE;
            case "amenity=restaurant": case "amenity=fast_food": case "amenity=food_court": return MAKAN;
            case "amenity=atm": case "amenity=bank": return ATM;
            case "amenity=toilets": return TOILET;
            case "amenity=place_of_worship": return MUSALA;
            case "leisure=park": return TAMAN;
            case "tourism=attraction": case "tourism=museum": return WISATA;
            default: return "historic".equals(osmKey) ? WISATA : null;
        }
    }
}
