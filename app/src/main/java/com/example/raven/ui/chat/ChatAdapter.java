package com.example.raven.ui.chat;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.model.Place;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;
import com.example.raven.ui.map.PlaceAdapter;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    public interface Listener {
        /** Tombol "Rute" di kartu rekomendasi. */
        void onRoute(Place p, Recommendation.Result r);
        /** Tombol "Lihat semua di peta". */
        void onShowAll(Recommendation.Result r);
        /** Tombol "Coba lagi" di bubble error. */
        void onRetry(PlaceQuery q);
    }

    private final List<ChatItem> items;
    private final Listener listener;

    public ChatAdapter(List<ChatItem> items, Listener listener) { this.items = items; this.listener = listener; }

    static class VH extends RecyclerView.ViewHolder {
        TextView text, offline, retry, title, note, showAll, btnCall;
        ImageView img;
        LinearLayout recoBox;
        VH(View v) {
            super(v);
            text = v.findViewById(R.id.tvText); img = v.findViewById(R.id.imgPhoto);
            offline = v.findViewById(R.id.tvOffline); retry = v.findViewById(R.id.btnRetry);
            title = v.findViewById(R.id.tvTitle); note = v.findViewById(R.id.tvNote);
            recoBox = v.findViewById(R.id.recoBox); showAll = v.findViewById(R.id.btnShowAll);
            btnCall = v.findViewById(R.id.btnCall);
        }
    }

    @Override public int getItemViewType(int i) { return items.get(i).type; }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        int layout = type == ChatItem.USER ? R.layout.item_msg_user
            : type == ChatItem.RECOMMEND ? R.layout.item_chat_reco
            : type == ChatItem.EMERGENCY ? R.layout.item_chat_emergency : R.layout.item_msg_ai;
        return new VH(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        ChatItem it = items.get(i);
        switch (it.type) {
            case ChatItem.RECOMMEND:
                bindReco(h, it.reco);
                return;
            case ChatItem.EMERGENCY:
                h.btnCall.setOnClickListener(v -> dial119(v.getContext()));
                return;
            case ChatItem.USER:
                h.text.setText(it.text);
                h.text.setVisibility(it.text.isEmpty() ? View.GONE : View.VISIBLE);
                h.img.setVisibility(it.img != null ? View.VISIBLE : View.GONE);
                if (it.img != null) h.img.setImageBitmap(it.img);
                return;
            default:
                h.text.setText(it.text);
                h.offline.setVisibility(it.offline ? View.VISIBLE : View.GONE);
                h.retry.setVisibility(it.retry != null ? View.VISIBLE : View.GONE);
                h.retry.setOnClickListener(it.retry == null ? null : v -> listener.onRetry(it.retry));
        }
    }

    private void bindReco(VH h, Recommendation.Result r) {
        Context ctx = h.itemView.getContext();
        PlaceQuery q = r.query;
        h.title.setText(q.category != null
            ? q.category.emoji + " " + capitalize(q.label()) + " untukmu"
            : "📍 Hasil untuk \"" + q.name + "\"");
        h.note.setText(r.note);
        h.note.setVisibility(r.note == null ? View.GONE : View.VISIBLE);

        h.recoBox.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(ctx);
        for (Recommendation rec : r.top) {
            View row = inf.inflate(R.layout.item_reco_place, h.recoBox, false);
            Place p = rec.place;
            ((TextView) row.findViewById(R.id.tvName)).setText(p.name);
            ((TextView) row.findViewById(R.id.tvMeta)).setText(p.distText());
            PlaceAdapter.bindOpenStatus(row.findViewById(R.id.tvOpen), p);
            TextView reasons = row.findViewById(R.id.tvReasons);
            reasons.setText(join(rec.reasons));
            reasons.setVisibility(rec.reasons.isEmpty() ? View.GONE : View.VISIBLE);
            row.findViewById(R.id.btnRoute).setOnClickListener(v -> listener.onRoute(p, r));
            h.recoBox.addView(row);
        }
        h.showAll.setOnClickListener(v -> listener.onShowAll(r));
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String s : parts) sb.append(sb.length() > 0 ? " · " : "").append(s);
        return sb.toString();
    }

    private static String capitalize(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Membuka dialer dengan nomor 119 terisi; tidak butuh izin CALL_PHONE. */
    private static void dial119(Context ctx) {
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:119"));
        try { ctx.startActivity(i); }
        catch (ActivityNotFoundException e) { Toast.makeText(ctx, "Tidak ada aplikasi telepon. Hubungi 119.", Toast.LENGTH_LONG).show(); }
    }

    @Override public int getItemCount() { return items.size(); }
}
