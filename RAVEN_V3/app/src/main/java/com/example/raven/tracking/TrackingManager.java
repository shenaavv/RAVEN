package com.example.raven.tracking;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * State global sesi olahraga. Service menulis, UI membaca lewat LiveData,
 * jadi layar tetap sinkron walaupun dihancurkan dan dibuat ulang.
 */
public final class TrackingManager {

    public interface Update {
        void apply(TrackingState state);
    }

    private static final MutableLiveData<TrackingState> STATE =
            new MutableLiveData<>(new TrackingState());

    private TrackingManager() {
    }

    public static LiveData<TrackingState> state() {
        return STATE;
    }

    public static TrackingState current() {
        TrackingState s = STATE.getValue();
        return s == null ? new TrackingState() : s;
    }

    /** Ubah state dengan aman dari thread mana pun. */
    public static void update(Update change) {
        TrackingState copy = current().copy();
        change.apply(copy);
        STATE.postValue(copy);
    }

    public static void start(String type) {
        TrackingState s = new TrackingState();
        s.active = true;
        s.type = type;
        s.startTime = System.currentTimeMillis();
        STATE.postValue(s);
    }

    public static void notifyMessage(String message) {
        TrackingState copy = current().copy();
        copy.message = message;
        STATE.postValue(copy);
    }

    public static void clearMessage() {
        TrackingState copy = current().copy();
        copy.message = null;
        STATE.postValue(copy);
    }

    public static void reset() {
        STATE.postValue(new TrackingState());
    }
}
