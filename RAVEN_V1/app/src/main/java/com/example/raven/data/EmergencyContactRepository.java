package com.example.raven.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.location.Location;
import android.net.Uri;
import android.provider.ContactsContract;
import com.example.raven.data.model.EmergencyContact;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Nama pengguna + maksimal 3 kontak darurat, disimpan di SharedPreferences (key sama dengan versi lama).
 * Juga membaca kontak yang dipilih lewat ACTION_PICK (tanpa izin READ_CONTACTS).
 */
public final class EmergencyContactRepository {
    public static final int MAX_CONTACTS = 3;
    private static final String FILE = "raven_emergency";
    private static volatile EmergencyContactRepository instance;

    private final Context app;
    private final SharedPreferences sp;

    private EmergencyContactRepository(Context ctx) {
        app = ctx.getApplicationContext();
        sp = app.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static EmergencyContactRepository get(Context ctx) {
        if (instance == null) {
            synchronized (EmergencyContactRepository.class) {
                if (instance == null) instance = new EmergencyContactRepository(ctx);
            }
        }
        return instance;
    }

    public String userName() { return sp.getString("name", ""); }

    /** Kontak yang nomornya terisi saja. */
    public List<EmergencyContact> contacts() {
        List<EmergencyContact> out = new ArrayList<>();
        for (int i = 0; i < MAX_CONTACTS; i++) {
            EmergencyContact c = contactAt(i);
            if (!c.phone.isEmpty()) out.add(c);
        }
        return out;
    }

    public EmergencyContact contactAt(int i) {
        return new EmergencyContact(sp.getString("c" + i + "_name", ""), sp.getString("c" + i + "_phone", ""));
    }

    public void save(String name, List<EmergencyContact> slots) {
        SharedPreferences.Editor e = sp.edit().putString("name", name == null ? "" : name.trim());
        for (int i = 0; i < MAX_CONTACTS; i++) {
            EmergencyContact c = i < slots.size() ? slots.get(i) : new EmergencyContact("", "");
            e.putString("c" + i + "_name", c.name).putString("c" + i + "_phone", c.phone);
        }
        e.apply();
    }

    public String message(Location loc) {
        String who = userName().isEmpty() ? "Pengguna RAVEN" : userName();
        String where = loc == null ? "lokasi belum tersedia"
            : String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", loc.getLatitude(), loc.getLongitude());
        return "RAVEN: " + who + " mungkin butuh bantuan. Lokasi: " + where;
    }

    /** Nama & nomor dari URI hasil ACTION_PICK. null jika gagal dibaca. Query kecil, aman di main thread. */
    public EmergencyContact readPickedContact(Uri uri) {
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = app.getContentResolver().query(uri, cols, null, null, null)) {
            if (c != null && c.moveToFirst()) return new EmergencyContact(c.getString(0), c.getString(1));
        } catch (Exception ignored) {}
        return null;
    }
}
