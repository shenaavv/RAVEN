package com.example.raven;

import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.Scanner;

/** Helper POST JSON sederhana (HttpURLConnection). Harus dipanggil di background thread. */
public class Http {
    public static String post(String url, JSONObject body, Map<String, String> headers) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("Content-Type", "application/json");
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        int code = c.getResponseCode();
        InputStream is = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        Scanner sc = new Scanner(is, "UTF-8").useDelimiter("\\A");
        String res = sc.hasNext() ? sc.next() : "";
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + res);
        return res;
    }
}
