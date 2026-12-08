package com.example.raven.ui.map;

import android.graphics.Typeface;
import android.view.View;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.example.raven.R;
import com.example.raven.data.model.Place;

/** Helper tampilan tempat yang dipakai peta & chat. */
public final class PlaceUi {
    private PlaceUi() {}

    /**
     * Status buka yang jujur: "● Buka" (hijau) / "● Tutup" (oranye) / "Jam buka tidak diketahui" (abu-abu).
     * Merah sengaja tidak dipakai (khusus SOS/darurat).
     */
    public static void bindOpenStatus(TextView tv, Place p) {
        tv.setVisibility(View.VISIBLE);
        tv.setText(p.openNow == 1 ? "● Buka" : p.openNow == 0 ? "● Tutup" : p.openText());
        int color = p.openNow == 1 ? R.color.success : p.openNow == 0 ? R.color.warning : R.color.on_surface_variant;
        tv.setTextColor(ContextCompat.getColor(tv.getContext(), color));
        tv.setTypeface(null, p.openNow == -1 ? Typeface.NORMAL : Typeface.BOLD);
    }
}
