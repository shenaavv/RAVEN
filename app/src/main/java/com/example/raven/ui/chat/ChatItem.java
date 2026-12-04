package com.example.raven.ui.chat;

import com.example.raven.data.model.ActionCard;
import com.example.raven.R;
import com.example.raven.data.model.Place;
import android.graphics.Bitmap;

public class ChatItem {
    public static final int USER = 0, AI = 1, PLACE = 2, CARD = 3;
    public int type;
    public String text = "";
    public Bitmap img;
    public Place place;
    public ActionCard card;
    /** Balasan dari AI lokal (bukan Gemini): tampilkan badge "mode offline". */
    public boolean offline;
    /** Jika diisi: bubble error dengan tombol "Coba lagi" yang mengulang pencarian ini. */
    public String retryQuery;

    public static ChatItem user(String t, Bitmap b) { ChatItem c = new ChatItem(); c.type = USER; c.text = t; c.img = b; return c; }
    public static ChatItem ai(String t) { ChatItem c = new ChatItem(); c.type = AI; c.text = t; return c; }
    public static ChatItem ai(String t, boolean offline) { ChatItem c = ai(t); c.offline = offline; return c; }
    public static ChatItem error(String t, String retryQuery) { ChatItem c = ai(t); c.retryQuery = retryQuery; return c; }
    public static ChatItem place(Place p) { ChatItem c = new ChatItem(); c.type = PLACE; c.place = p; return c; }
    public static ChatItem card(ActionCard a, boolean offline) { ChatItem c = new ChatItem(); c.type = CARD; c.card = a; c.offline = offline; return c; }
}
