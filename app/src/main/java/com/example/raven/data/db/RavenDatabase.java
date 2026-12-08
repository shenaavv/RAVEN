package com.example.raven.data.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/** Database lokal RAVEN (raven.db). Saat ini berisi riwayat sesi olahraga. */
@Database(entities = {ActivityRecord.class}, version = 1, exportSchema = false)
public abstract class RavenDatabase extends RoomDatabase {

    public abstract ActivityDao activityDao();

    private static volatile RavenDatabase instance;

    public static RavenDatabase get(Context context) {
        if (instance == null) {
            synchronized (RavenDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    RavenDatabase.class,
                                    "raven.db")
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return instance;
    }
}
