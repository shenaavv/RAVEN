package com.example.raven.data;

import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Map;
import java.util.Scanner;

/** Helper HTTP sederhana (HttpURLConnection). Harus dipanggil di background thread. */
public class Http {
    /** Wajib untuk layanan OSM: UA bawaan Android ("Dalvik/...") ditolak 403 oleh server demo OSRM. */
    public static final String USER_AGENT = "RAVEN-Android/1.0 (student project)";
    private static final int CONNECT_MS = 15000, READ_MS = 30000;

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
        HttpURLConnection c = open(url, "POST", headers, READ_MS);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        return read(c);
    }

    /** POST application/x-www-form-urlencoded (dipakai Overpass). */
    public static String postForm(String url, Map<String, String> form, int readTimeoutMs) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        HttpURLConnection c = open(url, "POST", null, readTimeoutMs);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        try (OutputStream os = c.getOutputStream()) { os.write(sb.toString().getBytes("UTF-8")); }
        return read(c);
    }

    public static String get(String url, Map<String, String> headers) throws Exception {
        return read(open(url, "GET", headers, READ_MS));
    }

    private static HttpURLConnection open(String url, String method, Map<String, String> headers, int readMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(CONNECT_MS);
        c.setReadTimeout(readMs);
        c.setRequestProperty("User-Agent", USER_AGENT);
        c.setRequestProperty("Accept-Language", "id,en");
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

    /** Ringkasan error untuk log: pesan Google ({"error":{"message":...}}) bila ada, selain itu kode + body dipotong. */
    public static String describe(Exception e) {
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

    public static String shorten(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
