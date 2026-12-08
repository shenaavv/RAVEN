package com.example.raven.data;

/** Hasil operasi repository async. Selalu dipanggil di main thread. */
public interface RepoCallback<T> {
    void onSuccess(T result);

    /** @param userMessage pesan gagal yang jujur dan aman ditampilkan ke pengguna. */
    void onError(String userMessage);
}
