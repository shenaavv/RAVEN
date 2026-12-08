package com.example.raven.ui.map;

import android.location.Location;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.PlaceHistory;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RecommendationRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.RouteRepository;
import com.example.raven.data.model.Place;
import com.example.raven.ui.Event;
import com.google.android.gms.maps.model.LatLng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * State layar peta: hasil pencarian (mentah + setelah filter chip), tempat terpilih, rute, kategori aktif,
 * jumlah per kategori, loading, dan event sekali pakai (pesan, gerak kamera).
 * Tidak memegang Fragment, View, maupun GoogleMap; Fragment menggambar ulang dari state ini.
 */
public class MapsViewModel extends ViewModel {

    /** Chip filter di bawah search bar. */
    public enum Filter { SEMUA, FAVORIT, DIKUNJUNGI, BUKA }

    /** Rute yang sedang ditampilkan + titik awal & tujuan. */
    public static class RouteState {
        public final RouteRepository.RouteResult result;
        public final LatLng start;
        public final String name;
        final double destLat, destLng;
        RouteState(RouteRepository.RouteResult result, LatLng start, String name, double destLat, double destLng) {
            this.result = result; this.start = start; this.name = name; this.destLat = destLat; this.destLng = destLng;
        }
    }

    /** Isi kartu tempat (bottom sheet). */
    public static class SelectedPlace {
        public final Place place;
        public final int index;
        /** Label kategori, mis. "Apotek"; null jika tidak diketahui. */
        public final String categoryLabel;
        public final String emoji;
        /** "≈5 mnt jalan kaki" (perkiraan) atau "12 mnt 🚗" (dari rute OSRM). */
        public final String eta;
        SelectedPlace(Place place, int index, String categoryLabel, String emoji, String eta) {
            this.place = place; this.index = index; this.categoryLabel = categoryLabel; this.emoji = emoji; this.eta = eta;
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

    /** Pesan gagal pencarian kategori + kategori untuk tombol "Coba lagi". */
    public static class SearchError {
        public final String message;
        public final OsmCategory category;
        SearchError(String message, OsmCategory category) { this.message = message; this.category = category; }
    }

    private static final double WALK_M_PER_MIN = 75.0;   // ±4,5 km/jam, hanya untuk perkiraan

    private final PlaceRepository placeRepo;
    private final RouteRepository routeRepo;
    private final LocationRepository locationRepo;
    private final RecommendationRepository recoRepo;

    /** Hasil mentah sebelum filter chip. */
    private List<Place> allPlaces = Collections.emptyList();
    private final MutableLiveData<List<Place>> places = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Integer> selected = new MutableLiveData<>(-1);
    private final MutableLiveData<SelectedPlace> selectedPlace = new MutableLiveData<>(null);
    private final MutableLiveData<RouteState> route = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Filter> filter = new MutableLiveData<>(Filter.SEMUA);
    private final MutableLiveData<OsmCategory> activeCategory = new MutableLiveData<>(null);
    private final MutableLiveData<Map<OsmCategory, Integer>> categoryCounts = new MutableLiveData<>(Collections.emptyMap());
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();
    /** Info rute (Toast panjang), terpisah dari message (Toast pendek). */
    private final MutableLiveData<Event<String>> routeInfo = new MutableLiveData<>();
    private final MutableLiveData<Event<SearchError>> searchError = new MutableLiveData<>();
    private final MutableLiveData<Event<CameraMove>> camera = new MutableLiveData<>();
    private boolean firstFix = true;
    private boolean cleared;

    public MapsViewModel() {
        this(PlaceRepository.get(), RouteRepository.get(), LocationRepository.get(), RecommendationRepository.get());
    }

    MapsViewModel(PlaceRepository placeRepo, RouteRepository routeRepo, LocationRepository locationRepo,
                  RecommendationRepository recoRepo) {
        this.placeRepo = placeRepo;
        this.routeRepo = routeRepo;
        this.locationRepo = locationRepo;
        this.recoRepo = recoRepo;
    }

    // ---------- State yang diamati Fragment ----------
    public LiveData<List<Place>> places() { return places; }
    public LiveData<Integer> selected() { return selected; }
    public LiveData<SelectedPlace> selectedPlace() { return selectedPlace; }
    public LiveData<RouteState> route() { return route; }
    public LiveData<Boolean> loading() { return loading; }
    public LiveData<Filter> filter() { return filter; }
    public LiveData<OsmCategory> activeCategory() { return activeCategory; }
    public LiveData<Map<OsmCategory, Integer>> categoryCounts() { return categoryCounts; }
    public LiveData<Event<String>> message() { return message; }
    public LiveData<Event<String>> routeInfo() { return routeInfo; }
    public LiveData<Event<SearchError>> searchError() { return searchError; }
    public LiveData<Event<CameraMove>> camera() { return camera; }

    public Location lastLocation() { return locationRepo.last(); }

    // ---------- Lokasi ----------
    public void onLocation(Location l) {
        if (l == null) return;
        locationRepo.update(l);
        refreshCounts();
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

    // ---------- Pencarian per kategori (baris kategori) ----------
    public void searchCategory(OsmCategory c) {
        if (c == null) return;
        Location l = locationRepo.last();
        if (l == null) { toast("Sedang mengambil lokasi GPS, tunggu sebentar..."); return; }
        activeCategory.setValue(c);
        loading.setValue(true);

        placeRepo.searchNearbyAsync(c, l.getLatitude(), l.getLongitude(), new RepoCallback<List<Place>>() {
            @Override public void onSuccess(List<Place> found) {
                if (cleared) return;
                loading.setValue(false);
                refreshCounts();
                if (found.isEmpty()) {
                    toast("Belum ada " + c.label.toLowerCase(Locale.ROOT) + " tercatat di sekitar sini (data OpenStreetMap).");
                    return;
                }
                showResults(found);
            }
            @Override public void onError(String msg) {
                if (cleared) return;
                loading.setValue(false);
                searchError.setValue(new Event<>(new SearchError(msg, c)));
            }
        });
    }

    public void clearSearch() {
        allPlaces = Collections.emptyList();
        activeCategory.setValue(null);
        places.setValue(Collections.emptyList());
        route.setValue(null);
        setSelected(-1);
    }

    /** Hasil terlihat setelah filter chip. */
    private List<Place> visible() {
        List<Place> list = places.getValue();
        return list == null ? Collections.emptyList() : list;
    }

    public void select(int i, boolean zoom) {
        List<Place> list = visible();
        if (i < 0 || i >= list.size()) return;
        setSelected(i);
        if (zoom) camera.setValue(new Event<>(CameraMove.to(latLng(list.get(i)), 15.5f)));
    }

    /** Tutup kartu tempat tanpa menghapus hasil. */
    public void deselect() { setSelected(-1); }

    private void setSelected(int i) {
        selected.setValue(i);
        updateSelectedPlace();
    }

    // ---------- Chip filter ----------
    public void setFilter(Filter f) {
        if (f == null || f == filter.getValue()) return;
        filter.setValue(f);
        applyFilter(true);
    }

    private void applyFilter(boolean announce) {
        Filter f = filter.getValue();
        List<Place> out = new ArrayList<>();
        // TODO(P5/P6): PlaceHistory akan memakai Room; pindahkan penyaringan ini ke background thread.
        PlaceHistory h = recoRepo.history();
        for (Place p : allPlaces) {
            if (f == Filter.BUKA && p.openNow != 1) continue;
            if (f == Filter.FAVORIT && h.stars(p.osmId) <= 0) continue;
            if (f == Filter.DIKUNJUNGI && !h.visited(p.osmId)) continue;
            out.add(p);
        }
        places.setValue(Collections.unmodifiableList(out));
        route.setValue(null);
        setSelected(out.isEmpty() ? -1 : 0);

        if (!announce) return;
        if (f == Filter.FAVORIT && out.isEmpty())
            toast("Belum ada tempat favorit. Akan terisi setelah fitur Jejak (beri bintang di tempat).");
        else if (f == Filter.DIKUNJUNGI && out.isEmpty())
            toast("Belum ada tempat yang dikunjungi. Akan terisi otomatis setelah fitur Jejak.");
        else if (f == Filter.BUKA && out.isEmpty() && !allPlaces.isEmpty())
            toast("Tidak ada hasil yang tercatat buka sekarang. Jam buka di OpenStreetMap sering kosong.");
    }

    // ---------- Jumlah per kategori (dari cache, tanpa request baru) ----------
    private void refreshCounts() {
        Location l = locationRepo.last();
        if (l == null) return;
        Map<OsmCategory, Integer> counts = new LinkedHashMap<>();
        for (OsmCategory c : OsmCategory.values()) {
            int n = placeRepo.cachedCount(c, l.getLatitude(), l.getLongitude());
            if (n >= 0) counts.put(c, n);
        }
        if (!counts.equals(categoryCounts.getValue())) categoryCounts.setValue(counts);
    }

    // ---------- Dari chat ----------
    /** Tombol "Rute" di chat: tampilkan semua hasil, pilih tempat itu, lalu buat rute dengan mode yang diminta. */
    public void pickFromChat(Place p, List<Place> all, RouteRepository.Mode mode) {
        List<Place> list = new ArrayList<>(all);
        if (!list.contains(p)) list.add(0, p);
        filter.setValue(Filter.SEMUA);
        activeCategory.setValue(OsmCategory.fromKey(p.category));
        showResults(list);
        select(Math.max(0, visible().indexOf(p)), true);
        route(p.lat, p.lng, p.name, mode != null ? mode : RouteRepository.Mode.KENDARAAN);
    }

    /** "Lihat semua di peta" dari chat. */
    public void showAllFromChat(List<Place> all) {
        if (all == null || all.isEmpty()) return;
        filter.setValue(Filter.SEMUA);
        activeCategory.setValue(OsmCategory.fromKey(all.get(0).category));
        showResults(new ArrayList<>(all));
    }

    private void showResults(List<Place> list) {
        allPlaces = Collections.unmodifiableList(new ArrayList<>(list));
        applyFilter(false);
        List<Place> shown = visible();
        if (shown.isEmpty()) return;

        List<LatLng> pts = new ArrayList<>();
        for (Place p : shown) pts.add(latLng(p));
        Location l = locationRepo.last();
        if (l != null) pts.add(latLng(l));
        camera.setValue(new Event<>(CameraMove.fit(pts, 70, latLng(shown.get(0)), 14f)));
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
            route.setValue(new RouteState(r, start, name, destLat, destLng));
            updateSelectedPlace();
            camera.setValue(new Event<>(CameraMove.fit(r.points, 90, r.points.get(r.points.size() - 1), 15f)));
            routeInfo.setValue(new Event<>(routeMessage(r, name)));
        });
    }

