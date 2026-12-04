package com.example.raven.ui.chat;

import android.graphics.Bitmap;
import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.example.raven.data.AiRepository;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.model.Place;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * State chatbot: daftar pesan + hasil tempat terakhir. Di-scope ke Activity, jadi riwayat chat
 * tetap ada saat sheet ditutup-buka maupun saat layar diputar.
 */
public class ChatViewModel extends ViewModel {
    private static final String GREETING = "Halo, aku RAVEN! Lagi butuh apa nih? Ceritain aja atau kirim foto, "
        + "nanti aku kasih saran tempat yang paling deket.";

    private final AiRepository ai;
    private final PlaceRepository placeRepo;
    private final LocationRepository locationRepo;

    private final List<ChatItem> list = new ArrayList<>();
    private final MutableLiveData<List<ChatItem>> items = new MutableLiveData<>();
    private final List<Place> lastPlaces = new ArrayList<>();
    private boolean cleared;

    public ChatViewModel() {
        this(AiRepository.get(), PlaceRepository.get(), LocationRepository.get());
    }

    ChatViewModel(AiRepository ai, PlaceRepository placeRepo, LocationRepository locationRepo) {
        this.ai = ai;
        this.placeRepo = placeRepo;
        this.locationRepo = locationRepo;
        list.add(ChatItem.ai(GREETING));
        publish();
    }

    public LiveData<List<ChatItem>> items() { return items; }

    /** Hasil pencarian terakhir di chat (untuk ditampilkan semua di peta saat satu tempat diketuk). */
    public List<Place> lastPlaces() { return Collections.unmodifiableList(new ArrayList<>(lastPlaces)); }

    public void send(String text, Bitmap img) {
        final String t = text == null ? "" : text;
        if (t.isEmpty() && img == null) return;
        list.add(ChatItem.user(t, img));
        list.add(ChatItem.ai("Bentar ya, lagi mikir…"));
        final int thinking = list.size() - 1;
        publish();

        ai.askAsync(t, img, r -> {
            if (cleared) return;
            if (r.card != null) {
                // Kartu aksi: pencarian lewat tombol, kecuali darurat -> langsung cari.
                list.set(thinking, ChatItem.card(r.card, r.offline));
                publish();
                if (r.card.isEmergency() && r.card.query != null) searchPlaces(r.card.query);
            } else {
                list.set(thinking, ChatItem.ai(r.reply, r.offline));
                publish();
                if (r.query != null) searchPlaces(r.query);
            }
        });
    }

    /** Cari tempat terdekat lalu tampilkan sebagai kartu tempat di chat. */
    public void searchPlaces(String query) {
        list.add(ChatItem.ai("Nyari " + query + " terdekat…"));
        final int pending = list.size() - 1;
        publish();

        Location loc = locationRepo.last();
        if (loc == null) {
            showPlaces(pending, query, new ArrayList<>(), "GPS belum siap, coba lagi sebentar.");
            return;
        }
        placeRepo.searchAsync(query, loc.getLatitude(), loc.getLongitude(), new RepoCallback<List<Place>>() {
            @Override public void onSuccess(List<Place> found) { if (!cleared) showPlaces(pending, query, found, null); }
            @Override public void onError(String msg) { if (!cleared) showPlaces(pending, query, new ArrayList<>(), msg); }
        });
    }

    private void showPlaces(int pending, String query, List<Place> found, String error) {
        int max = Math.min(4, found.size());
        if (error != null) list.set(pending, ChatItem.error(error, query));
        else if (max == 0) list.set(pending, ChatItem.ai("Belum ketemu " + query + " di sekitar sini."));
        else list.set(pending, ChatItem.ai("Ini " + query + " terdekat:"));
        lastPlaces.clear();
        lastPlaces.addAll(found);
        for (int i = 0; i < max; i++) list.add(ChatItem.place(found.get(i)));
        if (max > 0) list.add(ChatItem.ai("Ketuk salah satu tempat buat lihat di peta ya."));
        publish();
    }

    private void publish() { items.setValue(new ArrayList<>(list)); }

    @Override protected void onCleared() { cleared = true; }
}
