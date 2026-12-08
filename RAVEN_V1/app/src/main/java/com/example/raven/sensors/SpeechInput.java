package com.example.raven.sensors;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import java.util.ArrayList;

/**
 * Input suara memakai SpeechRecognizer di dalam aplikasi (bukan dialog eksternal), sehingga kegagalan
 * terbaca jelas. Jika bahasa Indonesia tidak tersedia di pengenal HP, dicoba sekali lagi dengan bahasa bawaan HP.
 * Wajib dipanggil di main thread. Butuh izin RECORD_AUDIO.
 */
public class SpeechInput implements DefaultLifecycleObserver {
    public interface Listener {
        void onListening();
        void onPartial(String text);
        void onResult(String text);
        void onError(String userMessage);
    }

    private static final String TAG = "RAVEN";
    private static final int ERROR_LANGUAGE_NOT_SUPPORTED = 12, ERROR_LANGUAGE_UNAVAILABLE = 13;

    private final Context ctx;
    private final Listener listener;
    private SpeechRecognizer recognizer;
    private boolean triedDefaultLanguage;
    private boolean active;

    public SpeechInput(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public boolean isAvailable() { return SpeechRecognizer.isRecognitionAvailable(ctx); }
    public boolean isActive() { return active; }

    public void start() {
        if (!isAvailable()) { listener.onError("Pengenal suara tidak tersedia di HP ini. Ketik saja ya."); return; }
        triedDefaultLanguage = false;
        listen("id-ID");
    }

    public void stop() {
        active = false;
        if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); recognizer = null; }
    }

    @Override public void onPause(@NonNull LifecycleOwner owner) { stop(); }

    private void listen(String language) {
        stop();
        recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
        recognizer.setRecognitionListener(new Callback());
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
        if (language != null) {
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
             .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language);
        }
        active = true;
        recognizer.startListening(i);
    }

    private class Callback implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle b) { listener.onListening(); }
        @Override public void onBeginningOfSpeech() {}
        @Override public void onRmsChanged(float rms) {}
        @Override public void onBufferReceived(byte[] buf) {}
        @Override public void onEndOfSpeech() {}
        @Override public void onEvent(int type, Bundle b) {}

        @Override public void onPartialResults(Bundle b) {
            String t = first(b);
            if (t != null) listener.onPartial(t);
        }

        @Override public void onResults(Bundle b) {
            String t = first(b);
            stop();
            if (t == null || t.trim().isEmpty()) listener.onError("Suara tidak tertangkap. Coba lagi lebih dekat ke mic.");
            else listener.onResult(t.trim());
        }

        @Override public void onError(int code) {
            Log.w(TAG, "SpeechRecognizer error " + code);
            if ((code == ERROR_LANGUAGE_NOT_SUPPORTED || code == ERROR_LANGUAGE_UNAVAILABLE) && !triedDefaultLanguage) {
                triedDefaultLanguage = true;
                listen(null);   // bahasa Indonesia belum terpasang: pakai bahasa bawaan HP
                return;
            }
            stop();
            listener.onError(message(code));
        }
    }

    private static String first(Bundle b) {
        if (b == null) return null;
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() ? null : r.get(0);
    }

    private static String message(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "Suara tidak tertangkap. Coba lagi lebih dekat ke mic.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                return "Pengenal suara butuh internet dan sedang gagal terhubung. Ketik saja ya.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Izin mikrofon belum diberikan.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Mic sedang dipakai aplikasi lain. Coba sebentar lagi.";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Mic tidak bisa merekam. Coba lagi.";
            case ERROR_LANGUAGE_NOT_SUPPORTED:
            case ERROR_LANGUAGE_UNAVAILABLE:
                return "Bahasa untuk pengenal suara belum terpasang di HP ini. Ketik saja ya.";
            default:
                return "Pengenal suara gagal (kode " + code + "). Ketik saja ya.";
        }
    }
}
