package com.example.raven.data.db;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ActivityDao {

    @Query("SELECT * FROM sessions ORDER BY startTime DESC")
    LiveData<List<ActivityRecord>> sessionsLive();

    @Insert
    long insert(ActivityRecord record);

    @Query("DELETE FROM sessions")
    int deleteAll();
}
