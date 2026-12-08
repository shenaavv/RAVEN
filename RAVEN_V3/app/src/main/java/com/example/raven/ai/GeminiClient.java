package com.example.raven.ai;

import com.example.raven.BuildConfig;
import com.example.raven.data.ApiKeys;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Klien tipis untuk Google Gemini REST API (generateContent).
 * Dipanggil langsung lewat OkHttp supaya tidak menambah dependency SDK.
 */
public class GeminiClient {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    public interface Listener {
        void onAnswer(String text);
    }

    /** Satu giliran percakapan: role "user" atau "model". */
    public static class Turn {
        public final String role;
        public final String text;

        public Turn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build();

    public boolean isConfigured() {
        return ApiKeys.gemini() != null;
    }

    public void chat(final String systemInstruction,
                     final List<Turn> history,
                     final Listener listener) {
        if (!isConfigured()) {
            listener.onAnswer("API key Gemini belum diisi. Buat secrets.properties dari secrets.properties.example, isi GEMINI_API_KEY, lalu build ulang aplikasi.");
            return;
        }

        String model = BuildConfig.GEMINI_MODEL;
        if (model == null || model.trim().isEmpty()) {
            model = "gemini-2.0-flash";
        }

        try {
            JSONArray contents = new JSONArray();
            for (Turn turn : history) {
                JSONArray parts = new JSONArray()
                        .put(new JSONObject().put("text", turn.text));
                contents.put(new JSONObject()
                        .put("role", "user".equals(turn.role) ? "user" : "model")
                        .put("parts", parts));
            }

            JSONObject payload = new JSONObject()
                    .put("contents", contents)
                    .put("systemInstruction", new JSONObject().put("parts",
                            new JSONArray().put(new JSONObject().put("text", systemInstruction))))
                    .put("generationConfig", new JSONObject()
                            .put("temperature", 0.85)
                            .put("topP", 0.95)
                            .put("maxOutputTokens", 1024));

            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model.trim() + ":generateContent";

            Request request = new Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", ApiKeys.gemini())
                    .post(RequestBody.create(JSON, payload.toString()))
                    .build();

            http.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    listener.onAnswer("Tidak bisa menghubungi Gemini: "
                            + (e.getMessage() == null ? "kesalahan jaringan" : e.getMessage()));
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        String body = response.body() == null ? "" : response.body().string();
                        if (!response.isSuccessful()) {
                            listener.onAnswer("Gemini menolak permintaan (" + response.code() + "). " + shorten(body));
                            return;
                        }
                        String text = extractText(body);
                        listener.onAnswer(text == null || text.trim().isEmpty()
                                ? "Maaf, saya belum bisa menjawab sekarang."
                                : text);
                    } catch (Exception e) {
                        listener.onAnswer("Gagal membaca jawaban Gemini: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            listener.onAnswer("Terjadi kesalahan saat menyiapkan permintaan: " + e.getMessage());
        }
    }

    private static String extractText(String body) {
        try {
            JSONArray candidates = new JSONObject(body).optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                return null;
            }
            JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
            if (content == null) {
                return null;
            }
            JSONArray parts = content.optJSONArray("parts");
            if (parts == null || parts.length() == 0) {
                return null;
            }
            return parts.getJSONObject(0).optString("text", null);
        } catch (Exception e) {
            return null;
        }
    }

    private static String shorten(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 160 ? text.substring(0, 160) : text;
    }
}
