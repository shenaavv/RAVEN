package com.example.raven;

import android.app.Application;

public class RavenApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ApiKeys.checkAtStartup();
    }
}
