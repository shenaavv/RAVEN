package com.example.raven.ui.map;

import android.content.Context;
import androidx.core.content.ContextCompat;
import com.example.raven.R;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Dash;
import com.google.android.gms.maps.model.Gap;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import java.util.Arrays;

/**
 * Menggambar RouteState di peta (hanya gambar; pesan & gerak kamera diatur MapsViewModel).
 * Rute jalan = garis biru solid. Garis lurus (semua sumber gagal) = putus-putus abu-abu.
 */
public class RouteRenderer {
    private final Context ctx;
    private Polyline line;
    private Marker startMarker;

    public RouteRenderer(Context ctx) { this.ctx = ctx; }

    public void clear() {
        if (line != null) { line.remove(); line = null; }
        if (startMarker != null) { startMarker.remove(); startMarker = null; }
    }

    public void draw(GoogleMap map, MapsViewModel.RouteState state) {
        clear();
        if (map == null || state == null || state.result.points.isEmpty()) return;

        PolylineOptions opt = new PolylineOptions().addAll(state.result.points).width(14f);
        if (state.result.straight) {
            opt.color(ContextCompat.getColor(ctx, R.color.on_surface_variant)).width(10f)
                .pattern(Arrays.asList(new Dash(30f), new Gap(20f)));
        } else {
            opt.color(ContextCompat.getColor(ctx, R.color.primary));
        }
        line = map.addPolyline(opt);

        startMarker = map.addMarker(new MarkerOptions()
            .position(state.start)
            .title("📍 Lokasiku Saat Ini")
            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
    }
}
