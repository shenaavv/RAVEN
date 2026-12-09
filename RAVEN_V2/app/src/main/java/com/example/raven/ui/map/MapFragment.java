package com.example.raven.ui.map;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.RouteRepository;
import com.example.raven.data.model.Place;
import com.example.raven.sensors.SpeechInput;
import com.example.raven.tracking.TrackingManager;
import com.example.raven.tracking.TrackingState;
import com.example.raven.ui.ar.ArNavigatorActivity;
import com.example.raven.util.Fmt;
import com.example.raven.ui.chat.ChatSheet;
import com.example.raven.ui.chat.ChatViewModel;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.example.raven.ui.main.MainActivity;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.maps.android.clustering.ClusterManager;
import java.util.List;

/**
 * Layar Peta (View). State di MapsViewModel (+ ChatViewModel untuk search bar AI), keduanya di-scope ke Activity.
 * Fragment hanya: peta, izin, GPS, input, dan menggambar ulang dari LiveData.
 */
public class MapFragment extends Fragment implements OnMapReadyCallback {
    private static final String TAG = "RAVEN";

    private MapsViewModel vm;
    private ChatViewModel chatVm;
    private GoogleMap map;
    private FusedLocationProviderClient fused;
    private ClusterManager<PlaceClusterItem> clusters;
    private MarkerFactory icons;
    private RouteRenderer routeRenderer;

    private View topBar, placeSheet, rvCategories, cardActiveTracking;
    private EditText etAsk;
    private LinearProgressIndicator progress;
    private ChipGroup filterChips;
    private TextView tvName, tvEmoji, tvMeta, tvOpen, tvAddr, tvOthers, tvActiveTrackLabel, tvActiveTrackStats;
    private BottomSheetBehavior<View> sheet;
    private CategoryAdapter categoryAdapter;
    private PlaceListAdapter othersAdapter;
    private boolean syncingChips;

    private final ActivityResultLauncher<String[]> permLauncher = registerForActivityResult(
        new ActivityResultContracts.RequestMultiplePermissions(), r -> { enableMyLocation(); startLocation(); });

    private final ActivityResultLauncher<Void> camLauncher = registerForActivityResult(
        new ActivityResultContracts.TakePicturePreview(), bmp -> { if (bmp != null) askRaven("", bmp); });

