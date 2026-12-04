package com.example.raven.ui.map;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.ui.ar.ArNavigatorActivity;
import com.example.raven.ui.emergency.EmergencyActivity;
import com.example.raven.ui.emergency.EmergencySettingsActivity;
import com.example.raven.R;
import com.example.raven.data.RouteRepository;
import com.example.raven.data.model.Place;
import com.example.raven.sensors.FallDetector;
import com.example.raven.ui.chat.ChatSheet;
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
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayList;
import java.util.List;

/**
 * Layar utama (View): peta, izin, GPS, intent. Semua state & logika ada di MapsViewModel;
 * Activity hanya meneruskan aksi pengguna dan menggambar ulang dari LiveData.
 */
public class MapsActivity extends AppCompatActivity implements OnMapReadyCallback {

    private MapsViewModel vm;
    private GoogleMap map;
    private FusedLocationProviderClient fused;

    private EditText etSearch;
    private ImageButton btnClear;
    private ProgressBar progress;
    private RecyclerView rvResults;
    private View fabColumn;
    private PlaceAdapter adapter;
    private final List<Place> shown = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private RouteRenderer routeRenderer;
    private FallDetector fallDetector;

    private final ActivityResultLauncher<String[]> permLauncher = registerForActivityResult(
        new ActivityResultContracts.RequestMultiplePermissions(), r -> { enableMyLocation(); startLocation(); });

