package com.example.raven.ui.jejak;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.raven.data.SessionRepository;
import com.example.raven.data.db.ActivityRecord;
import com.example.raven.tracking.TrackingManager;
import com.example.raven.tracking.TrackingService;
import com.example.raven.tracking.TrackingState;

import java.util.List;

/** Jejak: jenis sesi yang dipilih, status rekaman (dari TrackingService), dan riwayat dari Room. */
public class JejakViewModel extends AndroidViewModel {

    private final SessionRepository repo;
    private final MutableLiveData<String> sport = new MutableLiveData<>("RUN");

    public JejakViewModel(@NonNull Application application) {
        super(application);
        repo = SessionRepository.get(application);
    }

    public LiveData<List<ActivityRecord>> sessions() {
        return repo.sessions();
    }

    public LiveData<TrackingState> tracking() {
        return TrackingManager.state();
    }

    public LiveData<String> sport() {
        return sport;
    }

    public void selectSport(String type) {
        sport.setValue(type);
    }

    public void start() {
        String type = sport.getValue();
        TrackingService.start(getApplication(), type == null ? "RUN" : type);
    }

    public void stop() {
        TrackingService.stop(getApplication());
    }

    public void clearMessage() {
        TrackingManager.clearMessage();
    }
}