    /** Rute untuk tempat yang sedang terpilih. */
    public void routeSelected(RouteRepository.Mode mode) {
        SelectedPlace s = selectedPlace.getValue();
        if (s != null) route(s.place.lat, s.place.lng, s.place.name, mode);
    }

    private void updateSelectedPlace() {
        List<Place> list = visible();
        Integer i = selected.getValue();
        if (i == null || i < 0 || i >= list.size()) { selectedPlace.setValue(null); return; }
        Place p = list.get(i);
        OsmCategory c = OsmCategory.fromKey(p.category);
        selectedPlace.setValue(new SelectedPlace(p, i, c == null ? null : c.label, c == null ? "📍" : c.emoji, eta(p)));
    }

    /** Waktu tempuh: durasi rute OSRM jika rute ke tempat ini sudah ada, selain itu perkiraan jalan kaki (ditandai ≈). */
    private String eta(Place p) {
        RouteState r = route.getValue();
        if (r != null && !r.result.straight && Math.abs(r.destLat - p.lat) < 1e-6 && Math.abs(r.destLng - p.lng) < 1e-6) {
            int mins = Math.max(1, (int) Math.round(r.result.durationSeconds / 60.0));
            return mins + " mnt " + r.result.mode.emoji;
        }
        if (p.distM <= 0) return null;
        int mins = Math.max(1, (int) Math.round(p.distM / WALK_M_PER_MIN));
        return "≈" + mins + " mnt jalan kaki";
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
