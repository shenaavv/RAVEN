package com.example.raven.tracking;

import android.content.Context;

import com.example.raven.R;

import java.util.ArrayList;
import java.util.List;

/** Snapshot sesi olahraga yang sedang berjalan. */
public class TrackingState {

    public boolean active;
    public String type = "RUN";
    public long startTime;
    public double distanceM;
    public long durationSec;
    public int steps;
    public float lightLux;
    public int shakeCount;
    public String message;
    public final List<double[]> points = new ArrayList<>();

    public TrackingState copy() {
        TrackingState s = new TrackingState();
        s.active = active;
        s.type = type;
        s.startTime = startTime;
        s.distanceM = distanceM;
        s.durationSec = durationSec;
        s.steps = steps;
        s.lightLux = lightLux;
        s.shakeCount = shakeCount;
        s.message = message;
        s.points.addAll(points);
        return s;
    }

    public double paceSecPerKm() {
        return distanceM > 5.0 ? durationSec / (distanceM / 1000.0) : 0.0;
    }

    /** Perkiraan kalori: jarak (km) x kkal per km sesuai jenis sesi. */
    public int calories() {
        double perKm;
        switch (type) {
            case "RUN":
                perKm = 72.0;
                break;
            case "CYCLE":
                perKm = 32.0;
                break;
            default:
                perKm = 48.0;
                break;
        }
        return (int) ((distanceM / 1000.0) * perKm);
    }

    /** Nama jenis sesi untuk ditampilkan, mis. "Lari". */
    public static String labelFor(Context context, String type) {
        if ("RUN".equals(type)) return context.getString(R.string.session_run);
        if ("CYCLE".equals(type)) return context.getString(R.string.session_cycle);
        return context.getString(R.string.session_walk);
    }
}
