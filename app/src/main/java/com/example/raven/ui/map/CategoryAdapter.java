package com.example.raven.ui.map;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.OsmCategory;
import java.util.Collections;
import java.util.Map;

/** Baris kategori di bawah peta: emoji + label + jumlah (hanya jika kategori itu sudah pernah dicari di area ini). */
class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.VH> {
    interface Listener { void onCategory(OsmCategory c); }

    private static final OsmCategory[] ORDER = {
        OsmCategory.KAFE, OsmCategory.MAKAN, OsmCategory.APOTEK, OsmCategory.RUMAH_SAKIT, OsmCategory.BENGKEL,
        OsmCategory.SPBU, OsmCategory.ATM, OsmCategory.MUSALA, OsmCategory.TOILET, OsmCategory.WISATA, OsmCategory.TAMAN,
    };

    private final Listener listener;
    private Map<OsmCategory, Integer> counts = Collections.emptyMap();
    private OsmCategory active;

    CategoryAdapter(Listener listener) { this.listener = listener; }

    void setCounts(Map<OsmCategory, Integer> c) { counts = c == null ? Collections.emptyMap() : c; notifyDataSetChanged(); }
    void setActive(OsmCategory c) { active = c; notifyDataSetChanged(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView emoji, label, count;
        VH(View v) {
            super(v);
            emoji = v.findViewById(R.id.tvCatEmoji);
            label = v.findViewById(R.id.tvCatLabel);
            count = v.findViewById(R.id.tvCatCount);
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_category, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        OsmCategory c = ORDER[i];
        h.emoji.setText(c.emoji);
        h.label.setText(shortLabel(c));
        Integer n = counts.get(c);
        h.count.setVisibility(n == null ? View.GONE : View.VISIBLE);
        if (n != null) h.count.setText(n >= 100 ? "99+" : String.valueOf(n));
        h.itemView.setSelected(c == active);
        h.itemView.setContentDescription(c.label + (n == null ? "" : ", " + n + " tempat"));
        h.itemView.setOnClickListener(v -> listener.onCategory(c));
    }

    /** Label pendek agar baris tidak terlalu panjang. */
    private static String shortLabel(OsmCategory c) {
        switch (c) {
            case RUMAH_SAKIT: return "RS/Klinik";
            case MAKAN: return "Makan";
            case ATM: return "ATM";
            case MUSALA: return "Musala";
            case TOILET: return "Toilet";
            case WISATA: return "Wisata";
            default: return c.label;
        }
    }

    @Override public int getItemCount() { return ORDER.length; }
}
