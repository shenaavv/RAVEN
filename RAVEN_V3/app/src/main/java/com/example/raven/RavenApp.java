package com.example.raven;

import android.app.Application;

import com.example.raven.ai.AiCoach;
import com.example.raven.ai.GeminiClient;
import com.example.raven.data.ApiKeys;
import com.example.raven.data.AppDatabase;
import com.example.raven.data.GameRepository;
import com.example.raven.sensors.SensorHub;
import com.example.raven.tracking.Notifications;

/**
 * Application RAVEN + container sederhana: database, repository, klien AI, dan sensor.
 * Validasi API key dilakukan sekali saat start lewat {@link ApiKeys}.
 */
public class RavenApp extends Application {

    private AppDatabase database;
    private GameRepository repository;
    private GeminiClient gemini;
    private AiCoach coach;
    private SensorHub sensors;

    @Override
    public void onCreate() {
        super.onCreate();
        ApiKeys.checkAtStartup();
        Notifications.createChannels(this);
    }

    public AppDatabase getDatabase() {
        if (database == null) {
            database = AppDatabase.get(this);
        }
        return database;
    }

    public GameRepository getRepository() {
        if (repository == null) {
            repository = new GameRepository(getDatabase().gameDao());
        }
        return repository;
    }

    public GeminiClient getGemini() {
        if (gemini == null) {
            gemini = new GeminiClient();
        }
        return gemini;
    }

    public AiCoach getCoach() {
        if (coach == null) {
            coach = new AiCoach(getRepository(), getGemini());
        }
        return coach;
    }

    public SensorHub getSensors() {
        if (sensors == null) {
            sensors = new SensorHub(this);
        }
        return sensors;
    }
}
