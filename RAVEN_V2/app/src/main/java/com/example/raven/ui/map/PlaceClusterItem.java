package com.example.raven.ui.map;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.model.Place;
import com.google.android.gms.maps.model.LatLng;
import com.google.maps.android.clustering.ClusterItem;

/** Satu hasil pencarian di peta (untuk ClusterManager). index = posisi di daftar hasil terlihat. */
public class PlaceClusterItem implements ClusterItem {
    final Place place;
    final int index;
    final boolean selected;
    private final LatLng position;

    PlaceClusterItem(Place place, int index, boolean selected) {
        this.place = place;
        this.index = index;
        this.selected = selected;
        this.position = new LatLng(place.lat, place.lng);
    }

    String emoji() {
        OsmCategory c = OsmCategory.fromKey(place.category);
        return c == null ? null : c.emoji;
    }

    @NonNull @Override public LatLng getPosition() { return position; }
    @Nullable @Override public String getTitle() { return place.name; }
    @Nullable @Override public String getSnippet() { return null; }
    @Nullable @Override public Float getZIndex() { return selected ? 10f : 0f; }
}
