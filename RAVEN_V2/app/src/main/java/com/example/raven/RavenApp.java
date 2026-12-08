package com.example.raven;

import android.app.Application;
import com.example.raven.data.ApiKeys;
import com.example.raven.tracking.Notifications;

public class RavenApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Notifications.createChannels(this);
        ApiKeys.checkAtStartup();
    }
}
