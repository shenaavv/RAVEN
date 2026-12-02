package com.example.raven;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Chatbot AI. AI membalas, lalu menyarankan tempat (kartu) yang bisa diketuk -> tampil di peta. */
public class ChatSheet extends BottomSheetDialog {
    public interface Host {
        Location myLocation();
        void onPickPlace(Place p, List<Place> all);
        void requestCamera();
    }

    private final Host host;
    private final List<ChatItem> items = new ArrayList<>();
    private final List<Place> lastPlaces = new ArrayList<>();
    private final ChatAdapter adapter;
    private final RecyclerView rv;
    private final EditText et;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public ChatSheet(Context ctx, Host host) {
        super(ctx);
        this.host = host;
        View v = LayoutInflater.from(ctx).inflate(R.layout.sheet_chat, null);
        v.setMinimumHeight((int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.82));
        setContentView(v);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        rv = v.findViewById(R.id.rvChat);
        et = v.findViewById(R.id.etChat);
        ImageButton btnSend = v.findViewById(R.id.btnChatSend);
        ImageButton btnCam = v.findViewById(R.id.btnChatCamera);

        items.add(ChatItem.ai("Halo, aku RAVEN! Lagi butuh apa nih? Ceritain aja atau kirim foto, nanti aku kasih saran tempat yang paling deket."));
        adapter = new ChatAdapter(items, new ChatAdapter.Listener() {
            @Override public void onPlace(Place p) { host.onPickPlace(p, lastPlaces); dismiss(); }
            @Override public void onSearch(String query) { searchPlaces(query); }
        });
        rv.setLayoutManager(new LinearLayoutManager(ctx));
        rv.setAdapter(adapter);

        LinearLayout row = v.findViewById(R.id.quickRow);
        for (String q : new String[]{"Aku lagi sakit", "Motor mogok", "Laper nih", "Butuh apotek"}) {
            TextView t = new TextView(ctx);
            t.setText(q);
            t.setTextSize(13);
            t.setTextColor(ctx.getColor(R.color.primary));
            t.setBackgroundResource(R.drawable.bg_chip);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(8));
            t.setLayoutParams(lp);
            t.setOnClickListener(x -> send(q, null));
            row.addView(t);
        }

        btnSend.setOnClickListener(x -> kirim());
        btnCam.setOnClickListener(x -> host.requestCamera());
        et.setOnEditorActionListener((tv, id, e) -> {
            if (id == EditorInfo.IME_ACTION_SEND) { kirim(); return true; }
            return false;
        });

        setOnShowListener(d -> {
            View sheet = findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) sheet.setBackgroundColor(Color.TRANSPARENT);
            getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            getBehavior().setSkipCollapsed(true);
        });
    }

    private int dp(int v) { return (int) (v * getContext().getResources().getDisplayMetrics().density); }

    private void kirim() {
        String t = et.getText().toString().trim();
        et.setText("");
        send(t, null);
    }

    public void sendText(String t) { send(t, null); }

    public void sendImage(Bitmap b) {
        String t = et.getText().toString().trim();
        et.setText("");
        send(t, b);
    }

    private void refresh() {
        adapter.notifyDataSetChanged();
        rv.scrollToPosition(items.size() - 1);
    }

    private void send(String text, Bitmap img) {
        if (text.isEmpty() && img == null) return;
        items.add(ChatItem.user(text, img));
        items.add(ChatItem.ai("Bentar ya, lagi mikir…"));
        final int thinking = items.size() - 1;
        refresh();

        io.execute(() -> {
            AiClient.Result r = AiClient.ask(text, img);
            main.post(() -> {
                if (r.card != null) {
                    // Kartu aksi: pencarian lewat tombol, kecuali darurat -> langsung cari.
                    items.set(thinking, ChatItem.card(r.card));
                    refresh();
                    if (r.card.isEmergency() && r.card.query != null) searchPlaces(r.card.query);
                } else {
                    items.set(thinking, ChatItem.ai(r.reply));
                    refresh();
                    if (r.query != null) searchPlaces(r.query);
                }
            });
        });
    }

    /** Cari tempat terdekat lalu tampilkan sebagai kartu tempat di chat. Dipanggil di main thread. */
    private void searchPlaces(String query) {
        items.add(ChatItem.ai("Nyari " + query + " terdekat…"));
        final int pending = items.size() - 1;
        refresh();
        final Location loc = host.myLocation();

        io.execute(() -> {
            List<Place> found = new ArrayList<>();
            String note = null;
            if (loc == null) note = "GPS belum siap, coba lagi sebentar.";
            else {
                try { found = PlacesClient.search(query, loc.getLatitude(), loc.getLongitude()); }
                catch (Exception e) {
                    Log.e("RAVEN", "places", e);
                    note = "Gagal ambil data tempat. Cek API key dan Places API (New).";
                }
            }
            final List<Place> f = found;
            final String n = note;
            main.post(() -> {
                int max = Math.min(4, f.size());
                if (n != null) items.set(pending, ChatItem.ai(n));
                else if (max == 0) items.set(pending, ChatItem.ai("Belum ketemu " + query + " di sekitar sini."));
                else items.set(pending, ChatItem.ai("Ini " + query + " terdekat:"));
                lastPlaces.clear();
                lastPlaces.addAll(f);
                for (int i = 0; i < max; i++) items.add(ChatItem.place(f.get(i)));
                if (max > 0) items.add(ChatItem.ai("Ketuk salah satu tempat buat lihat di peta ya."));
                refresh();
            });
        });
    }
}
