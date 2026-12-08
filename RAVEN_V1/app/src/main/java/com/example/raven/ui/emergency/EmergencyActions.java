package com.example.raven.ui.emergency;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import com.example.raven.data.model.EmergencyContact;
import java.util.List;
import java.util.Locale;

/** Intent darurat tanpa izin berbahaya: SMS/WhatsApp hanya disiapkan, telepon hanya dibuka di dialer. */
public final class EmergencyActions {
    private EmergencyActions() {}

    public static void sms(Context ctx, List<EmergencyContact> contacts, String msg) {
        StringBuilder to = new StringBuilder();
        for (EmergencyContact c : contacts) {
            if (to.length() > 0) to.append(';');
            to.append(c.phone.replaceAll("[^0-9+]", ""));
        }
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + to));
        i.putExtra("sms_body", msg);
        launch(ctx, i, "Tidak ada aplikasi SMS.");
    }

    public static void whatsapp(Context ctx, EmergencyContact c, String msg) {
        Intent i = new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://wa.me/" + waNumber(c.phone) + "?text=" + Uri.encode(msg)));
        launch(ctx, i, "WhatsApp tidak tersedia.");
    }

    public static void dial(Context ctx, String number) {
        launch(ctx, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)), "Tidak ada aplikasi telepon. Hubungi " + number + ".");
    }

    /** Navigasi turn-by-turn Google Maps; fallback ke URL Maps biasa. */
    public static void navigate(Context ctx, double lat, double lng) {
        Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse(String.format(Locale.US, "google.navigation:q=%f,%f", lat, lng)));
        nav.setPackage("com.google.android.apps.maps");
        try { ctx.startActivity(nav); return; } catch (ActivityNotFoundException ignored) {}
        launch(ctx, new Intent(Intent.ACTION_VIEW,
            Uri.parse(String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%f,%f", lat, lng))),
            "Tidak ada aplikasi peta.");
    }

    /** 0812xxx / +62 812xxx / 62812xxx -> 62812xxx (format wa.me). */
    static String waNumber(String phone) {
        String d = phone.replaceAll("[^0-9]", "");
        if (d.startsWith("0")) d = "62" + d.substring(1);
        else if (d.startsWith("8")) d = "62" + d;
        return d;
    }

    private static void launch(Context ctx, Intent i, String fail) {
        try { ctx.startActivity(i); }
        catch (ActivityNotFoundException e) { Toast.makeText(ctx, fail, Toast.LENGTH_LONG).show(); }
    }
}
