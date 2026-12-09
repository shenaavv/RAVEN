package com.example.raven.ui.saya;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.raven.R;
import com.example.raven.data.ApiKeys;
import com.example.raven.data.RepoCallback;
import com.example.raven.data.SessionRepository;
import com.example.raven.ui.Event;

import java.util.ArrayList;
import java.util.List;

/** Tab Saya: status AI & sensor (jujur, dari kondisi perangkat) serta aksi hapus riwayat lokal. */
public class SayaViewModel extends AndroidViewModel {

    private final SessionRepository sessions;
    private final MutableLiveData<Event<String>> message = new MutableLiveData<>();

    public SayaViewModel(@NonNull Application application) {
        super(application);
        sessions = SessionRepository.get(application);
    }

    public LiveData<Event<String>> message() {
        return message;
    }

    /** Baris status: mode AI (key Gemini ada/tidak) dan sensor yang tersedia di perangkat ini. */
    public List<String> statusLines() {
        Context c = getApplication();
        List<String> lines = new ArrayList<>();
        lines.add(c.getString(ApiKeys.gemini() != null ? R.string.saya_status_ai_on : R.string.saya_status_ai_off));

        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        List<String> ok = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        addSensor(sm, ok, missing, "Akselerometer", Sensor.TYPE_ACCELEROMETER);
        addSensor(sm, ok, missing, "Langkah", Sensor.TYPE_STEP_COUNTER);
        addSensor(sm, ok, missing, "Cahaya", Sensor.TYPE_LIGHT);
        addSensor(sm, ok, missing, "Kompas", Sensor.TYPE_MAGNETIC_FIELD);
        if (c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)) ok.add("GPS");
        else missing.add("GPS");
        lines.add(c.getString(R.string.saya_status_sensors_ok, join(ok)));
        if (!missing.isEmpty()) lines.add(c.getString(R.string.saya_status_sensors_missing, join(missing)));
        return lines;
    }

    private static void addSensor(SensorManager sm, List<String> ok, List<String> missing, String name, int type) {
        if (sm != null && sm.getDefaultSensor(type) != null) ok.add(name);
        else missing.add(name);
    }

    private static String join(List<String> items) {
        if (items.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (String s : items) sb.append(sb.length() > 0 ? ", " : "").append(s);
        return sb.toString();
    }

    /** Hapus semua riwayat sesi lokal (dipanggil setelah konfirmasi di UI). */
    public void clearHistory() {
        sessions.clearAll(new RepoCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                message.setValue(new Event<>(getApplication().getString(R.string.saya_clear_done)));
            }

            @Override
            public void onError(String userMessage) {
                message.setValue(new Event<>(userMessage));
            }
        });
    }
}
