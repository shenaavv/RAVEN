package com.example.raven;

import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.Scanner;

/** Helper HTTP JSON sederhana (HttpURLConnection). Harus dipanggil di background thread. */
public class Http {

    /** Respons non-2xx: menyimpan kode HTTP dan body (dipotong) agar log informatif. */
    public static class HttpError extends Exception {
        public final int code;
        public final String body;
        HttpError(int code, String body) {
            super("HTTP " + code + ": " + shorten(body));
            this.code = code;
            this.body = body == null ? "" : body;
        }
    }

    public static String post(String url, JSONObject body, Map<String, String> headers) throws Exception {
        HttpURLConnection c = open(url, "POST", headers);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        return read(c);
    }

    public static String get(String url, Map<String, String> headers) throws Exception {
        return read(open(url, "GET", headers));
    }

    private static HttpURLConnection open(String url, String method, Map<String, String> headers) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "RAVEN-Android");
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        return c;
    }

    private static String read(HttpURLConnection c) throws Exception {
        try {
            int code = c.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            String res = "";
            if (is != null) {
                Scanner sc = new Scanner(is, "UTF-8").useDelimiter("\\A");
                res = sc.hasNext() ? sc.next() : "";
            }
            if (code < 200 || code >= 300) throw new HttpError(code, res);
            return res;
        } finally {
            c.disconnect();
        }
    }

    /** Pesan error dari body JSON Google ({"error":{"message":...}}) bila ada, selain itu body dipotong. */
    public static String googleError(Exception e) {
        if (e instanceof HttpError) {
            HttpError h = (HttpError) e;
            try {
                JSONObject err = new JSONObject(h.body).optJSONObject("error");
                if (err != null) return "HTTP " + h.code + " " + err.optString("status") + ": " + err.optString("message");
            } catch (Exception ignored) {}
            return h.getMessage();
        }
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    static String shorten(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
