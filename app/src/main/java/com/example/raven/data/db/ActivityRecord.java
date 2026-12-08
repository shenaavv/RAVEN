package com.example.raven.data.db;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Satu sesi olahraga yang sudah selesai (lari, jalan, atau sepeda). */
@Entity(tableName = "sessions")
public class ActivityRecord {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String type;          // RUN, WALK, CYCLE
    public long startTime;
    public long endTime;
    public double distanceM;
    public long durationSec;
    public int steps;
    public int calories;
    public String route;         // JSON [[lat,lng],...]
}
