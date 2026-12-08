package com.example.raven.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Zona di peta yang bisa direbut (gaya game lokasi). */
@Entity(tableName = "capture_zones")
public class CaptureZone {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String name;
    public double lat;
    public double lng;
    public float radiusM = 60f;
    public int rewardXp = 60;
    public int rewardCoins = 40;
    public boolean captured;
    public long capturedAt;
    public String kind = "FLAG"; // FLAG, GYM, RESOURCE
}
