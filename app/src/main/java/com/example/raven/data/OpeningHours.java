package com.example.raven.data;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser sederhana tag OSM opening_hours. Mendukung:
 *   "24/7", "Mo-Su 08:00-22:00", "Mo-Fr 08:00-17:00; Sa 08:00-12:00; Su off",
 *   "Mo,We,Fr 09:00-12:00,13:00-17:00", "18:00-02:00" (lewat tengah malam), "08:00-17:00" (setiap hari).
 * Aturan belakangan menimpa aturan sebelumnya untuk hari yang sama (semantik OSM).
 * Apa pun yang tidak dikenali (PH, bulan, "sunrise", komentar, dll.) -> UNKNOWN, bukan tebakan.
 */
public final class OpeningHours {
    public static final int OPEN = 1, CLOSED = 0, UNKNOWN = -1;

    private static final String[] DAYS = {"mo", "tu", "we", "th", "fr", "sa", "su"};
    private static final Pattern RANGE = Pattern.compile("(\\d{1,2}):(\\d{2})-(\\d{1,2}):(\\d{2})");

    private OpeningHours() {}

    public static int status(String raw) { return status(raw, Calendar.getInstance()); }

    static int status(String raw, Calendar now) {
        if (raw == null) return UNKNOWN;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return UNKNOWN;
        if (s.equals("24/7")) return OPEN;
        try {
            List<Rule> rules = new ArrayList<>();
            for (String part : s.split(";")) {
                part = part.trim();
                if (!part.isEmpty()) rules.add(Rule.parse(part));
            }
            if (rules.isEmpty()) return UNKNOWN;

            int today = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Senin = 0
            int yesterday = (today + 6) % 7;
            int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);

            Rule t = lastRuleFor(rules, today), y = lastRuleFor(rules, yesterday);
            if (t != null) for (int[] r : t.ranges) {
                int end = r[1] <= r[0] ? 24 * 60 : r[1];           // lewat tengah malam: bagian hari ini
                if (minute >= r[0] && minute < end) return OPEN;
            }
            if (y != null) for (int[] r : y.ranges) {
                if (r[1] <= r[0] && minute < r[1]) return OPEN;     // sisa dari kemarin malam
            }
            return CLOSED;
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }

    private static Rule lastRuleFor(List<Rule> rules, int day) {
        Rule found = null;
        for (Rule r : rules) if (r.days[day]) found = r;
        return found;
    }

    private static final class Rule {
        final boolean[] days = new boolean[7];
        final List<int[]> ranges = new ArrayList<>();   // menit [mulai, selesai]; kosong = tutup

        static Rule parse(String part) {
            Rule r = new Rule();
            String daySel, timeSel;
            Matcher first = Pattern.compile("\\d|off|closed").matcher(part);
            if (!first.find()) throw new IllegalArgumentException(part);
            daySel = part.substring(0, first.start()).trim();
            timeSel = part.substring(first.start()).trim();

            if (daySel.isEmpty()) java.util.Arrays.fill(r.days, true);
            else for (String d : daySel.split(",")) {
                d = d.trim();
                if (d.isEmpty()) continue;
                String[] ab = d.split("-");
                int a = dayIndex(ab[0]), b = ab.length > 1 ? dayIndex(ab[1]) : a;
                if (ab.length > 2) throw new IllegalArgumentException(d);
                for (int i = a; ; i = (i + 1) % 7) { r.days[i] = true; if (i == b) break; }
            }

            if (timeSel.equals("off") || timeSel.equals("closed")) return r;
            for (String t : timeSel.split(",")) {
                Matcher m = RANGE.matcher(t.trim());
                if (!m.matches()) throw new IllegalArgumentException(t);
                int start = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
                int end = Integer.parseInt(m.group(3)) * 60 + Integer.parseInt(m.group(4));
                if (start > 24 * 60 || end > 24 * 60) throw new IllegalArgumentException(t);
                if (start == 0 && end == 24 * 60) end = 24 * 60;
                r.ranges.add(new int[]{start, end == 0 ? 24 * 60 : end});
            }
            return r;
        }

        private static int dayIndex(String d) {
            d = d.trim();
            for (int i = 0; i < DAYS.length; i++) if (DAYS[i].equals(d)) return i;
            throw new IllegalArgumentException(d);
        }
    }
}
