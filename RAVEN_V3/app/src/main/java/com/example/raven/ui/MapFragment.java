package com.example.raven.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.raven.ui.main.MainActivity;
import com.example.raven.R;
import com.example.raven.data.CaptureZone;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.PlaceRepository;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.RouteRepository;
import com.example.raven.data.model.Place;
import com.example.raven.tracking.TrackingState;
import com.example.raven.ui.ar.ArNavigatorActivity;
import com.example.raven.util.Fmt;
import com.example.raven.util.Geo;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.Dash;
import com.google.android.gms.maps.model.Gap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Peta: posisi live, zona rebutan, rute sesi, dan kontrol mulai/akhiri. Diperkaya fitur RAVEN:
 * tempat terdekat per kategori (OpenStreetMap), rute ke target (OSRM), dan mode navigasi AR.
 */
public class MapFragment extends Fragment {

    private static final int MAX_PLACE_MARKERS = 30;

    /** Tujuan untuk tombol Rute / AR: zona atau tempat yang ditandai di peta. */
    private static final class Target {
        final String name;
        final double lat;
        final double lng;

        Target(String name, double lat, double lng) {
            this.name = name;
            this.lat = lat;
            this.lng = lng;
        }
    }

    private GameViewModel viewModel;
    private GoogleMap map;
    private String sport = "RUN";
    private boolean cameraCentered = false;

    private Polyline polyline;
    private Polyline routeLine;
    private Target target;
    private OsmCategory activeCategory;
    private final List<Marker> placeMarkers = new ArrayList<>();
    private final List<Marker> zoneMarkers = new ArrayList<>();
    private final List<Circle> zoneCircles = new ArrayList<>();

    private MaterialButton btnRun;
    private MaterialButton btnWalk;
    private MaterialButton btnCycle;
    private MaterialButton btnStart;
    private MaterialButton btnStop;
    private TextView tvLabel;
    private TextView tvDistance;
    private TextView tvTime;
    private TextView tvPace;
    private TextView tvSteps;
    private TextView tvSensorLine;
    private TextView tvPermission;
    private TextView tvTarget;
    private TextView tvPlacesStatus;
    private ChipGroup chipCategories;
    private LinearLayout zoneContainer;

    public MapFragment() {
        super(R.layout.fragment_map);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GameViewModel.class);

        btnRun = view.findViewById(R.id.btn_run);
        btnWalk = view.findViewById(R.id.btn_walk);
        btnCycle = view.findViewById(R.id.btn_cycle);
        btnStart = view.findViewById(R.id.btn_start_track);
        btnStop = view.findViewById(R.id.btn_stop_track);
        tvLabel = view.findViewById(R.id.tv_session_label);
        tvDistance = view.findViewById(R.id.tv_map_distance);
        tvTime = view.findViewById(R.id.tv_map_time);
        tvPace = view.findViewById(R.id.tv_map_pace);
        tvSteps = view.findViewById(R.id.tv_map_steps);
        tvSensorLine = view.findViewById(R.id.tv_sensor_line);
        tvPermission = view.findViewById(R.id.tv_permission);
        zoneContainer = view.findViewById(R.id.ll_zones);
        MaterialButton permissionButton = view.findViewById(R.id.btn_permission);
        tvTarget = view.findViewById(R.id.tv_target);
        tvPlacesStatus = view.findViewById(R.id.tv_places_status);
        chipCategories = view.findViewById(R.id.chip_categories);

        buildCategoryChips();
        view.findViewById(R.id.btn_route).setOnClickListener(v -> routeToTarget());
        view.findViewById(R.id.btn_ar).setOnClickListener(v -> openAr());

