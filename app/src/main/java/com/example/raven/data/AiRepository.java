package com.example.raven.data;

import android.graphics.Bitmap;
import android.util.Base64;
import android.util.Log;
import com.example.raven.ApiKeys;
import com.example.raven.data.model.ActionCard;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;

/** AI Chatbot + Vision memakai Gemini. Jika key kosong/gagal -> AI lokal berbasis kata kunci. */
public final class AiRepository {
    public static class Result {
        public final String reply, query;
        /** Kartu aksi; null jika balasan cukup berupa teks biasa. */
        public final ActionCard card;
        /** true jika balasan berasal dari AI lokal (key kosong / Gemini gagal / tanpa internet). */
        public boolean offline;
        Result(String reply, String query, ActionCard card) { this.reply = reply; this.query = query; this.card = card; }

        static Result from(ActionCard c) {
            return new Result(c.reply, c.query, c.isActionable() ? c : null);
        }
    }

    private static final String MODEL = "gemini-2.5-flash";
    private static final String SYS = "Kamu RAVEN, asisten berbasis lokasi untuk orang yang sedang butuh bantuan. "
        + "Balas HANYA JSON dengan bentuk: {"
        + "\"category\":\"salah satu: medis | kendaraan | makanan | landmark | umum\","
        + "\"severity\":\"salah satu: rendah | sedang | darurat (isi hanya untuk medis/kendaraan, selain itu kosong)\","
        + "\"summary\":\"1 kalimat diagnosa/identifikasi singkat\","
        + "\"steps\":[\"2-4 langkah konkret yang bisa dilakukan SEKARANG, singkat, tanpa nomor\"],"
        + "\"query\":\"kata kunci tempat terdekat di Google Maps, kosongkan jika tidak perlu\","
        + "\"reply\":\"jawaban singkat bahasa Indonesia\"}. "
        + "Medis: langkah pertolongan pertama, severity darurat jika mengancam nyawa (pendarahan hebat, pingsan, sesak napas, nyeri dada), query rumah sakit/klinik/apotek. "
        + "Kendaraan: langkah cek mandiri (bensin, aki, ban, rantai, oli), query bengkel/tambal ban/SPBU. "
        + "Makanan: identifikasi makanan, query restoran serupa. "
        + "Landmark: perkiraan nama dan lokasi tempat, query nama tempatnya. "
        + "Untuk obrolan biasa pakai category umum dan steps kosong.";

    private static final AiRepository INSTANCE = new AiRepository();

    private AiRepository() {}

    public static AiRepository get() { return INSTANCE; }

    /** Versi async dari {@link #ask}: jalan di AppExecutors.io(), hasil di main thread. Tidak pernah gagal (fallback lokal). */
    public void askAsync(String text, Bitmap img, java.util.function.Consumer<Result> cb) {
        AppExecutors.io().execute(() -> {
            Result r = ask(text, img);
            AppExecutors.main(() -> cb.accept(r));
        });
    }

    public Result ask(String text, Bitmap img) {
        String key = ApiKeys.gemini();
        if (key == null) {
            Log.w("RAVEN", "Gemini: GEMINI_API_KEY kosong/tidak valid -> AI lokal.");
            return local(text);
        }
        try {
            JSONArray parts = new JSONArray().put(new JSONObject().put("text", text.trim().isEmpty() ? "Analisis foto ini" : text));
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
                .put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
            String res = Http.post("https://generativelanguage.googleapis.com/v1beta/models/" + MODEL
                + ":generateContent?key=" + key, body, null);
            String out = new JSONObject(res).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            ActionCard c = ActionCard.fromJson(new JSONObject(stripFences(out)));
            if (c.reply.isEmpty() && !c.isActionable()) {
                Log.w("RAVEN", "Gemini: balasan JSON tanpa isi -> AI lokal. Mentah: " + Http.shorten(out));
                return local(text);
            }
            return Result.from(c);
        } catch (Exception e) {
            Log.e("RAVEN", "Gemini gagal -> AI lokal. Alasan: " + Http.describe(e));
            return local(text);
        }
    }

    /** Buang pagar ```json ... ``` jika model membungkus balasannya. */
    private static String stripFences(String s) {
        s = s.trim();
        if (s.startsWith("```")) {
            int nl = s.indexOf('\n');
            s = nl >= 0 ? s.substring(nl + 1) : s.substring(3);
            if (s.endsWith("```")) s = s.substring(0, s.length() - 3);
        }
        return s.trim();
    }

