package com.example.raven.ui.chat;

import android.graphics.Bitmap;
import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.example.raven.data.AiRepository;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.RecommendationRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.model.AiIntent;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;
import java.util.ArrayList;
import java.util.List;

/**
 * State chatbot concierge lokasi: pesan -> AI memahami tempat yang dibutuhkan -> rekomendasi 3 tempat dari OSM.
 * Di-scope ke Activity, jadi riwayat chat tetap ada saat sheet ditutup-buka maupun saat layar diputar.
 */
public class ChatViewModel extends ViewModel {
    private static final String GREETING = "Halo, aku RAVEN! Lagi butuh tempat apa? Ceritain aja atau kirim foto, "
        + "nanti aku carikan yang paling pas di dekatmu.";

    private final AiRepository ai;
    private final RecommendationRepository recoRepo;
    private final LocationRepository locationRepo;

    private final List<ChatItem> list = new ArrayList<>();
    private final MutableLiveData<List<ChatItem>> items = new MutableLiveData<>();
    private boolean cleared;

    public ChatViewModel() {
        this(AiRepository.get(), RecommendationRepository.get(), LocationRepository.get());
    }

    ChatViewModel(AiRepository ai, RecommendationRepository recoRepo, LocationRepository locationRepo) {
        this.ai = ai;
        this.recoRepo = recoRepo;
        this.locationRepo = locationRepo;
        list.add(ChatItem.ai(GREETING));
        publish();
    }

    public LiveData<List<ChatItem>> items() { return items; }

    public void send(String text, Bitmap img) {
        final String t = text == null ? "" : text;
        if (t.isEmpty() && img == null) return;
        list.add(ChatItem.user(t, img));
        list.add(ChatItem.ai("Bentar ya, lagi mikir…"));
        final int thinking = list.size() - 1;
        publish();

        ai.askAsync(t, img, a -> {
            if (cleared) return;
            list.set(thinking, ChatItem.ai(a.reply, a.offline));
            if (a.emergency) list.add(ChatItem.emergency());
            publish();
            if (a.query != null) recommend(a.query);
        });
    }

    /** Cari tempat sesuai permintaan AI lalu tampilkan kartu rekomendasi. Juga dipakai tombol "Coba lagi". */
    public void recommend(PlaceQuery q) {
        list.add(ChatItem.ai(q.category != null ? "Nyari " + q.label() + " terdekat…" : "Nyari \"" + q.name + "\"…"));
        final int pending = list.size() - 1;
        publish();

        Location loc = locationRepo.last();
        if (loc == null) {
            list.set(pending, ChatItem.error("GPS belum siap, coba lagi sebentar.", q));
            publish();
            return;
        }
        recoRepo.recommendAsync(q, loc.getLatitude(), loc.getLongitude(), new RepoCallback<Recommendation.Result>() {
            @Override public void onSuccess(Recommendation.Result r) {
                if (cleared) return;
                if (r.top.isEmpty()) {
                    list.set(pending, ChatItem.ai(q.category != null
                        ? "Belum ketemu " + q.label() + " di sekitar sini (data OpenStreetMap)."
                        : "Belum ketemu \"" + q.name + "\" di sekitar sini."));
                } else {
                    list.set(pending, ChatItem.recommend(r));
                }
                publish();
            }
            @Override public void onError(String msg) {
                if (cleared) return;
                list.set(pending, ChatItem.error(msg, q));
                publish();
            }
        });
    }

    private void publish() { items.setValue(new ArrayList<>(list)); }

    @Override protected void onCleared() { cleared = true; }
}
