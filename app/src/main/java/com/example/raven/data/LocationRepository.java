package com.example.raven.data;

import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Lokasi terakhir pengguna, dipakai bersama oleh peta, chat, dan layar lain.
 * Sumbernya (FusedLocationProvider) tetap di Activity karena butuh izin & Context UI; Activity hanya meneruskan ke sini.
 */
public final class LocationRepository {
    private static final LocationRepository INSTANCE = new LocationRepository();
    private final MutableLiveData<Location> location = new MutableLiveData<>();

    private LocationRepository() {}

    public static LocationRepository get() { return INSTANCE; }

    public LiveData<Location> location() { return location; }

    /** null jika GPS belum dapat posisi. */
    public Location last() { return location.getValue(); }

    /** Panggil di main thread. */
    public void update(Location l) { if (l != null) location.setValue(l); }
}