    private final LocationCallback locCb = new LocationCallback() {
        @Override public void onLocationResult(@NonNull LocationResult r) { vm.onLocation(r.getLastLocation()); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_maps);
        vm = new ViewModelProvider(this).get(MapsViewModel.class);

        etSearch = findViewById(R.id.etSearch);
        btnClear = findViewById(R.id.btnClear);
        progress = findViewById(R.id.progress);
        rvResults = findViewById(R.id.rvResults);
        fabColumn = findViewById(R.id.fabColumn);
        ExtendedFloatingActionButton fabChat = findViewById(R.id.fabChat);

        fused = LocationServices.getFusedLocationProviderClient(this);
        routeRenderer = new RouteRenderer(this);
        fallDetector = new FallDetector(this, () -> openEmergency(EmergencyActivity.REASON_FALL));
        getLifecycle().addObserver(fallDetector);

        adapter = new PlaceAdapter(shown, new PlaceAdapter.Listener() {
            @Override public void onSelect(int pos) { vm.select(pos, true); }
            @Override public void onRoute(Place p, View anchor) { chooseRouteMode(p, anchor); }
            @Override public void onAr(Place p) { openAr(p); }
        });
        rvResults.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvResults.setAdapter(adapter);
        new LinearSnapHelper().attachToRecyclerView(rvResults);

        ((SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.map)).getMapAsync(this);

        etSearch.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH) { search(etSearch.getText().toString()); return true; }
            return false;
        });
        btnClear.setOnClickListener(v -> { etSearch.setText(""); vm.clearSearch(); });

        ViewGroup chipRow = findViewById(R.id.chipRow);
        for (int i = 0; i < chipRow.getChildCount(); i++) {
            chipRow.getChildAt(i).setOnClickListener(v -> {
                String q = (String) v.getTag();
                etSearch.setText(q);
                search(q);
            });
        }

        fabChat.setOnClickListener(v -> ChatSheet.show(getSupportFragmentManager()));
        View btnSos = findViewById(R.id.btnSos);
        btnSos.setOnClickListener(v -> openEmergency(EmergencyActivity.REASON_SOS));
        btnSos.setOnLongClickListener(v -> { openEmergency(EmergencyActivity.REASON_SIMULATION); return true; });
        findViewById(R.id.btnContacts).setOnClickListener(v -> startActivity(new Intent(this, EmergencySettingsActivity.class)));
        findViewById(R.id.btnMyLoc).setOnClickListener(v -> vm.onMyLocationClicked());
        findViewById(R.id.btnCompass).setOnClickListener(v -> {
            Place p = vm.compassTarget();
            if (p != null) openAr(p);
            else startActivity(ArNavigatorActivity.intent(this));
        });

        observeUi();
        if (savedInstanceState == null) {
            permLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.CAMERA});
        }
    }

    /** State yang tidak butuh GoogleMap. */
    private void observeUi() {
        vm.loading().observe(this, l -> progress.setVisibility(Boolean.TRUE.equals(l) ? View.VISIBLE : View.GONE));
        vm.clearVisible().observe(this, v -> btnClear.setVisibility(Boolean.TRUE.equals(v) ? View.VISIBLE : View.GONE));
        vm.message().observe(this, e -> {
            String m = e.getIfNotHandled();
            if (m != null) Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
        });
        vm.routeInfo().observe(this, e -> {
            String m = e.getIfNotHandled();
            if (m != null) Toast.makeText(this, m, Toast.LENGTH_LONG).show();
        });
        vm.searchError().observe(this, e -> {
            MapsViewModel.SearchError err = e.getIfNotHandled();
            if (err == null) return;
            Snackbar.make(findViewById(android.R.id.content), err.message, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.retry, v -> search(err.query)).show();
        });
        vm.places().observe(this, list -> {
            shown.clear();
            shown.addAll(list);
            adapter.notifyDataSetChanged();
            boolean visible = !list.isEmpty();
            if (visible) rvResults.scrollToPosition(0);
            rvResults.setVisibility(visible ? View.VISIBLE : View.GONE);
            shiftUi(visible);
        });
        vm.selected().observe(this, i -> { if (i != null && i >= 0 && i < shown.size()) rvResults.smoothScrollToPosition(i); });
    }

    /** State yang butuh GoogleMap; didaftarkan setelah peta siap sehingga langsung menggambar ulang state yang ada. */
    private void observeMap() {
        vm.places().observe(this, this::renderMarkers);
        vm.selected().observe(this, this::renderSelection);
        vm.route().observe(this, r -> routeRenderer.draw(map, r));
        vm.camera().observe(this, e -> {
            MapsViewModel.CameraMove c = e.getIfNotHandled();
            if (c != null) moveCamera(c);
        });
    }

    private void openAr(Place p) { startActivity(ArNavigatorActivity.intent(this, p.name, p.lat, p.lng)); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }

    // ---------- Peta ----------
    @Override
    public void onMapReady(@NonNull GoogleMap g) {
        map = g;
        List<Place> current = vm.places().getValue();
        shiftUi(current != null && !current.isEmpty());
        map.setTrafficEnabled(true);
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.getUiSettings().setZoomControlsEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.setOnMarkerClickListener(m -> {
            Object t = m.getTag();
            if (t instanceof Integer) vm.select((Integer) t, true);
            return true;
        });
        map.setOnInfoWindowClickListener(m ->
            vm.route(m.getPosition().latitude, m.getPosition().longitude, m.getTitle(), RouteRepository.Mode.KENDARAAN));
        enableMyLocation();
        startLocation();
        observeMap();
    }

    private void renderMarkers(List<Place> list) {
        if (map == null) return;
        for (Marker m : markers) m.remove();
        markers.clear();
        for (int i = 0; i < list.size(); i++) {
            Place p = list.get(i);
            Marker m = map.addMarker(new MarkerOptions().position(new LatLng(p.lat, p.lng)).title(p.name)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            if (m == null) continue;
            m.setTag(i);
            markers.add(m);
        }
        Integer sel = vm.selected().getValue();
        renderSelection(sel);
    }

    private void renderSelection(Integer i) {
        if (map == null || i == null || i < 0 || i >= markers.size()) return;
        for (int k = 0; k < markers.size(); k++)
            markers.get(k).setIcon(BitmapDescriptorFactory.defaultMarker(k == i ? BitmapDescriptorFactory.HUE_RED : BitmapDescriptorFactory.HUE_AZURE));
        markers.get(i).showInfoWindow();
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
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener(this, vm::onLocation);
        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000)
            .setMinUpdateIntervalMillis(1000)
            .build();
        fused.requestLocationUpdates(req, locCb, Looper.getMainLooper());
    }

    // ---------- Pencarian ----------
    private void search(String raw) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        etSearch.clearFocus();
        vm.search(raw);
    }

    private void shiftUi(boolean cardsVisible) {
        fabColumn.animate().translationY(cardsVisible ? -dp(200) : 0).setDuration(200).start();
        if (map != null) map.setPadding(0, dp(140), 0, cardsVisible ? dp(200) : 0);
    }

    private void chooseRouteMode(Place p, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 0, 0, R.string.route_car);
        menu.getMenu().add(0, 1, 1, R.string.route_foot);
        menu.setOnMenuItemClickListener(item -> {
            vm.route(p.lat, p.lng, p.name,
                item.getItemId() == 1 ? RouteRepository.Mode.JALAN : RouteRepository.Mode.KENDARAAN);
            return true;
        });
        menu.show();
    }

    // ---------- Mode darurat (logika ada di FallDetector/EmergencyActivity) ----------
    private void openEmergency(String reason) {
        fallDetector.markTriggered();
        startActivity(EmergencyActivity.intent(this, reason, vm.lastLocation()));
    }

    @Override protected void onResume() {
        super.onResume();
        startLocation();
    }

    @Override protected void onPause() {
        super.onPause();
        fused.removeLocationUpdates(locCb);
    }
}
