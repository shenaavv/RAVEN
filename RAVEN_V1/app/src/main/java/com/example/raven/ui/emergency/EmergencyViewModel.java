package com.example.raven.ui.emergency;

import android.app.Application;
import android.location.Location;
import android.os.CountDownTimer;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.raven.data.EmergencyContactRepository;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.model.EmergencyContact;
import com.example.raven.data.model.Place;
import com.example.raven.ui.Event;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * State layar darurat.
 * Fase COUNTDOWN: hitung mundur 10 detik (bisa dibatalkan). Fase HELP: pesan + kontak + 3 rumah sakit terdekat.
 * Getar, layar kunci, intent SMS/telepon, dan GPS tetap di Activity.
 */
public class EmergencyViewModel extends AndroidViewModel {
    public enum Phase { COUNTDOWN, HELP }

    public static final int COUNTDOWN_S = 10;
    private static final int MAX_HOSPITALS = 3;

    /** Status daftar rumah sakit. */
    public static class HospitalState {
        /** Teks status; null = sembunyikan status (daftar tampil). */
        public final String status;
        /** true jika status bisa diketuk untuk coba lagi. */
        public final boolean retryable;
        public final List<Place> places;
        HospitalState(String status, boolean retryable, List<Place> places) {
            this.status = status; this.retryable = retryable; this.places = places;
        }
    }

    /** SMS otomatis saat masuk fase bantuan (dibuka di aplikasi SMS, tidak dikirim diam-diam). */
    public static class SmsRequest {
        public final List<EmergencyContact> contacts;
        public final String message;
        SmsRequest(List<EmergencyContact> contacts, String message) { this.contacts = contacts; this.message = message; }
    }

    private final EmergencyContactRepository contactsRepo;
    private final PlaceRepository placeRepo;

    private final MutableLiveData<Phase> phase = new MutableLiveData<>(Phase.COUNTDOWN);
    private final MutableLiveData<Integer> secondsLeft = new MutableLiveData<>(COUNTDOWN_S);
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<List<EmergencyContact>> contacts = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<HospitalState> hospitals = new MutableLiveData<>();
    private final MutableLiveData<Event<SmsRequest>> autoSms = new MutableLiveData<>();

    private CountDownTimer timer;
    private boolean started, hospitalsLoaded, cleared;
    private Location loc;

    public EmergencyViewModel(@NonNull Application app) {
        super(app);
        contactsRepo = EmergencyContactRepository.get(app);
        placeRepo = PlaceRepository.get();
    }

    public LiveData<Phase> phase() { return phase; }
    public LiveData<Integer> secondsLeft() { return secondsLeft; }
    public LiveData<String> message() { return message; }
    public LiveData<List<EmergencyContact>> contacts() { return contacts; }
    public LiveData<HospitalState> hospitals() { return hospitals; }
    public LiveData<Event<SmsRequest>> autoSms() { return autoSms; }

    public boolean isHelpPhase() { return phase.getValue() == Phase.HELP; }
    public Location location() { return loc; }

    /** Mulai hitung mundur sekali saja (aman dipanggil ulang setelah Activity dibuat ulang). */
    public void start(Location fromIntent) {
        if (started) return;
        started = true;
        if (fromIntent != null) loc = fromIntent;
        timer = new CountDownTimer(COUNTDOWN_S * 1000L, 250) {
            @Override public void onTick(long ms) { secondsLeft.setValue((int) ((ms + 999) / 1000)); }
            @Override public void onFinish() { enterHelpPhase(); }
        }.start();
    }

    /** "SAYA AMAN": hentikan hitung mundur. */
    public void cancel() {
        if (timer != null) timer.cancel();
    }

    private void enterHelpPhase() {
        phase.setValue(Phase.HELP);
        refreshContacts();
        loadHospitals();
        List<EmergencyContact> list = contactsRepo.contacts();
        if (!list.isEmpty()) autoSms.setValue(new Event<>(new SmsRequest(list, contactsRepo.message(loc))));
    }

    /** Muat ulang kontak & pesan (kontak mungkin baru diatur di layar pengaturan). */
    public void refreshContacts() {
        if (!isHelpPhase()) return;
        message.setValue(contactsRepo.message(loc));
        contacts.setValue(contactsRepo.contacts());
    }

    public String currentMessage() { return contactsRepo.message(loc); }

    public void onLocation(Location l) {
        if (l == null) return;
        loc = l;
        if (isHelpPhase()) {
            message.setValue(contactsRepo.message(loc));
            loadHospitals();
        }
    }

    public void retryHospitals() {
        hospitalsLoaded = false;
        loadHospitals();
    }

    private void loadHospitals() {
        if (!isHelpPhase() || hospitalsLoaded) return;
        if (loc == null) {
            hospitals.setValue(new HospitalState("Menunggu lokasi GPS…", false, Collections.emptyList()));
            return;
        }
        hospitalsLoaded = true;
        hospitals.setValue(new HospitalState("Mencari rumah sakit terdekat…", false, Collections.emptyList()));
        placeRepo.searchNearbyAsync(OsmCategory.RUMAH_SAKIT, loc.getLatitude(), loc.getLongitude(),
            new RepoCallback<List<Place>>() {
                @Override public void onSuccess(List<Place> found) { if (!cleared) showHospitals(found, null); }
                @Override public void onError(String msg) { if (!cleared) showHospitals(Collections.emptyList(), msg); }
            });
    }

    private void showHospitals(List<Place> found, String error) {
        List<Place> top = new ArrayList<>(found.subList(0, Math.min(MAX_HOSPITALS, found.size())));
        if (top.isEmpty()) {
            String why = error != null ? error : "Tidak ada rumah sakit/klinik tercatat dalam 5 km.";
            hospitals.setValue(new HospitalState(why + "\nGunakan tombol telepon 112/119. Ketuk di sini untuk coba lagi.",
                true, top));
        } else {
            hospitals.setValue(new HospitalState(null, false, top));
        }
    }

    @Override protected void onCleared() {
        cleared = true;
        if (timer != null) timer.cancel();
    }
}
