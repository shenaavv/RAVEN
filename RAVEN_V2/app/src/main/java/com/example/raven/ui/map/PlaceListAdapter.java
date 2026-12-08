package com.example.raven.ui.map;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.OsmCategory;
import com.example.raven.data.model.Place;
import java.util.ArrayList;
import java.util.List;

/** "Hasil lain" di kartu tempat (semua hasil kecuali yang terpilih). */
class PlaceListAdapter extends RecyclerView.Adapter<PlaceListAdapter.VH> {
    interface Listener { void onPick(int indexInResults); }

    private final Listener listener;
    private final List<Place> rows = new ArrayList<>();
    private final List<Integer> indices = new ArrayList<>();

    PlaceListAdapter(Listener listener) { this.listener = listener; }

    void submit(List<Place> all, int selected) {
        rows.clear();
        indices.clear();
        for (int i = 0; i < all.size(); i++) {
            if (i == selected) continue;
            rows.add(all.get(i));
            indices.add(i);
        }
        notifyDataSetChanged();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView emoji, name, dist, open;
        VH(View v) {
            super(v);
            emoji = v.findViewById(R.id.tvRowEmoji);
            name = v.findViewById(R.id.tvRowName);
            dist = v.findViewById(R.id.tvRowDist);
            open = v.findViewById(R.id.tvRowOpen);
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_place_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        Place p = rows.get(i);
        OsmCategory c = OsmCategory.fromKey(p.category);
        h.emoji.setText(c == null ? "📍" : c.emoji);
        h.name.setText(p.name);
        h.dist.setText(p.distText());
        PlaceUi.bindOpenStatus(h.open, p);
        if (p.openNow == -1) h.open.setText("?");
        int idx = indices.get(i);
        h.itemView.setOnClickListener(v -> listener.onPick(idx));
    }

    @Override public int getItemCount() { return rows.size(); }
}
