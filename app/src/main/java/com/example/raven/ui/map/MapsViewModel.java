package com.example.raven.ui.map;

import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.RouteRepository;
import com.example.raven.data.model.Place;
import com.example.raven.ui.Event;
import com.google.android.gms.maps.model.LatLng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * State layar peta: hasil pencarian, tempat terpilih, rute, loading, dan event sekali pakai (pesan, gerak kamera).
 * Tidak memegang Activity, View, maupun GoogleMap; Activity menggambar ulang dari state ini (juga setelah layar diputar).
 */
public class MapsViewModel extends ViewModel {

    /** Rute yang sedang ditampilkan + titik awal & nama tujuan untuk digambar. */
    public static class RouteState {
        public final RouteRepository.RouteResult result;
        public final LatLng start;
        public final String name;
        RouteState(RouteRepository.RouteResult result, LatLng start, String name) {
            this.result = result; this.start = start; this.name = name;
        }
    }

    /** Perintah gerak kamera. bounds != null -> fit ke titik-titik itu; jika gagal pakai target+zoom. */
    public static class CameraMove {
        public final LatLng target;
        public final float zoom;
        public final List<LatLng> bounds;
        public final int paddingDp;
        private CameraMove(LatLng target, float zoom, List<LatLng> bounds, int paddingDp) {
            this.target = target; this.zoom = zoom; this.bounds = bounds; this.paddingDp = paddingDp;
        }
        static CameraMove to(LatLng t, float zoom) { return new CameraMove(t, zoom, null, 0); }
        static CameraMove fit(List<LatLng> pts, int paddingDp, LatLng fallback, float fallbackZoom) {
            return new CameraMove(fallback, fallbackZoom, pts, paddingDp);
        }
    }

    /** Pesan gagal pencarian + query untuk tombol "Coba lagi". */
    public static class SearchError {
        public final String message, query;
        SearchError(String message, String query) { this.message = message; this.query = query; }
    }

    private final PlaceRepository placeRepo;
    private final RouteRepository routeRepo;
    private final LocationRepository locationRepo;

    private final MutableLiveData<List<Place>> places = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Integer> selected = new MutableLiveData<>(-1);
    private final MutableLiveData<RouteState> route = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> clearVisible = new MutableLiveData<>(false);
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    /** Info rute (Toast panjang), terpisah dari message (Toast pendek) seperti perilaku lama. */
    private final MutableLiveData<Event<String>> routeInfo = new MutableLiveData<>();
    private final MutableLiveData<Event<SearchError>> searchError = new MutableLiveData<>();
    private final MutableLiveData<Event<CameraMove>> camera = new MutableLiveData<>();
    private boolean firstFix = true;
    private boolean cleared;

    public MapsViewModel() {
        this(PlaceRepository.get(), RouteRepository.get(), LocationRepository.get());
    }

    MapsViewModel(PlaceRepository placeRepo, RouteRepository routeRepo, LocationRepository locationRepo) {
        this.placeRepo = placeRepo;
        this.routeRepo = routeRepo;
        this.locationRepo = locationRepo;
    }