    private static boolean has(String s, String... k) {
        for (String x : k) if (s.contains(x)) return true;
        return false;
    }

    /** Fallback lokal berbasis kata kunci; ditandai offline agar UI bisa menampilkan badge. */
    private static Result local(String t) {
        Result r = localRules(t);
        r.offline = true;
        return r;
    }

    private static Result localRules(String t) {
        String s = t == null ? "" : t.toLowerCase();
        if (has(s, "darurat", "pingsan", "kecelakaan", "sesak", "pendarahan", "nyeri dada"))
            return Result.from(ActionCard.of(ActionCard.MEDIS, ActionCard.DARURAT,
                "Kondisi ini bisa darurat, segera minta pertolongan medis.", "rumah sakit",
                "Telepon 119 atau minta orang sekitar membantu.",
                "Pastikan korban di tempat aman dan cek napasnya.",
                "Tekan luka yang berdarah dengan kain bersih.",
                "Jangan beri makan/minum ke korban yang tidak sadar."));
        if (has(s, "sakit", "luka", "demam", "pusing", "jatuh"))
            return Result.from(ActionCard.of(ActionCard.MEDIS, ActionCard.SEDANG,
                "Sepertinya kamu sedang kurang sehat.", "rumah sakit",
                "Istirahat di tempat yang aman dan nyaman.",
                "Minum air putih yang cukup.",
                "Bersihkan luka dengan air mengalir lalu tutup.",
                "Jika memburuk, segera ke fasilitas kesehatan."));
        if (has(s, "apotek", "obat"))
            return Result.from(ActionCard.of(ActionCard.MEDIS, ActionCard.RENDAH,
                "Kamu butuh obat, apotek terdekat bisa membantu.", "apotek",
                "Catat gejala yang kamu rasakan.",
                "Tanyakan obat yang sesuai ke apoteker."));
        if (has(s, "bocor", "ban"))
            return Result.from(ActionCard.of(ActionCard.KENDARAAN, ActionCard.SEDANG,
                "Ban kendaraan kemungkinan bocor.", "tambal ban",
                "Menepi ke tempat yang aman.",
                "Jangan paksa jalan jauh dengan ban kempes.",
                "Dorong pelan ke tambal ban terdekat."));
        if (has(s, "mogok", "bengkel", "mesin", "aki"))
            return Result.from(ActionCard.of(ActionCard.KENDARAAN, ActionCard.SEDANG,
                "Kendaraan mogok, coba cek hal dasar dulu.", "bengkel motor mobil",
                "Menepi ke tempat aman dan nyalakan lampu hazard.",
                "Cek bensin dan posisi kunci kontak.",
                "Cek aki/kabel aki dan coba starter manual (kick).",
                "Jika tetap mati, bawa ke bengkel terdekat."));
        if (has(s, "bensin", "spbu"))
            return Result.from(ActionCard.of(ActionCard.KENDARAAN, ActionCard.RENDAH,
                "Bensin hampir habis.", "SPBU",
                "Kurangi kecepatan agar bensin lebih hemat.",
                "Menuju SPBU terdekat sekarang."));
        if (has(s, "lapar", "laper", "makan"))
            return Result.from(ActionCard.of(ActionCard.MAKANAN, null,
                "Waktunya isi tenaga.", "restoran",
                "Pilih tempat makan yang sedang buka.",
                "Minum air putih selagi menunggu."));
        if (has(s, "kopi", "nongkrong"))
            return Result.from(ActionCard.of(ActionCard.MAKANAN, null,
                "Cari tempat ngopi yang nyaman.", "coffee shop",
                "Cek jam buka sebelum berangkat."));
        if (has(s, "tersesat", "nyasar", "wisata", "liburan"))
            return Result.from(ActionCard.of(ActionCard.LANDMARK, null,
                "Ayo cari titik acuan di sekitarmu.", "tempat wisata",
                "Tetap tenang dan berhenti di tempat ramai.",
                "Aktifkan GPS dan lihat posisimu di peta.",
                "Tanya petugas atau warga sekitar."));
        if (has(s, "atm", "uang"))
            return new Result("Ini ATM terdekat.", "ATM", null);
        return new Result("Mode AI lokal aktif. Coba: \"aku lagi sakit\", \"lapar\", \"motor mogok\".", null, null);
    }
}
