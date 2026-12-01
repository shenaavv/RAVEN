package com.example.raven;

import android.graphics.Bitmap;

public class ChatItem {
    public static final int USER = 0, AI = 1, PLACE = 2;
    public int type;
    public String text = "";
    public Bitmap img;
    public Place place;

    public static ChatItem user(String t, Bitmap b) { ChatItem c = new ChatItem(); c.type = USER; c.text = t; c.img = b; return c; }
    public static ChatItem ai(String t) { ChatItem c = new ChatItem(); c.type = AI; c.text = t; return c; }
    public static ChatItem place(Place p) { ChatItem c = new ChatItem(); c.type = PLACE; c.place = p; return c; }
}
