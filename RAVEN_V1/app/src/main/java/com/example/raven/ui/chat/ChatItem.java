package com.example.raven.ui.chat;

import android.graphics.Bitmap;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;

public class ChatItem {
    public static final int USER = 0, AI = 1, RECOMMEND = 2, EMERGENCY = 3;
    public int type;
    public String text = "";
    public Bitmap img;
    /** Balasan dari AI lokal (bukan Gemini): tampilkan badge "mode offline". */
    public boolean offline;
    /** Jika diisi: bubble error dengan tombol "Coba lagi" yang mengulang pencarian ini. */
    public PlaceQuery retry;
    /** Kartu rekomendasi (maks. 3 tempat + alasan). */
    public Recommendation.Result reco;

    public static ChatItem user(String t, Bitmap b) { ChatItem c = new ChatItem(); c.type = USER; c.text = t; c.img = b; return c; }
    public static ChatItem ai(String t) { ChatItem c = new ChatItem(); c.type = AI; c.text = t; return c; }
    public static ChatItem ai(String t, boolean offline) { ChatItem c = ai(t); c.offline = offline; return c; }
    public static ChatItem error(String t, PlaceQuery retry) { ChatItem c = ai(t); c.retry = retry; return c; }
    public static ChatItem recommend(Recommendation.Result r) { ChatItem c = new ChatItem(); c.type = RECOMMEND; c.reco = r; return c; }
    public static ChatItem emergency() { ChatItem c = new ChatItem(); c.type = EMERGENCY; return c; }
}
