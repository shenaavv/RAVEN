package com.example.raven.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Profil pemain (baris tunggal, id selalu 1). */
@Entity(tableName = "profile")
public class Profile {

    @PrimaryKey
    public int id = 1;

    public String name = "Runner";
    public int level = 1;
    public int xp = 0;
    public int coins = 0;
    public double totalDistanceM = 0.0;
    public long totalSteps = 0L;
    public int totalActivities = 0;
    public int streakDays = 0;
    public String lastActiveDay = "";
}
