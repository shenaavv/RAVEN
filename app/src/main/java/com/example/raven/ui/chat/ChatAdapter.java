package com.example.raven.ui.chat;

import com.example.raven.ui.map.PlaceAdapter;
import com.example.raven.data.model.ActionCard;
import com.example.raven.R;
import com.example.raven.data.model.Place;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    public interface Listener {
        void onPlace(Place p);
        void onSearch(String query);
    }

    private final List<ChatItem> items;
    private final Listener listener;

    public ChatAdapter(List<ChatItem> items, Listener listener) { this.items = items; this.listener = listener; }

    static class VH extends RecyclerView.ViewHolder {
        TextView text, name, meta, open, addr, offline, retry;
        ImageView img;
        // Kartu aksi
        View strip;
        TextView icon, category, severity, summary, disclaimer, btnCall, btnSearch;
        LinearLayout steps;
        VH(View v) {
            super(v);
            text = v.findViewById(R.id.tvText); img = v.findViewById(R.id.imgPhoto);
            name = v.findViewById(R.id.tvName); meta = v.findViewById(R.id.tvMeta);
            open = v.findViewById(R.id.tvOpen); addr = v.findViewById(R.id.tvAddr);
            offline = v.findViewById(R.id.tvOffline); retry = v.findViewById(R.id.btnRetry);
            strip = v.findViewById(R.id.vStrip); icon = v.findViewById(R.id.tvIcon);
            category = v.findViewById(R.id.tvCategory); severity = v.findViewById(R.id.tvSeverity);
            summary = v.findViewById(R.id.tvSummary); steps = v.findViewById(R.id.stepsBox);
            disclaimer = v.findViewById(R.id.tvDisclaimer);
            btnCall = v.findViewById(R.id.btnCall); btnSearch = v.findViewById(R.id.btnSearch);
        }
    }

    @Override public int getItemViewType(int i) { return items.get(i).type; }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        int layout = type == ChatItem.USER ? R.layout.item_msg_user
            : type == ChatItem.AI ? R.layout.item_msg_ai
            : type == ChatItem.CARD ? R.layout.item_chat_card : R.layout.item_chat_place;
        return new VH(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        ChatItem it = items.get(i);
        if (it.type == ChatItem.CARD) {
            bindCard(h, it.card);
            h.offline.setVisibility(it.offline ? View.VISIBLE : View.GONE);
            return;
        }
        if (it.type == ChatItem.PLACE) {
            Place p = it.place;
            h.name.setText(p.name);
            h.meta.setText(p.meta());
            h.addr.setText(p.address);
            h.addr.setVisibility(p.address == null || p.address.isEmpty() ? View.GONE : View.VISIBLE);
            PlaceAdapter.bindOpenStatus(h.open, p);
            h.itemView.setOnClickListener(v -> listener.onPlace(p));
            return;
        }
        h.text.setText(it.text);
        if (it.type == ChatItem.AI) {
            h.offline.setVisibility(it.offline ? View.VISIBLE : View.GONE);
            h.retry.setVisibility(it.retryQuery != null ? View.VISIBLE : View.GONE);
            h.retry.setOnClickListener(it.retryQuery == null ? null : v -> listener.onSearch(it.retryQuery));
        }
        if (it.type == ChatItem.USER) {
            h.text.setVisibility(it.text.isEmpty() ? View.GONE : View.VISIBLE);
            h.img.setVisibility(it.img != null ? View.VISIBLE : View.GONE);
            if (it.img != null) h.img.setImageBitmap(it.img);
        }
    }

    private void bindCard(VH h, ActionCard c) {
        Context ctx = h.itemView.getContext();
        int color = ContextCompat.getColor(ctx, categoryColor(c.category));
        h.strip.setBackgroundTintList(ColorStateList.valueOf(color));
        h.icon.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 45)));
        h.icon.setText(categoryIcon(c.category));
        h.category.setText(categoryLabel(c.category));

        if (c.severity == null) h.severity.setVisibility(View.GONE);
        else {
            h.severity.setVisibility(View.VISIBLE);
            h.severity.setText(c.severity.toUpperCase());
            int sev = ActionCard.DARURAT.equals(c.severity) ? R.color.red
                : ActionCard.SEDANG.equals(c.severity) ? R.color.orange : R.color.green;
            h.severity.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, sev)));
        }

        String summary = c.summary.isEmpty() ? c.reply : c.summary;
        h.summary.setText(summary);
        h.summary.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);

        h.steps.removeAllViews();
        for (int n = 0; n < c.steps.size(); n++) {
            TextView t = new TextView(ctx);
            t.setText((n + 1) + ". " + c.steps.get(n));
            t.setTextSize(13.5f);
            t.setTextColor(ContextCompat.getColor(ctx, R.color.dark));
            t.setPadding(0, dp(ctx, 3), 0, dp(ctx, 3));
            h.steps.addView(t);
        }
        h.steps.setVisibility(c.steps.isEmpty() ? View.GONE : View.VISIBLE);

        h.disclaimer.setVisibility(ActionCard.MEDIS.equals(c.category) ? View.VISIBLE : View.GONE);

        h.btnCall.setVisibility(c.isEmergency() ? View.VISIBLE : View.GONE);
        h.btnCall.setOnClickListener(v -> dial119(ctx));

        if (c.query == null) h.btnSearch.setVisibility(View.GONE);
        else {
            h.btnSearch.setVisibility(View.VISIBLE);
            h.btnSearch.setText(ctx.getString(R.string.search_nearby, c.query));
            h.btnSearch.setOnClickListener(v -> listener.onSearch(c.query));
        }
    }

    /** Membuka dialer dengan nomor 119 terisi; tidak butuh izin CALL_PHONE. */
    private static void dial119(Context ctx) {
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:119"));
        try { ctx.startActivity(i); }
        catch (ActivityNotFoundException e) { Toast.makeText(ctx, "Tidak ada aplikasi telepon. Hubungi 119.", Toast.LENGTH_LONG).show(); }
    }

    private static int categoryColor(String cat) {
        switch (cat) {
            case ActionCard.MEDIS: return R.color.cat_medis;
            case ActionCard.KENDARAAN: return R.color.cat_kendaraan;
            case ActionCard.MAKANAN: return R.color.cat_makanan;
            case ActionCard.LANDMARK: return R.color.cat_landmark;
            default: return R.color.cat_umum;
        }
    }

    private static String categoryIcon(String cat) {
        switch (cat) {
            case ActionCard.MEDIS: return "🩺";
            case ActionCard.KENDARAAN: return "🔧";
            case ActionCard.MAKANAN: return "🍽️";
            case ActionCard.LANDMARK: return "📍";
            default: return "💬";
        }
    }

    private static String categoryLabel(String cat) {
        switch (cat) {
            case ActionCard.MEDIS: return "Medis";
            case ActionCard.KENDARAAN: return "Kendaraan";
            case ActionCard.MAKANAN: return "Makanan";
            case ActionCard.LANDMARK: return "Lokasi";
            default: return "Info";
        }
    }

    private static int dp(Context ctx, int v) { return (int) (v * ctx.getResources().getDisplayMetrics().density); }

    @Override public int getItemCount() { return items.size(); }
}