    private final ActivityResultLauncher<String> camPerm = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), ok -> { if (ok) camLauncher.launch(null); });

    private final ActivityResultLauncher<String> micPerm = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), ok -> {
            if (ok) this.speech.start(); else toast(getString(R.string.speech_no_permission));
        });

    private SpeechInput speech;

    private final LocationCallback locCb = new LocationCallback() {
        @Override public void onLocationResult(@NonNull LocationResult r) { vm.onLocation(r.getLastLocation()); }
    };

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        ViewModelProvider provider = new ViewModelProvider(requireActivity());
        vm = provider.get(MapsViewModel.class);
        chatVm = provider.get(ChatViewModel.class);
        fused = LocationServices.getFusedLocationProviderClient(requireContext());
        icons = new MarkerFactory(requireContext());
        routeRenderer = new RouteRenderer(requireContext());

        topBar = v.findViewById(R.id.topBar);
        etAsk = v.findViewById(R.id.etAsk);
        progress = v.findViewById(R.id.progress);
        filterChips = v.findViewById(R.id.filterChips);
        rvCategories = v.findViewById(R.id.rvCategories);
        placeSheet = v.findViewById(R.id.placeSheet);
        tvName = v.findViewById(R.id.tvPlaceName);
        tvEmoji = v.findViewById(R.id.tvPlaceEmoji);
        tvMeta = v.findViewById(R.id.tvPlaceMeta);
        tvOpen = v.findViewById(R.id.tvPlaceOpen);
        tvAddr = v.findViewById(R.id.tvPlaceAddr);
        tvOthers = v.findViewById(R.id.tvOthers);
        cardActiveTracking = v.findViewById(R.id.cardActiveTracking);
        tvActiveTrackLabel = v.findViewById(R.id.tvActiveTrackLabel);
        tvActiveTrackStats = v.findViewById(R.id.tvActiveTrackStats);
        View btnGoToJejak = v.findViewById(R.id.btnGoToJejak);
        if (btnGoToJejak != null) {
            btnGoToJejak.setOnClickListener(x -> {
                if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).navigateToTab(R.id.tab_jejak);
                }
            });
        }

        setupSearchBar(v);
        setupFilterChips();
        setupCategories();
        setupSheet(v);

        v.findViewById(R.id.btnMyLoc).setOnClickListener(x -> vm.onMyLocationClicked());
        View sos = v.findViewById(R.id.btnSos);
        sos.setOnClickListener(x -> emergency(EmergencyActivity.REASON_SOS));
        sos.setOnLongClickListener(x -> { emergency(EmergencyActivity.REASON_SIMULATION); return true; });

        SupportMapFragment mf = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.map);
        if (mf != null) mf.getMapAsync(this);

        observeUi();
        if (state == null) {
            permLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    // ---------- Search bar = pintu masuk AI ----------
    private void setupSearchBar(View v) {
        etAsk.setOnEditorActionListener((tv, id, e) -> {
            if (id == EditorInfo.IME_ACTION_SEND || id == EditorInfo.IME_ACTION_DONE || id == EditorInfo.IME_ACTION_SEARCH) {
                String t = etAsk.getText().toString().trim();
                if (!t.isEmpty()) askRaven(t, null);
                return true;
            }
            return false;
        });
        speech = new SpeechInput(requireContext(), new SpeechInput.Listener() {
            @Override public void onListening() { etAsk.setText(""); etAsk.setHint(R.string.speech_listening); }
            @Override public void onPartial(String text) { etAsk.setText(text); }
            @Override public void onResult(String text) { etAsk.setHint(R.string.ask_hint); askRaven(text, null); }
            @Override public void onError(String msg) { etAsk.setHint(R.string.ask_hint); toast(msg); }
        });
        getViewLifecycleOwner().getLifecycle().addObserver(speech);
        v.findViewById(R.id.btnMic).setOnClickListener(x -> {
            if (speech.isActive()) { speech.stop(); etAsk.setHint(R.string.ask_hint); return; }
            if (granted(Manifest.permission.RECORD_AUDIO)) speech.start();
            else micPerm.launch(Manifest.permission.RECORD_AUDIO);
        });
        v.findViewById(R.id.btnCam).setOnClickListener(x -> {
            if (granted(Manifest.permission.CAMERA)) camLauncher.launch(null);
            else camPerm.launch(Manifest.permission.CAMERA);
        });
    }

    /** Kirim ke AI lalu buka chat untuk melihat jawabannya. */
    private void askRaven(String text, Bitmap img) {
        etAsk.setText("");
        hideKeyboard();
        chatVm.send(text, img);
        ChatSheet.show(requireActivity().getSupportFragmentManager());
    }

    // ---------- Chip filter ----------
    private void setupFilterChips() {
        filterChips.setOnCheckedStateChangeListener((g, ids) -> {
            if (syncingChips || ids.isEmpty()) return;
            int id = ids.get(0);
            vm.setFilter(id == R.id.chipFav ? MapsViewModel.Filter.FAVORIT
                : id == R.id.chipVisited ? MapsViewModel.Filter.DIKUNJUNGI
                : id == R.id.chipOpen ? MapsViewModel.Filter.BUKA : MapsViewModel.Filter.SEMUA);
        });
    }

    private static int chipFor(MapsViewModel.Filter f) {
        switch (f) {
            case FAVORIT: return R.id.chipFav;
            case DIKUNJUNGI: return R.id.chipVisited;
            case BUKA: return R.id.chipOpen;
            default: return R.id.chipAll;
        }
    }

    // ---------- Baris kategori ----------
    private void setupCategories() {
        RecyclerView rv = (RecyclerView) rvCategories;
        categoryAdapter = new CategoryAdapter(c -> {
            if (c == vm.activeCategory().getValue()) vm.clearSearch();   // ketuk lagi = tutup hasil
            else vm.searchCategory(c);
        });
        rv.setLayoutManager(new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        rv.setAdapter(categoryAdapter);
    }

    // ---------- Kartu tempat ----------
    private void setupSheet(View v) {
        sheet = BottomSheetBehavior.from(placeSheet);
        sheet.setState(BottomSheetBehavior.STATE_HIDDEN);
        sheet.setSkipCollapsed(false);
        sheet.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override public void onStateChanged(@NonNull View s, int newState) {
                if (newState == BottomSheetBehavior.STATE_HIDDEN) vm.deselect();
                updateMapPadding();
            }
            @Override public void onSlide(@NonNull View s, float offset) {}
        });
        placeSheet.post(() -> sheet.setMaxHeight((int) (((View) placeSheet.getParent()).getHeight() * 0.7f)));

        othersAdapter = new PlaceListAdapter(i -> vm.select(i, true));
        RecyclerView rv = v.findViewById(R.id.rvOthers);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(othersAdapter);

        v.findViewById(R.id.btnRoute).setOnClickListener(this::chooseRouteMode);
        v.findViewById(R.id.btnAr).setOnClickListener(x -> {
            MapsViewModel.SelectedPlace s = vm.selectedPlace().getValue();
            if (s != null) startActivity(ArNavigatorActivity.intent(requireContext(), s.place.name, s.place.lat, s.place.lng));
        });
    }

    private void bindSheet(MapsViewModel.SelectedPlace s) {
        if (s == null) {
            if (sheet.getState() != BottomSheetBehavior.STATE_HIDDEN) sheet.setState(BottomSheetBehavior.STATE_HIDDEN);
            return;
        }
        Place p = s.place;
        tvName.setText(p.name);
        tvEmoji.setText(s.emoji);
        StringBuilder meta = new StringBuilder();
        if (s.categoryLabel != null) meta.append(s.categoryLabel);
        if (p.distM > 0) meta.append(meta.length() > 0 ? " · " : "").append(p.distText());
        if (s.eta != null) meta.append(" · ").append(s.eta);
        tvMeta.setText(meta);
        PlaceUi.bindOpenStatus(tvOpen, p);
        boolean hasAddr = p.address != null && !p.address.isEmpty();
        tvAddr.setText(hasAddr ? " · " + p.address : "");
        tvAddr.setVisibility(hasAddr ? View.VISIBLE : View.GONE);

        List<Place> all = vm.places().getValue();
        int others = all == null ? 0 : all.size() - 1;
        tvOthers.setText(getString(R.string.others_count, Math.max(0, others)));
        tvOthers.setVisibility(others > 0 ? View.VISIBLE : View.GONE);
        if (all != null) othersAdapter.submit(all, s.index);

        if (sheet.getState() == BottomSheetBehavior.STATE_HIDDEN) sheet.setState(BottomSheetBehavior.STATE_COLLAPSED);
    }

    private void chooseRouteMode(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 0, 0, R.string.route_car);
        menu.getMenu().add(0, 1, 1, R.string.route_foot);
        menu.setOnMenuItemClickListener(item -> {
            vm.routeSelected(item.getItemId() == 1 ? RouteRepository.Mode.JALAN : RouteRepository.Mode.KENDARAAN);
            if (sheet.getState() == BottomSheetBehavior.STATE_EXPANDED) sheet.setState(BottomSheetBehavior.STATE_COLLAPSED);
            return true;
        });
        menu.show();
    }

    // ---------- Observasi ----------
    private void observeUi() {
        vm.loading().observe(getViewLifecycleOwner(), l -> progress.setVisibility(Boolean.TRUE.equals(l) ? View.VISIBLE : View.GONE));
        vm.message().observe(getViewLifecycleOwner(), e -> { String m = e.getIfNotHandled(); if (m != null) toast(m); });
        vm.routeInfo().observe(getViewLifecycleOwner(), e -> {
            String m = e.getIfNotHandled();
            if (m != null) Toast.makeText(requireContext(), m, Toast.LENGTH_LONG).show();
        });
        vm.searchError().observe(getViewLifecycleOwner(), e -> {
            MapsViewModel.SearchError err = e.getIfNotHandled();
            if (err == null) return;
            Snackbar.make(requireView(), err.message, Snackbar.LENGTH_INDEFINITE)
                .setAnchorView(rvCategories)
                .setAction(R.string.retry, x -> vm.searchCategory(err.category)).show();
        });
        vm.filter().observe(getViewLifecycleOwner(), f -> {
            syncingChips = true;
            filterChips.check(chipFor(f));
            syncingChips = false;
        });
        vm.activeCategory().observe(getViewLifecycleOwner(), c -> categoryAdapter.setActive(c));
        vm.categoryCounts().observe(getViewLifecycleOwner(), c -> categoryAdapter.setCounts(c));
        vm.selectedPlace().observe(getViewLifecycleOwner(), this::bindSheet);

        TrackingManager.state().observe(getViewLifecycleOwner(), state -> {
            if (state != null && state.active) {
                if (cardActiveTracking != null) cardActiveTracking.setVisibility(View.VISIBLE);
                String label = TrackingState.labelFor(requireContext(), state.type);
                if (tvActiveTrackLabel != null) tvActiveTrackLabel.setText("🏃 Sesi " + label + " Aktif");
                if (tvActiveTrackStats != null) tvActiveTrackStats.setText(Fmt.distance(state.distanceM) + " • " + Fmt.duration(state.durationSec));
            } else {
                if (cardActiveTracking != null) cardActiveTracking.setVisibility(View.GONE);
            }
        });
    }

    /** State yang butuh GoogleMap; didaftarkan setelah peta siap sehingga langsung menggambar ulang state yang ada. */
    private void observeMap() {
        vm.places().observe(getViewLifecycleOwner(), l -> renderResults());
        vm.selected().observe(getViewLifecycleOwner(), i -> renderResults());
        vm.route().observe(getViewLifecycleOwner(), r -> routeRenderer.draw(map, r));
        vm.camera().observe(getViewLifecycleOwner(), e -> {
            MapsViewModel.CameraMove c = e.getIfNotHandled();
            if (c != null) moveCamera(c);
        });
    }

    // ---------- Peta ----------
    @Override
    public void onMapReady(@NonNull GoogleMap g) {
        map = g;
        applyMapStyle();
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.getUiSettings().setZoomControlsEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setCompassEnabled(true);

        clusters = new ClusterManager<>(requireContext(), map);
        clusters.setRenderer(new PlaceClusterRenderer(requireContext(), map, clusters, icons));
        clusters.setOnClusterItemClickListener(item -> { vm.select(item.index, true); return true; });
        clusters.setOnClusterClickListener(cluster -> {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(cluster.getPosition(), map.getCameraPosition().zoom + 2f));
            return true;
        });
        map.setOnCameraIdleListener(clusters);
        map.setOnMarkerClickListener(clusters);

        topBar.post(this::updateMapPadding);
        enableMyLocation();
        startLocation();
        observeMap();
    }

    private void applyMapStyle() {
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (night != Configuration.UI_MODE_NIGHT_YES) return;
        try { map.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(), R.raw.map_night)); }
        catch (Exception e) { Log.w(TAG, "Gaya peta malam gagal dimuat: " + e.getMessage()); }
    }

    private void renderResults() {
        if (clusters == null) return;
        List<Place> list = vm.places().getValue();
        Integer sel = vm.selected().getValue();
        clusters.clearItems();
        if (list != null) {
            for (int i = 0; i < list.size(); i++) clusters.addItem(new PlaceClusterItem(list.get(i), i, sel != null && sel == i));
        }
        clusters.cluster();
    }

    /** Konten peta tidak tertutup search bar maupun kartu tempat. */
    private void updateMapPadding() {
        if (map == null || topBar == null) return;
        int bottom = sheet != null && sheet.getState() != BottomSheetBehavior.STATE_HIDDEN ? sheet.getPeekHeight() : 0;
        map.setPadding(0, topBar.getBottom(), 0, bottom);
    }

    private void moveCamera(MapsViewModel.CameraMove c) {
        if (map == null) return;
        if (c.bounds != null && !c.bounds.isEmpty()) {
            LatLngBounds.Builder b = new LatLngBounds.Builder();
            for (LatLng pt : c.bounds) b.include(pt);
            try { map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), dp(c.paddingDp))); return; }
            catch (Exception ignored) { /* layout belum siap / satu titik -> pakai target + zoom */ }
        }
        if (c.target != null) map.animateCamera(CameraUpdateFactory.newLatLngZoom(c.target, c.zoom));
    }

    @SuppressLint("MissingPermission")
    private void enableMyLocation() {
        if (map != null && granted(Manifest.permission.ACCESS_FINE_LOCATION)) map.setMyLocationEnabled(true);
    }

    @SuppressLint("MissingPermission")
    private void startLocation() {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return;
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener(requireActivity(), vm::onLocation);
        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000)
            .setMinUpdateIntervalMillis(1000)
            .build();
        fused.requestLocationUpdates(req, locCb, Looper.getMainLooper());
    }

    @Override public void onResume() {
        super.onResume();
        startLocation();
    }

    @Override public void onPause() {
        super.onPause();
        fused.removeLocationUpdates(locCb);
    }

    // ---------- Helper ----------
    private void emergency(String reason) {
        if (requireActivity() instanceof MainActivity) ((MainActivity) requireActivity()).openEmergency(reason);
    }

    private boolean granted(String p) {
        return ContextCompat.checkSelfPermission(requireContext(), p) == PackageManager.PERMISSION_GRANTED;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etAsk.getWindowToken(), 0);
        etAsk.clearFocus();
    }

    private void toast(String m) { Toast.makeText(requireContext(), m, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

}
