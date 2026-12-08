package com.example.raven.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.raven.R;
import com.example.raven.RavenApp;
import com.example.raven.ai.AiCoach;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.model.Place;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** ViewModel khusus layar AI Coach. */
public class CoachViewModel extends AndroidViewModel {

    public static class Message {
        public final boolean fromUser;
        public final String text;
        public final boolean pending;

        public Message(boolean fromUser, String text) {
            this(fromUser, text, false);
        }

        public Message(boolean fromUser, String text, boolean pending) {
            this.fromUser = fromUser;
            this.text = text;
            this.pending = pending;
        }
    }

    /** Kata yang menandakan pengguna sedang mencari tempat (bukan sekadar menyebut kategori). */
    private static final Pattern PLACE_INTENT = Pattern.compile(
            "(?i)(?<![\\p{L}\\p{N}])(cari|carikan|cariin|dekat|terdekat|sekitar|dimana|di mana|nearby)(?![\\p{L}\\p{N}])");
    private static final int MAX_PLACES_IN_REPLY = 3;

    private final AiCoach coach;
    private final MutableLiveData<List<Message>> messages = new MutableLiveData<>();
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(Boolean.FALSE);

    public CoachViewModel(@NonNull Application application) {
        super(application);
        coach = ((RavenApp) application).getCoach();

        List<Message> initial = new ArrayList<>();
        initial.add(new Message(false,
                "Halo! Aku Coach, asisten AI RAVEN. Tanya apa saja soal latihan, target jarak, "
                        + "misi, atau zona yang perlu direbut. Aku bisa lihat statistik kamu."));
        messages.setValue(initial);
    }

    public LiveData<List<Message>> messages() {
        return messages;
    }

    public LiveData<Boolean> busy() {
        return busy;
    }

    public boolean isAiReady() {
        return coach.isReady();
    }

    public void send(String text) {
        final String question = text == null ? "" : text.trim();
        if (question.isEmpty() || Boolean.TRUE.equals(busy.getValue())) {
            return;
        }

        List<Message> withQuestion = new ArrayList<>(current());
        withQuestion.add(new Message(true, question));
        withQuestion.add(new Message(false, "Coach sedang berpikir…", true));
        messages.setValue(withQuestion);
        busy.setValue(Boolean.TRUE);

        OsmCategory category = PLACE_INTENT.matcher(question).find()
                ? OsmCategory.fromText(question)
                : null;
        if (category != null) {
            answerWithPlaces(category);
            return;
        }

        coach.ask(question, this::finishAnswer);
    }

    private void finishAnswer(String answer) {
        List<Message> updated = new ArrayList<>();
        for (Message m : current()) {
            if (!m.pending) {
                updated.add(m);
            }
        }
        updated.add(new Message(false, answer));
        messages.setValue(updated);
        busy.setValue(Boolean.FALSE);
    }

    /**
     * Pertanyaan tempat ("cari apotek terdekat"): dijawab dari data OpenStreetMap, bukan dikarang AI,
     * jadi tetap bekerja tanpa API key. Gagal jaringan ditampilkan apa adanya.
     */
    private void answerWithPlaces(final OsmCategory category) {
        final Application app = getApplication();
        final android.location.Location here = LocationRepository.get().last();
        if (here == null) {
            finishAnswer(app.getString(R.string.coach_places_need_gps, category.label));
            return;
        }
        PlaceRepository.get().searchNearbyAsync(category, here.getLatitude(), here.getLongitude(),
                new RepoCallback<List<Place>>() {
                    @Override
                    public void onSuccess(List<Place> places) {
                        if (places == null || places.isEmpty()) {
                            finishAnswer(app.getString(R.string.coach_places_none, category.label));
                            return;
                        }
                        List<Place> sorted = new ArrayList<>(places);
                        Collections.sort(sorted, (a, b) -> Float.compare(a.distM, b.distM));
                        StringBuilder sb = new StringBuilder(
                                app.getString(R.string.coach_places_header, category.emoji + " " + category.label));
                        int n = Math.min(MAX_PLACES_IN_REPLY, sorted.size());
                        for (int i = 0; i < n; i++) {
                            Place p = sorted.get(i);
                            sb.append(String.format(Locale.US, "\n%d. %s • %s • %s",
                                    i + 1, p.name, p.distText(), p.openText()));
                        }
                        sb.append("\n\nBuka tab Peta lalu pilih kategori yang sama untuk rute dan mode AR.");
                        finishAnswer(sb.toString());
                    }

                    @Override
                    public void onError(String userMessage) {
                        finishAnswer(userMessage);
                    }
                });
    }

    public void reset() {
        coach.resetConversation();
        List<Message> initial = new ArrayList<>();
        initial.add(new Message(false, "Percakapan baru. Ada yang mau ditanyakan?"));
        messages.setValue(initial);
    }

    private List<Message> current() {
        List<Message> list = messages.getValue();
        return list == null ? new ArrayList<>() : list;
    }
}
