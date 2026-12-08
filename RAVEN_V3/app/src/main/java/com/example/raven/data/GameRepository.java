package com.example.raven.data;

import androidx.lifecycle.LiveData;

import com.example.raven.util.Fmt;
import com.example.raven.util.Geo;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sumber kebenaran tunggal untuk seluruh data game: profil, aktivitas,
 * misi, dan zona rebutan. Semua aturan XP / level / streak ada di sini.
 *
 * Semua operasi tulis dijalankan pada satu thread background, dan LiveData
 * dari Room otomatis memperbarui UI.
 */
public class GameRepository {

    public static final int XP_PER_LEVEL = 500;
    public static final int ZONE_COUNT = 6;

    private static final String[] ZONE_NAMES = {
            "Taman Kota", "Jembatan Tua", "Lapangan Bola", "Tugu Selatan",
            "Danau Kecil", "Alun-alun", "Bukit Hijau", "Stasiun Lama"
    };

    /** Callback sederhana untuk hasil operasi di background. */
    public interface Callback<T> {
        void onResult(T value);
    }

    private final GameDao dao;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Random random = new Random();

    public GameRepository(GameDao dao) {
        this.dao = dao;
    }

    public LiveData<Profile> profile() {
        return dao.profileLive();
    }

    public LiveData<List<ActivityRecord>> activities() {
        return dao.activitiesLive();
    }

    public LiveData<List<Mission>> missions() {
        return dao.missionsLive();
    }

    public LiveData<List<CaptureZone>> zones() {
        return dao.zonesLive();
    }

    public static int levelFor(int xp) {
        return 1 + xp / XP_PER_LEVEL;
    }

    public static int xpIntoLevel(int xp) {
        return xp % XP_PER_LEVEL;
    }

    // ------------------------------------------------------------------
    // Inisialisasi
    // ------------------------------------------------------------------

    public void ensureProfile() {
        io.execute(() -> {
            if (dao.profile() == null) {
                dao.saveProfile(new Profile());
            }
        });
    }

    public void ensureMissions() {
        io.execute(() -> {
            if (!dao.missions().isEmpty()) {
                return;
            }
            dao.insertMission(buildMission("Lari 3 km hari ini",
                    "Selesaikan total 3.000 m dalam satu atau beberapa sesi.",
                    "DISTANCE", 3000, 80, 50));
            dao.insertMission(buildMission("5.000 langkah",
                    "Sensor step counter mencatat langkahmu hari ini.",
                    "STEPS", 5000, 60, 35));
            dao.insertMission(buildMission("Selesaikan 2 sesi",
                    "Dua sesi olahraga apa pun (lari, jalan, atau sepeda).",
                    "ACTIVITIES", 2, 70, 40));
            dao.insertMission(buildMission("Bakar 300 kkal",
                    "Total kalori terbakar hari ini.",
                    "CALORIES", 300, 90, 55));
            dao.insertMission(buildMission("Rebut 1 zona",
                    "Datangi penanda di peta dan rebut zonanya.",
                    "CAPTURE", 1, 100, 80));
        });
    }

    private Mission buildMission(String title, String desc, String type,
                                 double target, int xp, int coins) {
        Mission m = new Mission();
        m.title = title;
        m.description = desc;
        m.type = type;
        m.target = target;
        m.rewardXp = xp;
        m.rewardCoins = coins;
        return m;
    }

    /** Buat zona rebutan di sekitar posisi pemain bila belum ada. */
    public void ensureZones(final double lat, final double lng) {
        io.execute(() -> {
            List<CaptureZone> existing = dao.zones();
            if (!existing.isEmpty()) {
                boolean allCaptured = true;
                for (CaptureZone z : existing) {
                    if (!z.captured) {
                        allCaptured = false;
                        break;
                    }
                }
                if (!allCaptured) {
                    return;
                }
                dao.clearCapturedZones();
            }
            seedZones(lat, lng);
        });
    }

    private void seedZones(double lat, double lng) {
        List<String> pool = new ArrayList<>(Arrays.asList(ZONE_NAMES));
        Collections.shuffle(pool);
        String[] kinds = {"FLAG", "GYM", "RESOURCE"};
        List<CaptureZone> zones = new ArrayList<>();

        for (int i = 0; i < ZONE_COUNT && i < pool.size(); i++) {
            double bearing = random.nextDouble() * 360.0;
            double distance = 180.0 + random.nextDouble() * 370.0;
            double[] point = Geo.offset(lat, lng, distance, bearing);

            CaptureZone zone = new CaptureZone();
            zone.name = pool.get(i) + " #" + (i + 1);
            zone.lat = point[0];
            zone.lng = point[1];
            zone.radiusM = 55f;
            zone.rewardXp = 60 + random.nextInt(60);
            zone.rewardCoins = 40 + random.nextInt(40);
            zone.kind = kinds[random.nextInt(kinds.length)];
            zones.add(zone);
        }
        dao.insertZones(zones);
    }

