package com.example.raven.data.model;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Kartu aksi hasil AI: kategori, tingkat keparahan, ringkasan, langkah, dan kata kunci tempat. */
public class ActionCard {
    public static final String MEDIS = "medis", KENDARAAN = "kendaraan", MAKANAN = "makanan",
        LANDMARK = "landmark", UMUM = "umum";
    public static final String RENDAH = "rendah", SEDANG = "sedang", DARURAT = "darurat";
    private static final List<String> CATEGORIES = Arrays.asList(MEDIS, KENDARAAN, MAKANAN, LANDMARK, UMUM);
    private static final List<String> SEVERITIES = Arrays.asList(RENDAH, SEDANG, DARURAT);
    private static final int MAX_STEPS = 4;

    public String category = UMUM;
    /** Hanya diisi untuk medis/kendaraan, selain itu null. */
    public String severity;
    public String summary = "";
    public final List<String> steps = new ArrayList<>();
    /** Kata kunci pencarian tempat, null jika tidak perlu. */
    public String query;
    public String reply = "";

    public static ActionCard of(String category, String severity, String summary, String query, String... steps) {
        ActionCard c = new ActionCard();
        c.category = normCategory(category);
        c.severity = hasSeverity(c.category) ? normSeverity(severity) : null;
        c.summary = summary == null ? "" : summary;
        c.query = emptyToNull(query);
        for (String s : steps) addStep(c.steps, s);
        c.reply = c.summary;
        return c;
    }

    /** Parsing toleran: field hilang/salah tipe tidak membuat crash. */
    public static ActionCard fromJson(JSONObject j) {
        ActionCard c = new ActionCard();
        if (j == null) return c;
        c.category = normCategory(j.optString("category", ""));
        c.severity = hasSeverity(c.category) ? normSeverity(j.optString("severity", "")) : null;
        c.summary = clean(j.optString("summary", ""));
        c.reply = clean(j.optString("reply", ""));
        c.query = emptyToNull(j.optString("query", ""));

        Object raw = j.opt("steps");
        if (raw instanceof JSONArray) {
            JSONArray a = (JSONArray) raw;
            for (int i = 0; i < a.length(); i++) addStep(c.steps, a.optString(i, ""));
        } else if (raw instanceof String) {
            for (String line : ((String) raw).split("\\r?\\n")) addStep(c.steps, line);
        }
        if (c.reply.isEmpty()) c.reply = c.summary;
        return c;
    }

    /** Ada isi yang layak ditampilkan sebagai kartu (bukan sekadar obrolan). */
    public boolean isActionable() {
        return !summary.isEmpty() || !steps.isEmpty();
    }

    public boolean isEmergency() { return DARURAT.equals(severity); }

    private static boolean hasSeverity(String category) {
        return MEDIS.equals(category) || KENDARAAN.equals(category);
    }

    private static String normCategory(String s) {
        s = s == null ? "" : s.trim().toLowerCase();
        if (CATEGORIES.contains(s)) return s;
        if (s.contains("medi") || s.contains("sehat") || s.contains("health")) return MEDIS;
        if (s.contains("kendara") || s.contains("motor") || s.contains("mobil") || s.contains("vehicle")) return KENDARAAN;
        if (s.contains("makan") || s.contains("food")) return MAKANAN;
        if (s.contains("landmark") || s.contains("tempat") || s.contains("wisata")) return LANDMARK;
        return UMUM;
    }

    private static String normSeverity(String s) {
        s = s == null ? "" : s.trim().toLowerCase();
        if (SEVERITIES.contains(s)) return s;
        if (s.contains("darurat") || s.contains("emergency") || s.contains("tinggi") || s.contains("high")) return DARURAT;
        if (s.contains("rendah") || s.contains("ringan") || s.contains("low")) return RENDAH;
        return SEDANG;
    }

    private static void addStep(List<String> out, String s) {
        if (out.size() >= MAX_STEPS) return;
        s = clean(s).replaceFirst("^(\\d+[.)]|[-*•])\\s*", "").trim();
        if (!s.isEmpty()) out.add(s);
    }

    private static String clean(String s) {
        if (s == null) return "";
        s = s.trim();
        return s.equalsIgnoreCase("null") ? "" : s;
    }

    private static String emptyToNull(String s) {
        s = clean(s);
        return s.isEmpty() ? null : s;
    }
}
