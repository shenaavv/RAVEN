package com.example.raven.ui.map;

import com.example.raven.R;
import com.example.raven.data.model.Place;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

/** Kartu hasil pencarian di bawah peta. */
public class PlaceAdapter extends RecyclerView.Adapter<PlaceAdapter.VH> {
    public interface Listener {
        void onSelect(int position);
        void onRoute(Place p, View anchor);
        void onAr(Place p);
    }

    private final List<Place> data;
    private final Listener listener;

    public PlaceAdapter(List<Place> data, Listener listener) { this.data = data; this.listener = listener; }

    static class VH extends RecyclerView.ViewHolder {
        TextView name, meta, open, addr, route, ar;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.tvName); meta = v.findViewById(R.id.tvMeta);
            open = v.findViewById(R.id.tvOpen); addr = v.findViewById(R.id.tvAddr);
            route = v.findViewById(R.id.tvRoute); ar = v.findViewById(R.id.tvAr);
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_result, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        Place p = data.get(i);
        h.name.setText(p.name);
        h.meta.setText(p.meta());
        h.addr.setText(p.address);
        h.addr.setVisibility(p.address == null || p.address.isEmpty() ? View.GONE : View.VISIBLE);
        bindOpenStatus(h.open, p);
        h.itemView.setOnClickListener(v -> listener.onSelect(h.getBindingAdapterPosition()));
        h.route.setOnClickListener(v -> listener.onRoute(p, v));
        h.ar.setOnClickListener(v -> listener.onAr(p));
    }

    /** Buka (hijau) / Tutup (merah) / Jam buka tidak diketahui (abu-abu). Dipakai juga oleh ChatAdapter. */
    public static void bindOpenStatus(TextView tv, Place p) {
        tv.setVisibility(View.VISIBLE);
        tv.setText(p.openText());
        int color = p.openNow == 1 ? R.color.green : p.openNow == 0 ? R.color.red : R.color.grey;
        tv.setTextColor(ContextCompat.getColor(tv.getContext(), color));
        tv.setTypeface(null, p.openNow == -1 ? android.graphics.Typeface.NORMAL : android.graphics.Typeface.BOLD);
    }

    @Override public int getItemCount() { return data.size(); }
}
