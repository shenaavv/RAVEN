package com.example.raven;

import android.content.Context;
import com.example.raven.data.RouteRepository;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Dash;
import com.google.android.gms.maps.model.Gap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import java.util.Arrays;
import java.util.Locale;

/**
 * Menggambar hasil RouteRepository di peta.
 * Rute jalan = garis biru solid. Garis lurus (semua sumber gagal) = putus-putus abu-abu + pesan jujur ke pengguna.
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

    public void draw(GoogleMap map, RouteRepository.RouteResult route, LatLng start, String name, int paddingPx) {
        if (map == null || route == null || route.points.isEmpty()) return;
        clear();

        PolylineOptions opt = new PolylineOptions().addAll(route.points).width(14f);
        if (route.straight) {
            opt.color(ContextCompat.getColor(ctx, R.color.grey)).width(10f)
                .pattern(Arrays.asList(new Dash(30f), new Gap(20f)));
        } else {
            opt.color(ContextCompat.getColor(ctx, R.color.primary));
        }
        line = map.addPolyline(opt);

        startMarker = map.addMarker(new MarkerOptions()
            .position(start)
            .title("📍 Lokasiku Saat Ini")
            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));

        LatLngBounds.Builder b = new LatLngBounds.Builder();
        for (LatLng pt : route.points) b.include(pt);
        try { map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), paddingPx)); }
        catch (Exception e) { map.animateCamera(CameraUpdateFactory.newLatLngZoom(route.points.get(route.points.size() - 1), 15f)); }

        String title = name != null ? name : "Tujuan";
        double km = route.distanceMeters / 1000.0;
        String msg;
        if (route.straight) {
            msg = String.format(Locale.getDefault(),
                "⚠️ Rute jalan tidak tersedia, menampilkan arah lurus ke %s (%.1f km garis lurus)", title, km);
        } else {
            int mins = Math.max(1, (int) Math.round(route.durationSeconds / 60.0));
            msg = String.format(Locale.getDefault(), "%s Rute %s ke %s\nJarak: %.1f km (Estimasi %d menit)",
                route.mode.emoji, route.mode.label.toLowerCase(Locale.ROOT), title, km, mins);
        }
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
    }
}
