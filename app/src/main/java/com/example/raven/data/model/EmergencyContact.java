package com.example.raven.data.model;

/** Kontak darurat: nama (boleh kosong) + nomor telepon. */
public class EmergencyContact {
    public final String name, phone;

    public EmergencyContact(String name, String phone) {
        this.name = name == null ? "" : name.trim();
        this.phone = phone == null ? "" : phone.trim();
    }

    public String label() { return name.isEmpty() ? phone : name; }
}
