package com.example.raven.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.LruCache;
import androidx.core.content.ContextCompat;
import com.example.raven.R;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;

/**
 * Pembuat ikon marker (Canvas -> BitmapDescriptor) dengan cache.
 * - pin(): pin hasil pencarian (normal / terpilih).
 * - sticker(): stiker emoji kategori di lingkaran putih + bayangan; varian abu-abu 40% untuk koleksi yang belum di-unlock (P8).
 * - cluster(): gelembung "+N" untuk marker yang berdekatan.
 * Dipakai juga di P5–P7 (bubble foto profil / foto momen akan ditambahkan di sini).
 */
public final class MarkerFactory {
    private final Context ctx;
    private final float density;
    private final LruCache<String, BitmapDescriptor> cache = new LruCache<>(64);

    public MarkerFactory(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.density = ctx.getResources().getDisplayMetrics().density;
    }

    private float dp(float v) { return v * density; }
    private int color(int res) { return ContextCompat.getColor(ctx, res); }

    /** Pin tetes air Waze Point karakter dengan wajah imut; lebih besar saat terpilih. Anchor: (0.5, 1). */
    public BitmapDescriptor pin(boolean selected) {
        String key = "pin_waze:" + selected;
        BitmapDescriptor d = cache.get(key);
        if (d != null) return d;

        float r = dp(selected ? 17 : 13), shadow = dp(2.5f), tail = dp(selected ? 11 : 9);
        int w = (int) Math.ceil(2 * r + 2 * shadow), h = (int) Math.ceil(2 * r + tail + 2 * shadow);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = w / 2f, cy = r + shadow;

        Path p = new Path();
        p.addCircle(cx, cy, r, Path.Direction.CW);
        p.moveTo(cx - r * 0.62f, cy + r * 0.78f);
        p.lineTo(cx, cy + r + tail - shadow);
        p.lineTo(cx + r * 0.62f, cy + r * 0.78f);
        p.close();

        // Dark Navy Outer Outline (Waze Style)
        Paint darkOutline = new Paint(Paint.ANTI_ALIAS_FLAG);
        darkOutline.setColor(0xFF0F172A);
        darkOutline.setShadowLayer(shadow, 0, shadow / 2, color(R.color.marker_shadow));
        c.drawPath(p, darkOutline);

        // Waze Cyan Fill
        Path pFill = new Path();
        float innerR = r - dp(1.5f);
        pFill.addCircle(cx, cy, innerR, Path.Direction.CW);
        pFill.moveTo(cx - innerR * 0.62f, cy + innerR * 0.78f);
        pFill.lineTo(cx, cy + innerR + tail - shadow - dp(1.5f));
        pFill.lineTo(cx + innerR * 0.62f, cy + innerR * 0.78f);
        pFill.close();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(color(R.color.primary));
        c.drawPath(pFill, fill);

        // Waze White Face Circle
        Paint faceBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        faceBg.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, r * 0.6f, faceBg);

        // Waze Eyes (Two Dark Dots)
        Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
        eye.setColor(0xFF0F172A);
        c.drawCircle(cx - r * 0.22f, cy - r * 0.08f, r * 0.12f, eye);
        c.drawCircle(cx + r * 0.22f, cy - r * 0.08f, r * 0.12f, eye);

        // Waze Smile Mouth
        Paint smile = new Paint(Paint.ANTI_ALIAS_FLAG);
        smile.setStyle(Paint.Style.STROKE);
        smile.setStrokeWidth(dp(1.2f));
        smile.setStrokeCap(Paint.Cap.ROUND);
        smile.setColor(0xFF0F172A);
        RectF mouthRect = new RectF(cx - r * 0.22f, cy - r * 0.1f, cx + r * 0.22f, cy + r * 0.28f);
        c.drawArc(mouthRect, 20, 140, false, smile);

        // Yellow Highlight Dot
        Paint yellowStar = new Paint(Paint.ANTI_ALIAS_FLAG);
        yellowStar.setColor(0xFFFFC800);
        c.drawCircle(cx + r * 0.55f, cy - r * 0.55f, r * 0.25f, yellowStar);

        d = BitmapDescriptorFactory.fromBitmap(bmp);
        cache.put(key, d);
        return d;
    }

    /** Stiker emoji kategori. selected = sedikit lebih besar dengan cincin primer. Anchor: (0.5, 0.5). */
    public BitmapDescriptor sticker(String emoji, boolean selected, boolean grey) {
        String e = emoji == null || emoji.isEmpty() ? "📍" : emoji;
        String key = "st:" + e + ":" + selected + ":" + grey;
        BitmapDescriptor d = cache.get(key);
        if (d != null) return d;

        float r = dp(selected ? 24 : 19), shadow = dp(2.5f);
        int size = (int) Math.ceil(2 * (r + shadow * 2));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f, cy = size / 2f - shadow / 2;

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(color(R.color.marker_ring));
        bg.setShadowLayer(shadow, 0, shadow / 2, color(R.color.marker_shadow));
        c.drawCircle(cx, cy, r, bg);

        if (selected) {
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(dp(3));
            ring.setColor(color(R.color.primary));
            c.drawCircle(cx, cy, r - dp(1.5f), ring);
        }

        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTextSize(r * 1.05f);
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(e, cx, cy - (fm.ascent + fm.descent) / 2, text);

        if (grey) bmp = greyed(bmp);
        d = BitmapDescriptorFactory.fromBitmap(bmp);
        cache.put(key, d);
        return d;
    }

    /** Gelembung cluster primer dengan teks "+N". Anchor: (0.5, 0.5). */
    public BitmapDescriptor cluster(int count) {
        String label = count > 99 ? "99+" : "+" + count;
        String key = "cl:" + label;
        BitmapDescriptor d = cache.get(key);
        if (d != null) return d;

        float r = dp(count >= 10 ? 21 : 18), shadow = dp(2.5f);
        int size = (int) Math.ceil(2 * (r + shadow * 2));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f, cy = size / 2f - shadow / 2;

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(color(R.color.primary));
        bg.setShadowLayer(shadow, 0, shadow / 2, color(R.color.marker_shadow));
        c.drawCircle(cx, cy, r, bg);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(2.5f));
        ring.setColor(color(R.color.marker_ring));
        c.drawCircle(cx, cy, r, ring);

        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(color(R.color.on_color));
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(dp(13));
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2, text);

        d = BitmapDescriptorFactory.fromBitmap(bmp);
        cache.put(key, d);
        return d;
    }

    /** Hitam-putih + opacity 40% (anggota koleksi yang belum dikunjungi). */
    private static Bitmap greyed(Bitmap src) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(m));
        p.setAlpha(102);
        new Canvas(out).drawBitmap(src, null, new RectF(0, 0, src.getWidth(), src.getHeight()), p);
        return out;
    }
}
