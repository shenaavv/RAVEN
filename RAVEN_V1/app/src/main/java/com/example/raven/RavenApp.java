package com.example.raven;

import android.app.Application;
import com.example.raven.data.ApiKeys;

public class RavenApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ApiKeys.checkAtStartup();
    }
}