        SupportMapFragment mapFragment;
        Fragment existing = getChildFragmentManager().findFragmentById(R.id.map_container);
        if (existing instanceof SupportMapFragment) {
            mapFragment = (SupportMapFragment) existing;
        } else {
            mapFragment = SupportMapFragment.newInstance();
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.map_container, mapFragment)
                    .commit();
        }
        mapFragment.getMapAsync(this::onMapReady);

        selectSport("RUN");

        btnRun.setOnClickListener(v -> selectSport("RUN"));
        btnWalk.setOnClickListener(v -> selectSport("WALK"));
        btnCycle.setOnClickListener(v -> selectSport("CYCLE"));

        btnStart.setOnClickListener(v -> {
            MainActivity activity = (MainActivity) requireActivity();
            if (!activity.hasLocationPermission()) {
                activity.requestPermissionsAgain();
                Toast.makeText(requireContext(), "Beri izin lokasi dulu", Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.startTracking(sport);
        });
        btnStop.setOnClickListener(v -> viewModel.stopTracking());

        if (permissionButton != null) {
            permissionButton.setOnClickListener(v ->
                    ((MainActivity) requireActivity()).requestPermissionsAgain());
        }

        viewModel.tracking().observe(getViewLifecycleOwner(), this::renderTracking);
        viewModel.zones().observe(getViewLifecycleOwner(), this::renderZones);
        viewModel.currentLocation().observe(getViewLifecycleOwner(), this::onLocationChanged);
    }

    // ------------------------------------------------------------------
    // Peta
    // ------------------------------------------------------------------

    private void onMapReady(GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(false);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.setMapType(GoogleMap.MAP_TYPE_NORMAL);
        applyNightStyle();
        map.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof Target) {
                target = (Target) tag;
                updateTargetLabel();
            }
            return false; // tetap tampilkan info window bawaan
        });
        enableMyLocation();

        renderZones(viewModel.zones().getValue());
        TrackingState state = viewModel.tracking().getValue();
        if (state != null) {
            drawRoute(state.points);
        }
    }

    private void enableMyLocation() {
        if (map == null || !isAdded()) {
            return;
        }
        boolean granted =
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                        || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            return;
        }
        try {
            map.setMyLocationEnabled(true);
        } catch (SecurityException ignored) {
            // Izin dicabut di tengah jalan.
        }
    }

    private void onLocationChanged(double[] location) {
        if (location == null) {
            return;
        }
        renderZoneList(viewModel.zones().getValue(), location);
        updateTargetLabel();
        if (map != null && !cameraCentered) {
            LatLng target = new LatLng(location[0], location[1]);
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 17f));
            cameraCentered = true;
        }
    }

    private void renderZones(List<CaptureZone> zones) {
        if (map == null || zones == null) {
            return;
        }
        for (Marker marker : zoneMarkers) {
            marker.remove();
        }
        zoneMarkers.clear();
        for (Circle circle : zoneCircles) {
            circle.remove();
        }
        zoneCircles.clear();

        for (CaptureZone zone : zones) {
            LatLng center = new LatLng(zone.lat, zone.lng);
            int zoneColor = ContextCompat.getColor(requireContext(),
                    zone.captured ? R.color.primary : R.color.warning);
            zoneCircles.add(map.addCircle(new CircleOptions()
                    .center(center)
                    .radius(zone.radiusM)
                    .fillColor(ColorUtils.setAlphaComponent(zoneColor, 0x2E))
                    .strokeColor(zoneColor)
                    .strokeWidth(3f)));

            Marker zoneMarker = map.addMarker(new MarkerOptions()
                    .position(center)
                    .title(zone.name)
                    .snippet(zone.captured
                            ? "Sudah direbut"
                            : "+" + zone.rewardXp + " XP • +" + zone.rewardCoins + " koin")
                    .icon(BitmapDescriptorFactory.defaultMarker(zone.captured
                            ? BitmapDescriptorFactory.HUE_GREEN
                            : BitmapDescriptorFactory.HUE_ORANGE)));
            if (zoneMarker != null) {
                zoneMarker.setTag(new Target(zone.name, zone.lat, zone.lng));
                zoneMarkers.add(zoneMarker);
            }
        }
        renderZoneList(zones, viewModel.currentLocation().getValue());
        updateTargetLabel();
    }

    private void renderZoneList(List<CaptureZone> zones, double[] here) {
        if (zoneContainer == null || !isAdded()) {
            return;
        }
        zoneContainer.removeAllViews();
        if (zones == null || zones.isEmpty()) {
            return;
        }

        List<CaptureZone> active = new ArrayList<>();
        for (CaptureZone zone : zones) {
            if (!zone.captured) {
                active.add(zone);
            }
        }
        if (active.isEmpty()) {
            TextView tv = buildRow("Semua zona di sekitarmu sudah dikuasai.");
            zoneContainer.addView(tv);
            return;
        }

        if (here != null) {
            Collections.sort(active, (a, b) -> Double.compare(
                    Geo.distanceMeters(here[0], here[1], a.lat, a.lng),
                    Geo.distanceMeters(here[0], here[1], b.lat, b.lng)));
        }

        int shown = 0;
        for (CaptureZone zone : active) {
            if (shown >= 4) {
                break;
            }
            String distance = here == null
                    ? "-"
                    : Fmt.distance(Geo.distanceMeters(here[0], here[1], zone.lat, zone.lng));
            zoneContainer.addView(buildRow(zone.name + "  •  " + distance));
            shown++;
        }
    }

    private TextView buildRow(String text) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface));
        tv.setTextSize(12f);
        tv.setPadding(0, 6, 0, 0);
        return tv;
    }

    // ------------------------------------------------------------------
    // Sesi
    // ------------------------------------------------------------------

    private void renderTracking(TrackingState state) {
        if (state == null || !isAdded()) {
            return;
        }
        boolean active = state.active;

        btnStart.setVisibility(active ? View.GONE : View.VISIBLE);
        btnStop.setVisibility(active ? View.VISIBLE : View.GONE);
        btnRun.setEnabled(!active);
        btnWalk.setEnabled(!active);
        btnCycle.setEnabled(!active);

        tvLabel.setText(active ? "SESI " + state.type : "PILIH AKTIVITAS");
        tvDistance.setText(Fmt.distance(state.distanceM));
        tvTime.setText(Fmt.duration(state.durationSec));
        tvPace.setText(Fmt.pace(state.paceSecPerKm()));
        tvSteps.setText(String.valueOf(state.steps));
        tvSensorLine.setText("Sensor: guncangan " + state.shakeCount
                + " • cahaya " + (int) state.lightLux + " lux");

        drawRoute(state.points);

        if (state.message != null) {
            Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show();
            viewModel.clearMessage();
        }
    }

    private void drawRoute(List<double[]> points) {
        if (map == null || points == null) {
            return;
        }
        List<LatLng> path = new ArrayList<>();
        for (double[] point : points) {
            path.add(new LatLng(point[0], point[1]));
        }
        if (path.size() < 2) {
            return;
        }
        if (polyline == null) {
            polyline = map.addPolyline(new PolylineOptions().width(10f)
                    .color(ContextCompat.getColor(requireContext(), R.color.primary)));
        }
        polyline.setPoints(path);
    }

    // ------------------------------------------------------------------
    // RAVEN: gaya malam, tempat terdekat, rute, dan AR
    // ------------------------------------------------------------------

    private void applyNightStyle() {
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (map == null || night != Configuration.UI_MODE_NIGHT_YES) {
            return;
        }
        try {
            map.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(), R.raw.map_night));
        } catch (Resources.NotFoundException ignored) {
            // Gaya malam tidak ditemukan: pakai gaya bawaan.
        }
    }

    private void buildCategoryChips() {
        chipCategories.removeAllViews();
        for (OsmCategory category : OsmCategory.values()) {
            Chip chip = (Chip) getLayoutInflater()
                    .inflate(R.layout.item_chip_category, chipCategories, false);
            chip.setId(View.generateViewId());
            chip.setText(category.emoji + " " + category.label);
            chip.setTag(category);
            chipCategories.addView(chip);
        }
        chipCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                activeCategory = null;
                clearPlaces();
                return;
            }
            Chip chip = group.findViewById(checkedIds.get(0));
            if (chip != null && chip.getTag() instanceof OsmCategory) {
                loadPlaces((OsmCategory) chip.getTag());
            }
        });
    }

    private void loadPlaces(final OsmCategory category) {
        activeCategory = category;
        Location here = LocationRepository.get().last();
        if (here == null) {
            chipCategories.clearCheck();
            showPlacesStatus(getString(R.string.map_need_location));
            return;
        }
        showPlacesStatus(getString(R.string.map_places_loading, category.label));
        PlaceRepository.get().searchNearbyAsync(category, here.getLatitude(), here.getLongitude(),
                new RepoCallback<List<Place>>() {
                    @Override
                    public void onSuccess(List<Place> places) {
                        if (!isAdded() || activeCategory != category) {
                            return;
                        }
                        renderPlaces(category, places);
                    }

                    @Override
                    public void onError(String userMessage) {
                        if (!isAdded() || activeCategory != category) {
                            return;
                        }
                        clearPlaceMarkers();
                        showPlacesStatus(userMessage);
                    }
                });
    }

    private void renderPlaces(OsmCategory category, List<Place> places) {
        clearPlaceMarkers();
        if (map == null || places == null || places.isEmpty()) {
            showPlacesStatus(getString(R.string.map_places_none, category.label));
            return;
        }
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        int shown = 0;
        for (Place place : places) {
            if (shown >= MAX_PLACE_MARKERS) {
                break;
            }
            LatLng position = new LatLng(place.lat, place.lng);
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(position)
                    .title(category.emoji + " " + place.name)
                    .snippet(place.distText() + " • " + place.openText())
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            if (marker != null) {
                marker.setTag(new Target(place.name, place.lat, place.lng));
                placeMarkers.add(marker);
                bounds.include(position);
                shown++;
            }
        }
        showPlacesStatus(getString(R.string.map_places_count, shown, category.label)
                + "  •  " + getString(R.string.osm_attribution));
        Location here = LocationRepository.get().last();
        if (here != null) {
            bounds.include(new LatLng(here.getLatitude(), here.getLongitude()));
        }
        try {
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), 120));
        } catch (RuntimeException ignored) {
            // Peta belum punya ukuran / bounds kosong: biarkan kamera apa adanya.
        }
    }

    private void clearPlaces() {
        clearPlaceMarkers();
        if (tvPlacesStatus != null) {
            tvPlacesStatus.setVisibility(View.GONE);
        }
    }

    private void clearPlaceMarkers() {
        for (Marker marker : placeMarkers) {
            marker.remove();
        }
        placeMarkers.clear();
    }

    private void showPlacesStatus(String text) {
        if (tvPlacesStatus == null) {
            return;
        }
        tvPlacesStatus.setText(text);
        tvPlacesStatus.setVisibility(View.VISIBLE);
    }

    /** Target aktif: yang dipilih lewat marker, atau zona belum direbut yang paling dekat. */
    private Target resolveTarget() {
        if (target != null) {
            return target;
        }
        List<CaptureZone> zones = viewModel.zones().getValue();
        double[] here = viewModel.currentLocation().getValue();
        if (zones == null) {
            return null;
        }
        CaptureZone best = null;
        double bestDistance = Double.MAX_VALUE;
        for (CaptureZone zone : zones) {
            if (zone.captured) {
                continue;
            }
            double d = here == null ? 0.0 : Geo.distanceMeters(here[0], here[1], zone.lat, zone.lng);
            if (best == null || d < bestDistance) {
                best = zone;
                bestDistance = d;
            }
        }
        return best == null ? null : new Target(best.name, best.lat, best.lng);
    }

    private void updateTargetLabel() {
        if (tvTarget == null || !isAdded()) {
            return;
        }
        Target t = resolveTarget();
        if (t == null) {
            tvTarget.setText(R.string.map_no_target);
            return;
        }
        double[] here = viewModel.currentLocation().getValue();
        String distance = here == null
                ? ""
                : "  •  " + Fmt.distance(Geo.distanceMeters(here[0], here[1], t.lat, t.lng));
        tvTarget.setText("🎯 " + t.name + distance);
    }

    private void openAr() {
        Target t = resolveTarget();
        if (t == null) {
            Toast.makeText(requireContext(), R.string.map_no_target, Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(ArNavigatorActivity.intent(requireContext(), t.name, t.lat, t.lng));
    }

    private void routeToTarget() {
        final Target t = resolveTarget();
        if (t == null) {
            Toast.makeText(requireContext(), R.string.map_no_target, Toast.LENGTH_SHORT).show();
            return;
        }
        double[] here = viewModel.currentLocation().getValue();
        if (here == null) {
            Toast.makeText(requireContext(), R.string.map_need_location, Toast.LENGTH_SHORT).show();
            return;
        }
        RouteRepository.Mode mode = "CYCLE".equals(sport)
                ? RouteRepository.Mode.KENDARAAN
                : RouteRepository.Mode.JALAN;
        RouteRepository.get().routeAsync(here[0], here[1], t.lat, t.lng, mode, result -> {
            if (!isAdded() || map == null || result.points.isEmpty()) {
                return;
            }
            drawTargetRoute(result);
            if (result.straight) {
                Toast.makeText(requireContext(), R.string.map_route_straight, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(requireContext(), getString(R.string.map_route_info,
                        result.mode.emoji + " " + result.mode.label,
                        Fmt.distance(result.distanceMeters),
                        Math.max(1, (int) Math.round(result.durationSeconds / 60.0))),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void drawTargetRoute(RouteRepository.RouteResult result) {
        if (routeLine != null) {
            routeLine.remove();
            routeLine = null;
        }
        PolylineOptions options = new PolylineOptions().addAll(result.points).width(14f);
        if (result.straight) {
            options.color(ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
                    .width(10f)
                    .pattern(Arrays.asList(new Dash(30f), new Gap(20f)));
        } else {
            options.color(ContextCompat.getColor(requireContext(), R.color.primary));
        }
        routeLine = map.addPolyline(options);

        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        for (LatLng point : result.points) {
            bounds.include(point);
        }
        try {
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), 120));
        } catch (RuntimeException ignored) {
            // Peta belum punya ukuran: lewati gerak kamera.
        }
    }

    private void selectSport(String type) {
        sport = type;
        styleSport(btnRun, "RUN".equals(type));
        styleSport(btnWalk, "WALK".equals(type));
        styleSport(btnCycle, "CYCLE".equals(type));
    }

    private void styleSport(MaterialButton button, boolean selected) {
        if (button == null || !isAdded()) {
            return;
        }
        int background = ContextCompat.getColor(requireContext(),
                selected ? R.color.primary : R.color.outline);
        int text = ContextCompat.getColor(requireContext(),
                selected ? R.color.on_color : R.color.on_surface);
        button.setBackgroundTintList(ColorStateList.valueOf(background));
        button.setTextColor(text);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (tvPermission != null && isAdded()) {
            boolean granted = ((MainActivity) requireActivity()).hasLocationPermission();
            tvPermission.setVisibility(granted ? View.GONE : View.VISIBLE);
        }
        enableMyLocation();
    }
}