    // ------------------------------------------------------------------
    // Menyimpan sesi olahraga
    // ------------------------------------------------------------------

    public void saveActivity(final String type,
                             final long startTime,
                             final long endTime,
                             final double distanceM,
                             final long durationSec,
                             final int steps,
                             final List<double[]> route,
                             final Callback<ActivityRecord> callback) {
        io.execute(() -> {
            ensureProfileSync();

            int calories = caloriesFor(type, distanceM, durationSec);
            int baseXp = 20 + ((int) (distanceM / 100.0)) * 2;
            int baseCoins = 10 + ((int) (distanceM / 100.0));

            ActivityRecord record = new ActivityRecord();
            record.type = type;
            record.startTime = startTime;
            record.endTime = endTime;
            record.distanceM = distanceM;
            record.durationSec = durationSec;
            record.steps = steps;
            record.calories = calories;
            record.route = encodeRoute(route);
            record.xpEarned = baseXp;
            record.coinsEarned = baseCoins;
            record.id = dao.insertActivity(record);

            Profile p = dao.profile();
            if (p == null) {
                p = new Profile();
            }
            p.streakDays = computeStreak(p);
            p.lastActiveDay = dayKey(0);
            p.xp = p.xp + baseXp;
            p.level = levelFor(p.xp);
            p.coins = p.coins + baseCoins;
            p.totalDistanceM = p.totalDistanceM + distanceM;
            p.totalSteps = p.totalSteps + steps;
            p.totalActivities = p.totalActivities + 1;
            dao.saveProfile(p);

            advanceMissions(type, distanceM, steps, calories);

            if (callback != null) {
                callback.onResult(record);
            }
        });
    }

    private void ensureProfileSync() {
        if (dao.profile() == null) {
            dao.saveProfile(new Profile());
        }
    }

    private void advanceMissions(String type, double distanceM, int steps, int calories) {
        List<Mission> list = dao.missions();
        for (Mission m : list) {
            if (m.completed) {
                continue;
            }
            double delta;
            switch (m.type) {
                case "DISTANCE":
                    delta = distanceM;
                    break;
                case "STEPS":
                    delta = steps;
                    break;
                case "ACTIVITIES":
                    delta = 1;
                    break;
                case "CALORIES":
                    delta = calories;
                    break;
                default:
                    delta = 0;
                    break;
            }
            if (delta <= 0) {
                continue;
            }
            double progress = Math.min(m.target, m.progress + delta);
            dao.updateMission(m.id, progress, progress >= m.target);
        }
    }

    // ------------------------------------------------------------------
    // Zona rebutan
    // ------------------------------------------------------------------

    /** Rebut zona bila pemain berada di dalam radiusnya. */
    public void captureZoneAt(final double lat, final double lng,
                              final Callback<CaptureZone> callback) {
        io.execute(() -> {
            CaptureZone target = null;
            for (CaptureZone z : dao.zones()) {
                if (z.captured) {
                    continue;
                }
                if (Geo.distanceMeters(lat, lng, z.lat, z.lng) <= z.radiusM) {
                    target = z;
                    break;
                }
            }
            if (target == null) {
                if (callback != null) {
                    callback.onResult(null);
                }
                return;
            }

            target.captured = true;
            target.capturedAt = System.currentTimeMillis();
            dao.captureZone(target.id, target.capturedAt);

            ensureProfileSync();
            Profile p = dao.profile();
            if (p != null) {
                p.xp = p.xp + target.rewardXp;
                p.level = levelFor(p.xp);
                p.coins = p.coins + target.rewardCoins;
                dao.saveProfile(p);
            }
            touchCaptureMission();

            if (callback != null) {
                callback.onResult(target);
            }
        });
    }

    private void touchCaptureMission() {
        for (Mission m : dao.missions()) {
            if (!"CAPTURE".equals(m.type) || m.completed) {
                continue;
            }
            double progress = Math.min(m.target, m.progress + 1);
            dao.updateMission(m.id, progress, progress >= m.target);
        }
    }

    // ------------------------------------------------------------------
    // Misi
    // ------------------------------------------------------------------

    public void claimMission(final long missionId) {
        io.execute(() -> {
            Mission target = null;
            for (Mission m : dao.missions()) {
                if (m.id == missionId) {
                    target = m;
                    break;
                }
            }
            if (target == null || !target.completed || target.claimed) {
                return;
            }
            dao.markClaimed(missionId);

            ensureProfileSync();
            Profile p = dao.profile();
            if (p != null) {
                p.xp = p.xp + target.rewardXp;
                p.level = levelFor(p.xp);
                p.coins = p.coins + target.rewardCoins;
                dao.saveProfile(p);
            }
        });
    }

