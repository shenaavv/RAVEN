package com.example.raven;

import android.graphics.Bitmap;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;

/** AI Chatbot + Vision memakai Gemini. Jika key kosong/gagal -> AI lokal berbasis kata kunci. */
public class AiClient {
    public static class Result {
        public final String reply, query;
        Result(String reply, String query) { this.reply = reply; this.query = query; }
    }

    private static final String MODEL = "gemini-2.5-flash";
    private static final String SYS = "Kamu RAVEN, asisten navigasi cerdas. Balas HANYA JSON: "
        + "{\"reply\":\"jawaban singkat bahasa Indonesia (jika kondisi medis beri pertolongan pertama singkat dan sarankan ke dokter)\","
        + "\"query\":\"kata kunci pencarian tempat terdekat di Google Maps, kosongkan jika tidak perlu\"}. "
        + "Jika ada foto: luka/sakit -> rumah sakit atau klinik; kendaraan rusak -> bengkel; makanan -> restoran serupa; "
        + "landmark/tempat -> sebutkan perkiraan nama dan lokasinya, query berisi nama tempatnya.";

    public static Result ask(String text, Bitmap img) {
        String key = BuildConfig.GEMINI_API_KEY;
        if (key != null) key = key.trim();
        if (key != null && key.startsWith("MAIzaSy")) key = key.substring(1);
        if (key == null || key.isEmpty() || key.equals("DEFAULT_API_KEY")) return local(text);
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
            JSONObject j = new JSONObject(out);
            String q = j.optString("query", "");
            return new Result(j.optString("reply"), q.trim().isEmpty() ? null : q);
        } catch (Exception e) {
            return local(text);
        }
    }

    private static boolean has(String s, String... k) {
        for (String x : k) if (s.contains(x)) return true;
        return false;
    }

    private static Result local(String t) {
        String s = t.toLowerCase();
        if (has(s, "sakit", "luka", "demam", "pusing", "darurat", "jatuh"))
            return new Result("Semoga cepat pulih. Ini rumah sakit terdekat. Jika parah, hubungi 112/119.", "rumah sakit");
        if (has(s, "apotek", "obat")) return new Result("Ini apotek terdekat.", "apotek");
        if (has(s, "lapar", "makan")) return new Result("Ini tempat makan terdekat.", "restoran");
        if (has(s, "kopi", "nongkrong")) return new Result("Ini coffee shop terdekat.", "coffee shop");
        if (has(s, "mogok", "bocor", "bengkel")) return new Result("Ini bengkel terdekat.", "bengkel motor mobil");
        if (has(s, "bensin", "spbu")) return new Result("Ini SPBU terdekat.", "SPBU");
        if (has(s, "atm", "uang")) return new Result("Ini ATM terdekat.", "ATM");
        if (has(s, "wisata", "jalan", "liburan")) return new Result("Ini tempat wisata terdekat.", "tempat wisata");
        return new Result("Mode AI lokal aktif. Coba: \"aku lagi sakit\", \"lapar\", \"motor mogok\".", null);
    }
}
