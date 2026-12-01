package com.example.raven;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    public interface OnPlace { void onPlace(Place p); }

    private final List<ChatItem> items;
    private final OnPlace listener;

    public ChatAdapter(List<ChatItem> items, OnPlace listener) { this.items = items; this.listener = listener; }

    static class VH extends RecyclerView.ViewHolder {
        TextView text, name, meta, open, addr;
        ImageView img;
        VH(View v) {
            super(v);
            text = v.findViewById(R.id.tvText); img = v.findViewById(R.id.imgPhoto);
            name = v.findViewById(R.id.tvName); meta = v.findViewById(R.id.tvMeta);
            open = v.findViewById(R.id.tvOpen); addr = v.findViewById(R.id.tvAddr);
        }
    }

    @Override public int getItemViewType(int i) { return items.get(i).type; }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        int layout = type == ChatItem.USER ? R.layout.item_msg_user
            : type == ChatItem.AI ? R.layout.item_msg_ai : R.layout.item_chat_place;
        return new VH(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        ChatItem it = items.get(i);
        if (it.type == ChatItem.PLACE) {
            Place p = it.place;
            h.name.setText(p.name);
            h.meta.setText(p.meta());
            h.addr.setText(p.address);
            if (p.openNow == -1) h.open.setVisibility(View.GONE);
            else {
                h.open.setVisibility(View.VISIBLE);
                h.open.setText(p.openNow == 1 ? "Buka" : "Tutup");
                h.open.setTextColor(ContextCompat.getColor(h.itemView.getContext(), p.openNow == 1 ? R.color.green : R.color.red));
            }
            h.itemView.setOnClickListener(v -> listener.onPlace(p));
            return;
        }
        h.text.setText(it.text);
        if (it.type == ChatItem.USER) {
            h.text.setVisibility(it.text.isEmpty() ? View.GONE : View.VISIBLE);
            h.img.setVisibility(it.img != null ? View.VISIBLE : View.GONE);
            if (it.img != null) h.img.setImageBitmap(it.img);
        }
    }

    @Override public int getItemCount() { return items.size(); }
}
