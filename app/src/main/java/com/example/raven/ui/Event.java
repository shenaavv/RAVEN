package com.example.raven.ui;

/**
 * Pembungkus event sekali pakai di LiveData (Toast, Snackbar, navigasi).
 * Setelah layar diputar, observer baru menerima nilai terakhir lagi; getIfNotHandled() mencegahnya tampil ulang.
 */
public class Event<T> {
    private final T content;
    private boolean handled;

    public Event(T content) { this.content = content; }

    /** null jika event sudah pernah ditangani. */
    public T getIfNotHandled() {
        if (handled) return null;
        handled = true;
        return content;
    }

    public T peek() { return content; }
}
