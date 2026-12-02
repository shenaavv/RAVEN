package com.example.raven;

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
        void onRoute(Place p);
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
        if (p.openNow == -1) h.open.setVisibility(View.GONE);
        else {
            h.open.setVisibility(View.VISIBLE);
            h.open.setText(p.openNow == 1 ? "Buka" : "Tutup");
            h.open.setTextColor(ContextCompat.getColor(h.itemView.getContext(), p.openNow == 1 ? R.color.green : R.color.red));
        }
        h.itemView.setOnClickListener(v -> listener.onSelect(h.getBindingAdapterPosition()));
        h.route.setOnClickListener(v -> listener.onRoute(p));
        h.ar.setOnClickListener(v -> listener.onAr(p));
    }

    @Override public int getItemCount() { return data.size(); }
}