    // ---------- State yang diamati Activity ----------
    public LiveData<List<Place>> places() { return places; }
    public LiveData<Integer> selected() { return selected; }
    public LiveData<RouteState> route() { return route; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Boolean> clearVisible() { return clearVisible; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Event<String>> routeInfo() { return routeInfo; }
    public LiveData<Event<SearchError>> searchError() { return searchError; }
    public LiveData<Event<CameraMove>> camera() { return camera; }

    public Location lastLocation() { return locationRepo.last(); }

    // ---------- Lokasi ----------
    public void onLocation(Location l) {
        if (l == null) return;
        locationRepo.update(l);
        if (firstFix) {
            firstFix = false;
            camera.setValue(new Event<>(CameraMove.to(latLng(l), 16f)));
        }
    }

    public void onMyLocationClicked() {
        Location l = locationRepo.last();
        if (l != null) camera.setValue(new Event<>(CameraMove.to(latLng(l), 16f)));
        else toast("Lokasi belum ketemu, cek GPS ya");
    }

    // ---------- Pencarian langsung (tanpa AI) ----------
    public void search(String raw) {
        final String query = raw == null ? "" : raw.trim();
        if (query.isEmpty()) return;
        clearVisible.setValue(true);
        Location l = locationRepo.last();
        if (l == null) { toast("Sedang mengambil lokasi GPS, tunggu sebentar..."); return; }
        loading.setValue(true);

        placeRepo.searchAsync(query, l.getLatitude(), l.getLongitude(), new RepoCallback<List<Place>>() {
            @Override public void onSuccess(List<Place> found) {
                if (cleared) return;
                loading.setValue(false);
                if (found.isEmpty()) { toast("Nggak ketemu di sekitar sini"); return; }
                showResults(found);
                select(0, false);
            }
            @Override public void onError(String msg) {
                if (cleared) return;
                loading.setValue(false);
                searchError.setValue(new Event<>(new SearchError(msg, query)));
            }
        });
    }

    public void clearSearch() {
        clearVisible.setValue(false);
        places.setValue(Collections.emptyList());
        selected.setValue(-1);
        route.setValue(null);
    }

    public void select(int i, boolean zoom) {
        List<Place> list = places.getValue();
        if (list == null || i < 0 || i >= list.size()) return;
        selected.setValue(i);
        if (zoom) camera.setValue(new Event<>(CameraMove.to(latLng(list.get(i)), 15.5f)));
    }

    /** Tempat untuk tombol kompas: yang terpilih (atau pertama); null jika belum ada hasil. */
    public Place compassTarget() {
        List<Place> list = places.getValue();
        Integer sel = selected.getValue();
        int idx = Math.max(0, sel == null ? -1 : sel);
        return list != null && !list.isEmpty() && idx < list.size() ? list.get(idx) : null;
    }

    /** Dari chat (tombol "Rute"): tampilkan semua hasil di peta, pilih tempat itu, lalu buat rute dengan mode yang diminta. */
    public void pickFromChat(Place p, List<Place> all, RouteRepository.Mode mode) {
        List<Place> list = new ArrayList<>(all);
        if (!list.contains(p)) list.add(0, p);
        showResults(list);
        select(Math.max(0, list.indexOf(p)), true);
        route(p.lat, p.lng, p.name, mode != null ? mode : RouteRepository.Mode.KENDARAAN);
    }

    /** Dari chat ("Lihat semua di peta"): tampilkan semua hasil, pilih yang pertama. */
    public void showAllFromChat(List<Place> all) {
        if (all == null || all.isEmpty()) return;
        showResults(new ArrayList<>(all));
        select(0, false);
    }

    private void showResults(List<Place> list) {
        places.setValue(Collections.unmodifiableList(new ArrayList<>(list)));
        selected.setValue(-1);
        route.setValue(null);
        if (list.isEmpty()) return;

        List<LatLng> pts = new ArrayList<>();
        for (Place p : list) pts.add(latLng(p));
        Location l = locationRepo.last();
        if (l != null) pts.add(latLng(l));
        camera.setValue(new Event<>(CameraMove.fit(pts, 70, latLng(list.get(0)), 14f)));
    }

    // ---------- Rute ----------
    public void route(double destLat, double destLng, String name, RouteRepository.Mode mode) {
        Location l = locationRepo.last();
        if (l == null) { toast("Sedang mengambil lokasi GPS kamu, coba sebentar lagi..."); return; }
        loading.setValue(true);
        final LatLng start = latLng(l);

        routeRepo.routeAsync(start.latitude, start.longitude, destLat, destLng, mode, r -> {
            if (cleared) return;
            loading.setValue(false);
            if (r == null || r.points.isEmpty()) return;
            route.setValue(new RouteState(r, start, name));
            camera.setValue(new Event<>(CameraMove.fit(r.points, 90, r.points.get(r.points.size() - 1), 15f)));
            routeInfo.setValue(new Event<>(routeMessage(r, name)));
        });
    }

    /** Pesan rute yang jujur: rute jalan, atau peringatan jika hanya garis lurus. */
    static String routeMessage(RouteRepository.RouteResult r, String name) {
        String title = name != null ? name : "Tujuan";
        double km = r.distanceMeters / 1000.0;
        if (r.straight) {
            return String.format(Locale.getDefault(),
                "⚠️ Rute jalan tidak tersedia, menampilkan arah lurus ke %s (%.1f km garis lurus)", title, km);
        }
        int mins = Math.max(1, (int) Math.round(r.durationSeconds / 60.0));
        return String.format(Locale.getDefault(), "%s Rute %s ke %s\nJarak: %.1f km (Estimasi %d menit)",
            r.mode.emoji, r.mode.label.toLowerCase(Locale.ROOT), title, km, mins);
    }

    private void toast(String msg) { message.setValue(new Event<>(msg)); }

    private static LatLng latLng(Location l) { return new LatLng(l.getLatitude(), l.getLongitude()); }
    private static LatLng latLng(Place p) { return new LatLng(p.lat, p.lng); }

    @Override protected void onCleared() { cleared = true; }
}
