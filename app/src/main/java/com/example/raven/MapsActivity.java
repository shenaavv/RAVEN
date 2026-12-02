package com.example.raven;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.PopupMenu;
import android.widget.Toast;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RouteRepository;
import com.google.android.material.snackbar.Snackbar;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Layar utama: peta ala Google Maps + pencarian tempat langsung (Places API).
 * Tombol kuning "Tanya RAVEN" membuka chatbot AI. Sensor: GPS, Kamera, Accelerometer, Magnetometer.
 */
public class MapsActivity extends AppCompatActivity implements OnMapReadyCallback, ChatSheet.Host {

    private GoogleMap map;
    private FusedLocationProviderClient fused;
    private Location myLoc;
    private boolean firstFix = true;
    private int selectedIndex = -1;

    private EditText etSearch;
    private ImageButton btnClear;
    private ProgressBar progress;
    private RecyclerView rvResults;
    private View fabColumn;
    private PlaceAdapter adapter;
    private final List<Place> places = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private RouteRenderer routeRenderer;

    private ChatSheet chat;
    private EmergencyDetector detector;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<Void> camLauncher = registerForActivityResult(
        new ActivityResultContracts.TakePicturePreview(), bmp -> {
            if (bmp != null && chat != null) chat.sendImage(bmp);
        });

    private final ActivityResultLauncher<String[]> permLauncher = registerForActivityResult(
        new ActivityResultContracts.RequestMultiplePermissions(), r -> { enableMyLocation(); startLocation(); });

    private final LocationCallback locCb = new LocationCallback() {
        @Override public void onLocationResult(@NonNull LocationResult r) {
            if (r.getLastLocation() != null) {
                myLoc = r.getLastLocation();
                if (firstFix && map != null) {
                    firstFix = false;
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(myLoc.getLatitude(), myLoc.getLongitude()), 16f));
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_maps);

        etSearch = findViewById(R.id.etSearch);
        btnClear = findViewById(R.id.btnClear);
        progress = findViewById(R.id.progress);
        rvResults = findViewById(R.id.rvResults);
        fabColumn = findViewById(R.id.fabColumn);
        ExtendedFloatingActionButton fabChat = findViewById(R.id.fabChat);

        fused = LocationServices.getFusedLocationProviderClient(this);
        routeRenderer = new RouteRenderer(this);
        detector = new EmergencyDetector(this, () -> openEmergency(EmergencyActivity.REASON_FALL));

        adapter = new PlaceAdapter(places, new PlaceAdapter.Listener() {
            @Override public void onSelect(int pos) { select(pos, true); }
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
        btnClear.setOnClickListener(v -> clearSearch());

        ViewGroup chipRow = findViewById(R.id.chipRow);
        for (int i = 0; i < chipRow.getChildCount(); i++) {
            View chip = chipRow.getChildAt(i);
            chip.setOnClickListener(v -> {
                String q = (String) v.getTag();
                etSearch.setText(q);
                search(q);
            });
        }

        fabChat.setOnClickListener(v -> openChat());
        View btnSos = findViewById(R.id.btnSos);
        btnSos.setOnClickListener(v -> openEmergency(EmergencyActivity.REASON_SOS));
        btnSos.setOnLongClickListener(v -> { openEmergency(EmergencyActivity.REASON_SIMULATION); return true; });
        findViewById(R.id.btnContacts).setOnClickListener(v -> startActivity(new Intent(this, EmergencySettingsActivity.class)));
        findViewById(R.id.btnMyLoc).setOnClickListener(v -> {
            if (myLoc != null && map != null)
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(myLoc.getLatitude(), myLoc.getLongitude()), 16f));
            else Toast.makeText(this, "Lokasi belum ketemu, cek GPS ya", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnCompass).setOnClickListener(v -> {
            int idx = Math.max(0, selectedIndex);
            if (!places.isEmpty() && idx < places.size()) openAr(places.get(idx));
            else startActivity(ArNavigatorActivity.intent(this));
        });

        permLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.CAMERA});
    }

