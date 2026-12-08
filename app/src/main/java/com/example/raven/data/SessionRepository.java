package com.example.raven.data;

import android.content.Context;
import android.database.sqlite.SQLiteException;

import androidx.lifecycle.LiveData;

import com.example.raven.R;
import com.example.raven.data.db.ActivityRecord;
import com.example.raven.data.db.RavenDatabase;
import com.example.raven.tracking.TrackingState;

import java.util.List;

/**
 * Riwayat sesi olahraga di Room. Tulis dijalankan di thread I/O;
 * hasil (atau pesan gagal yang jujur) dikirim ke main thread.
 */
public final class SessionRepository {

    private static SessionRepository INSTANCE;

    private final Context appContext;
    private final RavenDatabase db;

    private SessionRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.db = RavenDatabase.get(appContext);
    }

    public static synchronized SessionRepository get(Context context) {
        if (INSTANCE == null) {
            INSTANCE = new SessionRepository(context);
        }
        return INSTANCE;
    }

    public LiveData<List<ActivityRecord>> sessions() {
        return db.activityDao().sessionsLive();
    }

    /** Simpan sesi yang sudah selesai. Callback selalu di main thread. */
    public void save(TrackingState state, long endTime, RepoCallback<ActivityRecord> callback) {
        AppExecutors.io().execute(() -> {
            ActivityRecord record = new ActivityRecord();
            record.type = state.type;
            record.startTime = state.startTime;
            record.endTime = endTime;
            record.distanceM = state.distanceM;
            record.durationSec = Math.max(0L, (endTime - state.startTime) / 1000L);
            record.steps = state.steps;
            record.calories = state.calories();
            record.route = encodeRoute(state.points);
            try {
                record.id = db.activityDao().insert(record);
            } catch (SQLiteException e) {
                String message = appContext.getString(R.string.session_save_failed);
                AppExecutors.main(() -> callback.onError(message));
                return;
            }
            AppExecutors.main(() -> callback.onSuccess(record));
        });
    }

    /** Format JSON [[lat,lng],...]. */
    private static String encodeRoute(List<double[]> route) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < route.size(); i++) {
            double[] p = route.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append('[').append(p[0]).append(',').append(p[1]).append(']');
        }
        return sb.append(']').toString();
    }
}
