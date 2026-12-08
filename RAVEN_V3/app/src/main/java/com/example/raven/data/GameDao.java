package com.example.raven.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface GameDao {

    // ---------- Profil ----------
    @Query("SELECT * FROM profile WHERE id = 1")
    LiveData<Profile> profileLive();

    @Query("SELECT * FROM profile WHERE id = 1")
    Profile profile();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveProfile(Profile profile);

    // ---------- Aktivitas ----------
    @Query("SELECT * FROM activities ORDER BY startTime DESC")
    LiveData<List<ActivityRecord>> activitiesLive();

    @Query("SELECT * FROM activities ORDER BY startTime DESC LIMIT :limit")
    List<ActivityRecord> recentActivities(int limit);

    @Insert
    long insertActivity(ActivityRecord record);

    // ---------- Misi ----------
    @Query("SELECT * FROM missions ORDER BY completed ASC, id ASC")
    LiveData<List<Mission>> missionsLive();

    @Query("SELECT * FROM missions")
    List<Mission> missions();

    @Insert
    long insertMission(Mission mission);

    @Query("UPDATE missions SET progress = :progress, completed = :completed WHERE id = :id")
    void updateMission(long id, double progress, boolean completed);

    @Query("UPDATE missions SET claimed = 1 WHERE id = :id")
    void markClaimed(long id);

    // ---------- Zona rebutan ----------
    @Query("SELECT * FROM capture_zones ORDER BY captured ASC, id ASC")
    LiveData<List<CaptureZone>> zonesLive();

    @Query("SELECT * FROM capture_zones")
    List<CaptureZone> zones();

    @Insert
    void insertZones(List<CaptureZone> zones);

    @Query("UPDATE capture_zones SET captured = 1, capturedAt = :time WHERE id = :id")
    void captureZone(long id, long time);

    @Query("DELETE FROM capture_zones WHERE captured = 1")
    void clearCapturedZones();
}
