package com.example.raven.ui.emergency;

import android.app.Application;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import com.example.raven.data.EmergencyContactRepository;
import com.example.raven.data.model.EmergencyContact;
import com.example.raven.ui.Event;
import java.util.ArrayList;
import java.util.List;

/** Pengaturan nama pengguna + 1–3 kontak darurat: data awal, pilih kontak, validasi, simpan. */
public class EmergencySettingsViewModel extends AndroidViewModel {
    public static final int MAX_CONTACTS = EmergencyContactRepository.MAX_CONTACTS;
    private static final String KEY_PICKING = "pickingSlot";
    private static final int MIN_DIGITS = 8;

    /** Kontak hasil ACTION_PICK untuk diisikan ke slot tertentu. */
    public static class SlotFill {
        public final int slot;
        public final EmergencyContact contact;
        SlotFill(int slot, EmergencyContact contact) { this.slot = slot; this.contact = contact; }
    }

    private final EmergencyContactRepository repo;
    /** Bertahan saat layar diputar maupun saat proses dimatikan selagi aplikasi kontak terbuka. */
    private final SavedStateHandle state;

    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> phoneError = new MutableLiveData<>();
    private final MutableLiveData<Event<SlotFill>> slotFill = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> done = new MutableLiveData<>();

    public EmergencySettingsViewModel(@NonNull Application app, @NonNull SavedStateHandle state) {
        super(app);
        this.repo = EmergencyContactRepository.get(app);
        this.state = state;
    }

    public LiveData<Event<String>> message() { return message; }
    /** Index slot yang nomornya tidak valid. */
    public LiveData<Event<Integer>> phoneError() { return phoneError; }
    public LiveData<Event<SlotFill>> slotFill() { return slotFill; }
    /** Tersimpan dengan minimal 1 kontak: layar boleh ditutup. */
    public LiveData<Event<Boolean>> done() { return done; }

    public String savedName() { return repo.userName(); }
    public EmergencyContact savedContact(int i) { return repo.contactAt(i); }

    public void startPicking(int slot) { state.set(KEY_PICKING, slot); }

    public void pickFailed() {
        state.set(KEY_PICKING, -1);
        message.setValue(new Event<>("Aplikasi kontak tidak tersedia, isi manual ya."));
    }

    /** uri null = pengguna batal memilih. */
    public void onContactPicked(Uri uri) {
        Integer slot = state.get(KEY_PICKING);
        state.set(KEY_PICKING, -1);
        if (uri == null || slot == null || slot < 0 || slot >= MAX_CONTACTS) return;
        EmergencyContact c = repo.readPickedContact(uri);
        if (c == null) message.setValue(new Event<>("Gagal membaca kontak, isi manual ya."));
        else slotFill.setValue(new Event<>(new SlotFill(slot, c)));
    }

    public void save(String name, List<String> names, List<String> phones) {
        List<EmergencyContact> slots = new ArrayList<>();
        int filled = 0;
        for (int i = 0; i < MAX_CONTACTS; i++) {
            String phone = i < phones.size() ? phones.get(i).trim() : "";
            if (!phone.isEmpty() && phone.replaceAll("[^0-9]", "").length() < MIN_DIGITS) {
                phoneError.setValue(new Event<>(i));
                return;
            }
            if (!phone.isEmpty()) filled++;
            slots.add(new EmergencyContact(i < names.size() ? names.get(i) : "", phone));
        }
        repo.save(name, slots);
        message.setValue(new Event<>(filled == 0 ? "Tersimpan. Tambahkan minimal 1 kontak ya." : "Kontak darurat tersimpan ✅"));
        if (filled > 0) done.setValue(new Event<>(true));
    }
}
