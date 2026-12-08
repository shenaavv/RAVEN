package com.example.raven.ui;

import android.app.Application;
import android.location.Location;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.raven.RavenApp;
import com.example.raven.data.ActivityRecord;
import com.example.raven.data.CaptureZone;
import com.example.raven.data.GameRepository;
import com.example.raven.data.LocationRepository;
import com.example.raven.data.Mission;
import com.example.raven.data.Profile;
import com.example.raven.sensors.LocationTracker;
import com.example.raven.tracking.TrackingManager;
import com.example.raven.tracking.TrackingService;
import com.example.raven.tracking.TrackingState;

import java.util.List;

/**
 * ViewModel utama: menyatukan database, service pelacakan, sensor lokasi,
 * dan AI coach dalam satu state yang dipakai semua layar.
 */
public class GameViewModel extends AndroidViewModel {

    private final GameRepository repository;
    private final LocationTracker locationTracker;

    private final MutableLiveData<double[]> currentLocation = new MutableLiveData<>();
    private final MutableLiveData<String> recommendation = new MutableLiveData<>();
    private final MutableLiveData<Boolean> thinking = new MutableLiveData<>(Boolean.FALSE);

    public GameViewModel(@NonNull Application application) {
        super(application);
        RavenApp app = (RavenApp) application;
        repository = app.getRepository();
        locationTracker = new LocationTracker(application);

        repository.ensureProfile();
        repository.ensureMissions();
        startLocation();
    }

    public LiveData<Profile> profile() {
        return repository.profile();
    }

    public LiveData<List<ActivityRecord>> activities() {
        return repository.activities();
    }

    public LiveData<List<Mission>> missions() {
        return repository.missions();
    }

    public LiveData<List<CaptureZone>> zones() {
        return repository.zones();
    }

    public LiveData<TrackingState> tracking() {
        return TrackingManager.state();
    }

    public LiveData<double[]> currentLocation() {
        return currentLocation;
    }

    public LiveData<String> recommendation() {
        return recommendation;
    }

    public LiveData<Boolean> thinking() {
        return thinking;
    }

    public GameRepository repository() {
        return repository;
    }

    /** Mulai (atau mulai ulang) aliran lokasi setelah izin diberikan. */
    public void startLocation() {
        locationTracker.start(this::onLocation);
    }

    private void onLocation(Location location) {
        final double lat = location.getLatitude();
        final double lng = location.getLongitude();

        currentLocation.setValue(new double[]{lat, lng});
        LocationRepository.get().update(location);
        repository.ensureZones(lat, lng);
        repository.captureZoneAt(lat, lng, zone -> {
            if (zone != null) {
                TrackingManager.notifyMessage(
                        "Zona direbut: " + zone.name + " • +" + zone.rewardXp + " XP");
            }
        });
    }

    public void startTracking(String type) {
        TrackingService.start(getApplication(), type);
    }

    public void stopTracking() {
        TrackingService.stop(getApplication());
    }

    public void claimMission(long missionId) {
        repository.claimMission(missionId);
    }

    public void askRecommendation() {
        if (Boolean.TRUE.equals(thinking.getValue())) {
            return;
        }
        thinking.setValue(Boolean.TRUE);
        ((RavenApp) getApplication()).getCoach().dailyRecommendation(text -> {
            recommendation.setValue(text);
            thinking.setValue(Boolean.FALSE);
        });
    }

    public void clearMessage() {
        TrackingManager.clearMessage();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        locationTracker.stop();
    }
}