    private void openAr(Place p) { startActivity(ArNavigatorActivity.intent(this, p.name, p.lat, p.lng)); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }

    // ---------- Peta ----------
    @SuppressLint("MissingPermission")
    @Override
    public void onMapReady(@NonNull GoogleMap g) {
        map = g;
        map.setPadding(0, dp(140), 0, 0);
        map.setTrafficEnabled(true);
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.getUiSettings().setZoomControlsEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.setOnMarkerClickListener(m -> {
            Object t = m.getTag();
            if (t instanceof Integer) select((Integer) t, true);
            return true;
        });
        map.setOnInfoWindowClickListener(m -> showRouteInApp(m.getPosition().latitude, m.getPosition().longitude, m.getTitle(), RouteRepository.Mode.KENDARAAN));
        enableMyLocation();
        startLocation();
    }

    @SuppressLint("MissingPermission")
    private void enableMyLocation() {
        if (map != null && granted(Manifest.permission.ACCESS_FINE_LOCATION)) map.setMyLocationEnabled(true);
    }

    @SuppressLint("MissingPermission")
    private void startLocation() {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return;

        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener(this, loc -> {
            if (loc != null) {
                myLoc = loc;
                if (firstFix && map != null) {
                    firstFix = false;
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(myLoc.getLatitude(), myLoc.getLongitude()), 16f));
                }
            }
        });

        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000)
            .setMinUpdateIntervalMillis(1000)
            .build();
        fused.requestLocationUpdates(req, locCb, Looper.getMainLooper());
    }

    // ---------- Pencarian langsung (tanpa AI) ----------
    private void search(String raw) {
        final String query = raw.trim();
        if (query.isEmpty()) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        etSearch.clearFocus();
        btnClear.setVisibility(View.VISIBLE);
        final Location l = myLocation();
        if (l == null) { Toast.makeText(this, "Sedang mengambil lokasi GPS, tunggu sebentar...", Toast.LENGTH_SHORT).show(); return; }
        progress.setVisibility(View.VISIBLE);

        io.execute(() -> {
            List<Place> found = new ArrayList<>();
            String err = null;
            try { found = PlaceRepository.search(query, l.getLatitude(), l.getLongitude()); }
            catch (PlaceRepository.PlaceException e) { err = e.getMessage(); }
            final List<Place> f = found;
            final String er = err;
            main.post(() -> {
                progress.setVisibility(View.GONE);
                if (er != null) {
                    Snackbar.make(findViewById(android.R.id.content), er, Snackbar.LENGTH_INDEFINITE)
                        .setAction(R.string.retry, v -> search(query)).show();
                    return;
                }
                if (f.isEmpty()) { Toast.makeText(this, "Nggak ketemu di sekitar sini", Toast.LENGTH_SHORT).show(); return; }
                showResults(f);
                select(0, false);
            });
        });
    }

    private void showResults(List<Place> list) {
        places.clear();
        places.addAll(list);
        adapter.notifyDataSetChanged();
        rvResults.scrollToPosition(0);
        rvResults.setVisibility(View.VISIBLE);
        shiftUi(true);

        if (map == null) return;
        routeRenderer.clear();
        map.clear();
        markers.clear();
        LatLngBounds.Builder b = new LatLngBounds.Builder();
        for (int i = 0; i < places.size(); i++) {
            Place p = places.get(i);
            LatLng ll = new LatLng(p.lat, p.lng);
            Marker m = map.addMarker(new MarkerOptions().position(ll).title(p.name)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            m.setTag(i);
            markers.add(m);
            b.include(ll);
        }
        if (myLoc != null) b.include(new LatLng(myLoc.getLatitude(), myLoc.getLongitude()));
        try { map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), dp(70))); }
        catch (Exception e) { map.animateCamera(CameraUpdateFactory.newLatLngZoom(markers.get(0).getPosition(), 14f)); }
    }

    private void select(int i, boolean zoom) {
        if (i < 0 || i >= markers.size()) return;
        selectedIndex = i;
        for (int k = 0; k < markers.size(); k++)
            markers.get(k).setIcon(BitmapDescriptorFactory.defaultMarker(k == i ? BitmapDescriptorFactory.HUE_RED : BitmapDescriptorFactory.HUE_AZURE));
        markers.get(i).showInfoWindow();
        if (zoom) map.animateCamera(CameraUpdateFactory.newLatLngZoom(markers.get(i).getPosition(), 15.5f));
        rvResults.smoothScrollToPosition(i);
    }

    private void clearSearch() {
        etSearch.setText("");
        btnClear.setVisibility(View.GONE);
        places.clear();
        markers.clear();
        selectedIndex = -1;
        adapter.notifyDataSetChanged();
        routeRenderer.clear();
        if (map != null) map.clear();
        rvResults.setVisibility(View.GONE);
        shiftUi(false);
    }

    private void shiftUi(boolean cardsVisible) {
        fabColumn.animate().translationY(cardsVisible ? -dp(200) : 0).setDuration(200).start();
        if (map != null) map.setPadding(0, dp(140), 0, cardsVisible ? dp(200) : 0);
    }

    /** Menampilkan rute jalan raya (mengikuti jalur jalan) langsung di dalam peta aplikasi RAVEN. */
    private void chooseRouteMode(Place p, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 0, 0, R.string.route_car);
        menu.getMenu().add(0, 1, 1, R.string.route_foot);
        menu.setOnMenuItemClickListener(item -> {
            showRouteInApp(p.lat, p.lng, p.name,
                item.getItemId() == 1 ? RouteRepository.Mode.JALAN : RouteRepository.Mode.KENDARAAN);
            return true;
        });
        menu.show();
    }

    private void showRouteInApp(double destLat, double destLng, String name, RouteRepository.Mode mode) {
        if (map == null) return;
        Location l = myLocation();
        if (l == null) {
            Toast.makeText(this, "Sedang mengambil lokasi GPS kamu, coba sebentar lagi...", Toast.LENGTH_SHORT).show();
            return;
        }

        progress.setVisibility(View.VISIBLE);

        final double startLat = l.getLatitude();
        final double startLng = l.getLongitude();

        io.execute(() -> {
            RouteRepository.RouteResult route = RouteRepository.route(startLat, startLng, destLat, destLng, mode);
            main.post(() -> {
                progress.setVisibility(View.GONE);
                routeRenderer.draw(map, route, new LatLng(startLat, startLng), name, dp(90));
            });
        });
    }

    // ---------- Chatbot AI ----------
    private void openChat() {
        if (chat == null) chat = new ChatSheet(this, this);
        chat.show();
    }

    @Override
    public Location myLocation() {
        return myLoc;
    }

    @Override
    public void onPickPlace(Place p, List<Place> all) {
        showResults(new ArrayList<>(all));
        select(Math.max(0, all.indexOf(p)), true);
        showRouteInApp(p.lat, p.lng, p.name, RouteRepository.Mode.KENDARAAN);
    }

    @Override
    public void requestCamera() {
        if (granted(Manifest.permission.CAMERA)) camLauncher.launch(null);
        else permLauncher.launch(new String[]{Manifest.permission.CAMERA});
    }

    // ---------- Mode darurat (logika ada di EmergencyDetector/EmergencyActivity) ----------
    private void openEmergency(String reason) {
        detector.markTriggered();
        startActivity(EmergencyActivity.intent(this, reason, myLoc));
    }

    @Override protected void onResume() {
        super.onResume();
        detector.start();
        startLocation();
    }
    @Override protected void onPause() {
        super.onPause();
        detector.stop();
        fused.removeLocationUpdates(locCb);
    }
}