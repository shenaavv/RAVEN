package com.example.raven.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Satu sesi aktivitas (lari / jalan / sepeda). */
@Entity(tableName = "activities")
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
    public int xpEarned;
    public int coinsEarned;
}