    // ------------------------------------------------------------------
    // Helper
    // ------------------------------------------------------------------

    private int caloriesFor(String type, double distanceM, long durationSec) {
        double km = distanceM / 1000.0;
        double perKm;
        switch (type) {
            case "RUN":
                perKm = 72.0;
                break;
            case "CYCLE":
                perKm = 32.0;
                break;
            default:
                perKm = 48.0;
                break;
        }
        double byDistance = km * perKm;
        double byTime = durationSec / 60.0 * 4.0;
        return Math.max(1, (int) (byDistance + byTime * 0.3));
    }

    private int computeStreak(Profile current) {
        String today = dayKey(0);
        if (today.equals(current.lastActiveDay)) {
            return Math.max(1, current.streakDays);
        }
        if (dayKey(-1).equals(current.lastActiveDay)) {
            return current.streakDays + 1;
        }
        return 1;
    }

    private String dayKey(int offsetDays) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offsetDays);
        int y = cal.get(Calendar.YEAR);
        int m = cal.get(Calendar.MONTH) + 1;
        int d = cal.get(Calendar.DAY_OF_MONTH);
        return y + "-" + (m < 10 ? "0" + m : String.valueOf(m)) + "-" + (d < 10 ? "0" + d : String.valueOf(d));
    }

    // ------------------------------------------------------------------
    // Route <-> JSON
    // ------------------------------------------------------------------

    public String encodeRoute(List<double[]> points) {
        JSONArray array = new JSONArray();
        if (points != null) {
            for (double[] p : points) {
                try {
                    JSONArray pair = new JSONArray();
                    pair.put(p[0]);
                    pair.put(p[1]);
                    array.put(pair);
                } catch (JSONException ignored) {
                }
            }
        }
        return array.toString();
    }

    // ------------------------------------------------------------------
    // Konteks untuk AI
    // ------------------------------------------------------------------

    /** Ringkasan teks profil untuk konteks Gemini. */
    public void buildAiContext(final Callback<String> callback) {
        io.execute(() -> {
            ensureProfileSync();
            Profile p = dao.profile();
            if (p == null) {
                p = new Profile();
            }
            List<ActivityRecord> recent = dao.recentActivities(5);
            List<Mission> missions = dao.missions();
            List<CaptureZone> zones = dao.zones();

            int captured = 0;
            for (CaptureZone z : zones) {
                if (z.captured) {
                    captured++;
                }
            }

            StringBuilder sb = new StringBuilder();
            sb.append("DATA PENGGUNA RAVEN:\n");
            sb.append("- Nama: ").append(p.name).append("\n");
            sb.append("- Level ").append(p.level)
                    .append(" (XP ").append(p.xp).append(", ")
                    .append(xpIntoLevel(p.xp)).append("/").append(XP_PER_LEVEL)
                    .append(" menuju level berikutnya)\n");
            sb.append("- Koin: ").append(p.coins).append("\n");
            sb.append(String.format(Locale.US,
                    "- Total jarak: %.2f km, total %d sesi, streak %d hari%n",
                    p.totalDistanceM / 1000.0, p.totalActivities, p.streakDays));
            sb.append("- Total langkah: ").append(p.totalSteps).append("\n");

            if (recent.isEmpty()) {
                sb.append("- Belum ada aktivitas tercatat.\n");
            } else {
                sb.append("- 5 aktivitas terakhir:\n");
                for (ActivityRecord a : recent) {
                    double pace = a.distanceM > 0 ? a.durationSec / (a.distanceM / 1000.0) : 0;
                    sb.append(String.format(Locale.US,
                            "   * %s • %.2f km • %d menit • pace %.0f dtk/km • %d kkal%n",
                            a.type, a.distanceM / 1000.0, a.durationSec / 60, pace, a.calories));
                }
            }

            boolean anyActive = false;
            for (Mission m : missions) {
                if (m.completed) {
                    continue;
                }
                if (!anyActive) {
                    sb.append("- Misi aktif: ");
                    anyActive = true;
                } else {
                    sb.append("; ");
                }
                sb.append(m.title).append(" (").append((int) m.progress).append("/").append((int) m.target).append(")");
            }
            if (anyActive) {
                sb.append("\n");
            }

            sb.append("- Zona dikuasai: ").append(captured).append(" dari ").append(zones.size()).append("\n");

            callback.onResult(sb.toString());
        });
    }

    public static String distanceText(double meters) {
        return Fmt.distance(meters);
    }
}
