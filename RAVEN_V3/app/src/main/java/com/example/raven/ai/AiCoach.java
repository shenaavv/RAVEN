package com.example.raven.ai;

import android.os.Handler;
import android.os.Looper;

import com.example.raven.data.GameRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * Lapisan "produk" di atas Gemini: menyiapkan konteks pemain, menjaga
 * riwayat obrolan, dan menyediakan fallback rekomendasi tanpa API key.
 */
public class AiCoach {

    public interface Listener {
        void onAnswer(String text);
    }

    private static final String SYSTEM_PREFIX =
            "Kamu adalah \"Coach\", pelatih kebugaran virtual di aplikasi RAVEN. "
                    + "RAVEN menggabungkan pelacakan aktivitas (lari/jalan/sepeda) dengan misi dan zona rebutan berbasis lokasi. "
                    + "Jawab dalam Bahasa Indonesia yang santai tapi jelas, singkat (maksimal 120 kata), "
                    + "dan selalu kaitkan saranmu dengan data pemain. "
                    + "Kalau pemain bertanya di luar topik olahraga/lokasi/game, jawab ramah lalu arahkan lagi ke aktivitas.\n\n";

    private static final int MAX_TURNS = 20;

    private final GameRepository repository;
    private final GeminiClient client;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<GeminiClient.Turn> history = new ArrayList<>();

    public AiCoach(GameRepository repository, GeminiClient client) {
        this.repository = repository;
        this.client = client;
    }

    public boolean isReady() {
        return client.isConfigured();
    }

    public void resetConversation() {
        synchronized (history) {
            history.clear();
        }
    }

    /** Tanya-jawab bebas; konteks pemain selalu disertakan. */
    public void ask(final String question, final Listener listener) {
        if (listener == null) {
            return;
        }
        final String prompt = question == null ? "" : question.trim();
        if (prompt.isEmpty()) {
            listener.onAnswer("");
            return;
        }

        if (!client.isConfigured()) {
            offlineAnswer(prompt, listener);
            return;
        }

        synchronized (history) {
            history.add(new GeminiClient.Turn("user", prompt));
        }

        repository.buildAiContext(context -> {
            final String system = SYSTEM_PREFIX + context;
            final List<GeminiClient.Turn> snapshot;
            synchronized (history) {
                snapshot = new ArrayList<>(history);
            }
            client.chat(system, snapshot, answer -> main.post(() -> {
                synchronized (history) {
                    history.add(new GeminiClient.Turn("model", answer));
                    trimHistory();
                }
                listener.onAnswer(answer);
            }));
        });
    }

    /** Rekomendasi harian yang dipakai di beranda. */
    public void dailyRecommendation(final Listener listener) {
        if (!client.isConfigured()) {
            offlineDailyRecommendation(listener);
            return;
        }
        ask("Berikan rencana latihan singkat untuk hari ini berdasarkan data saya: "
                + "target jarak, jenis latihan, saran zona yang perlu saya rebut, dan 1 tips kesehatan. "
                + "Maksimal 4 poin, tiap poin satu baris pendek.", listener);
    }

    private void trimHistory() {
        if (history.size() <= MAX_TURNS) {
            return;
        }
        // Buang pasangan tertua supaya percakapan tetap dimulai dari giliran user.
        int remove = history.size() - MAX_TURNS;
        if (remove % 2 != 0) {
            remove++;
        }
        for (int i = 0; i < remove && !history.isEmpty(); i++) {
            history.remove(0);
        }
    }

    // ------------------------------------------------------------------
    // Fallback tanpa API key (tetap bermanfaat)
    // ------------------------------------------------------------------

    private void offlineAnswer(String question, Listener listener) {
        repository.buildAiContext(context -> main.post(() -> listener.onAnswer(
                "Mode offline aktif (GEMINI_API_KEY belum diisi).\n\n"
                        + context
                        + "\nSaran umum untuk \"" + shorten(question) + "\":\n"
                        + "• Mulai dengan pemanasan 5 menit jalan cepat.\n"
                        + "• Target realistis: tambah 10% jarak dari sesi sebelumnya.\n"
                        + "• Rebut minimal satu zona per sesi supaya XP naik lebih cepat.")));
    }

    private void offlineDailyRecommendation(Listener listener) {
        repository.buildAiContext(context -> main.post(() -> listener.onAnswer(
                "Target hari ini:\n"
                        + "• Jarak: 3 km (akumulasi beberapa sesi juga boleh)\n"
                        + "• 1 zona terdekat di peta untuk XP tambahan\n"
                        + "• Jaga pace mudah agar streak tetap jalan\n"
                        + "• Minum 500 ml air setiap 20 menit latihan")));
    }

    private static String shorten(String text) {
        return text.length() > 60 ? text.substring(0, 60) : text;
    }
}
