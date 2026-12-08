package com.example.raven.ui.map;

import android.content.Context;
import androidx.annotation.NonNull;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.maps.android.clustering.Cluster;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.clustering.view.DefaultClusterRenderer;

/** Hasil pencarian = stiker emoji kategori (terpilih = lebih besar + cincin primer); berdekatan = gelembung "+N". */
class PlaceClusterRenderer extends DefaultClusterRenderer<PlaceClusterItem> {
    private final MarkerFactory icons;

    PlaceClusterRenderer(Context ctx, GoogleMap map, ClusterManager<PlaceClusterItem> cm, MarkerFactory icons) {
        super(ctx, map, cm);
        this.icons = icons;
        setMinClusterSize(4);
    }

    @Override
    protected void onBeforeClusterItemRendered(@NonNull PlaceClusterItem item, @NonNull MarkerOptions opt) {
        String emoji = item.emoji();
        if (emoji != null) opt.icon(icons.sticker(emoji, item.selected, false)).anchor(0.5f, 0.5f);
        else opt.icon(icons.pin(item.selected)).anchor(0.5f, 1f);
        opt.title(item.getTitle()).zIndex(item.selected ? 10f : 0f);
    }

    @Override
    protected void onClusterItemUpdated(@NonNull PlaceClusterItem item, @NonNull Marker marker) {
        String emoji = item.emoji();
        if (emoji != null) { marker.setIcon(icons.sticker(emoji, item.selected, false)); marker.setAnchor(0.5f, 0.5f); }
        else { marker.setIcon(icons.pin(item.selected)); marker.setAnchor(0.5f, 1f); }
        marker.setZIndex(item.selected ? 10f : 0f);
    }

    @Override
    protected void onBeforeClusterRendered(@NonNull Cluster<PlaceClusterItem> cluster, @NonNull MarkerOptions opt) {
        opt.icon(icons.cluster(cluster.getSize())).anchor(0.5f, 0.5f);
    }

    @Override
    protected void onClusterUpdated(@NonNull Cluster<PlaceClusterItem> cluster, @NonNull Marker marker) {
        marker.setIcon(icons.cluster(cluster.getSize()));
    }

    /** Tempat terpilih tidak pernah ikut tergabung di cluster agar selalu terlihat. */
    @Override
    protected boolean shouldRenderAsCluster(@NonNull Cluster<PlaceClusterItem> cluster) {
        for (PlaceClusterItem i : cluster.getItems()) if (i.selected) return false;
        return super.shouldRenderAsCluster(cluster);
    }
}
