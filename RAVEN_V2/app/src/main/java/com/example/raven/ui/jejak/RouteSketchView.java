package com.example.raven.ui.jejak;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.example.raven.R;

import java.util.Collections;
import java.util.List;

/**
 * Sketsa rute sesi dari koordinat tersimpan. Digambar sendiri (tanpa Maps dan tanpa internet),
 * jadi tetap berfungsi offline. Skala menjaga proporsi lintang/bujur.
 */
public class RouteSketchView extends View {

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float pad;
    private List<double[]> points = Collections.emptyList();
    private float[] start, end;

    public RouteSketchView(Context context, AttributeSet attrs) {
        super(context, attrs);
        pad = 12 * getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        line.setColor(ContextCompat.getColor(context, R.color.primary));
        dot.setStyle(Paint.Style.FILL);
        dot.setColor(ContextCompat.getColor(context, R.color.on_surface));
    }

    /** @param route daftar [lat, lng]; kurang dari 2 titik tidak digambar. */
    public void setRoute(List<double[]> route) {
        points = route == null ? Collections.emptyList() : route;
        rebuild();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuild();
    }

    private void rebuild() {
        path.reset();
        start = null;
        end = null;
        int w = getWidth(), h = getHeight();
        if (points.size() < 2 || w == 0 || h == 0) return;

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (double[] p : points) {
            minLat = Math.min(minLat, p[0]);
            maxLat = Math.max(maxLat, p[0]);
            minLng = Math.min(minLng, p[1]);
            maxLng = Math.max(maxLng, p[1]);
        }
        // Koreksi bujur terhadap lintang tengah agar bentuk tidak gepeng.
        double kx = Math.cos(Math.toRadians((minLat + maxLat) / 2.0));
        double spanX = (maxLng - minLng) * kx;
        double spanY = maxLat - minLat;
        if (spanX <= 0 && spanY <= 0) return;

        double availW = w - 2 * pad, availH = h - 2 * pad;
        double scale = Math.min(spanX > 0 ? availW / spanX : Double.MAX_VALUE,
                spanY > 0 ? availH / spanY : Double.MAX_VALUE);
        double offX = pad + (availW - spanX * scale) / 2.0;
        double offY = pad + (availH - spanY * scale) / 2.0;

        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            float x = (float) (offX + (p[1] - minLng) * kx * scale);
            float y = (float) (offY + (maxLat - p[0]) * scale);
            if (i == 0) {
                path.moveTo(x, y);
                start = new float[]{x, y};
            } else {
                path.lineTo(x, y);
            }
            end = new float[]{x, y};
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (start == null || end == null) return;
        canvas.drawPath(path, line);
        float r = 5 * getResources().getDisplayMetrics().density;
        canvas.drawCircle(start[0], start[1], r, dot);
        canvas.drawCircle(end[0], end[1], r, dot);
    }
}
