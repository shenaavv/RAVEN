package com.example.raven;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Nama pengguna + maksimal 3 kontak darurat, disimpan di SharedPreferences. */
public class EmergencyPrefs {
    public static final int MAX_CONTACTS = 3;
    private static final String FILE = "raven_emergency";

    public static class Contact {
        public final String name, phone;
        public Contact(String name, String phone) { this.name = name == null ? "" : name.trim(); this.phone = phone == null ? "" : phone.trim(); }
        public String label() { return name.isEmpty() ? phone : name; }
    }

    private final SharedPreferences sp;

    public EmergencyPrefs(Context ctx) { sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    public String userName() { return sp.getString("name", ""); }

    /** Kontak yang nomornya terisi saja. */
    public List<Contact> contacts() {
        List<Contact> out = new ArrayList<>();
        for (int i = 0; i < MAX_CONTACTS; i++) {
            Contact c = contactAt(i);
            if (!c.phone.isEmpty()) out.add(c);
        }
        return out;
    }

    public Contact contactAt(int i) {
        return new Contact(sp.getString("c" + i + "_name", ""), sp.getString("c" + i + "_phone", ""));
    }

    public void save(String name, List<Contact> slots) {
        SharedPreferences.Editor e = sp.edit().putString("name", name == null ? "" : name.trim());
        for (int i = 0; i < MAX_CONTACTS; i++) {
            Contact c = i < slots.size() ? slots.get(i) : new Contact("", "");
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
}
