package com.example.raven.data;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thread bersama untuk seluruh aplikasi: network/DB di {@link #io()}, hasil dikirim ke main thread lewat {@link #main(Runnable)}.
 * Pool kecil (3 thread) agar panggilan Gemini yang lama tidak menahan pencarian tempat di peta.
 * Rate limit server OSM tetap dijaga di PlaceRepository (throttle tersinkronisasi).
 */
public final class AppExecutors {
    private static final ExecutorService IO = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "raven-io");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppExecutors() {}

    public static ExecutorService io() { return IO; }

    public static void main(Runnable r) { MAIN.post(r); }
}
