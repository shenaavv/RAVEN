package com.example.raven.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Misi harian yang progresnya terisi otomatis. */
@Entity(tableName = "missions")
public class Mission {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String title;
    public String description;
    public String type;          // DISTANCE, STEPS, ACTIVITIES, CALORIES, CAPTURE
    public double target;
    public double progress;
    public int rewardXp = 10;
    public int rewardCoins = 10;
    public boolean completed;
    public boolean claimed;
    public long createdAt = System.currentTimeMillis();
}
