package com.example.raven.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.raven.data.model.AiIntent;
import com.example.raven.data.model.Place;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;
import java.util.Arrays;
import org.junit.Test;

/** Fallback AI lokal + peringkat rekomendasi (logika murni, tanpa jaringan). */
public class ConciergeTest {

    private static OsmCategory cat(String text) {
        AiIntent a = AiRepository.local(text, false);
        return a.query == null ? null : a.query.category;
    }

    @Test public void obatBeatsSakit() {
        assertEquals(OsmCategory.APOTEK, cat("aku sakit mau beli obat"));
        assertEquals(OsmCategory.APOTEK, cat("aku pusing mau beli obat"));
    }

    @Test public void generalWordsOnlyWhenNoSpecific() {
        assertEquals(OsmCategory.RUMAH_SAKIT, cat("aku lagi sakit"));
        assertEquals(OsmCategory.BENGKEL, cat("motor aku rusak"));
        assertEquals(OsmCategory.BENGKEL, cat("ban motor bocor nih"));
        assertEquals(OsmCategory.MAKAN, cat("laper nih"));
        assertEquals(OsmCategory.KAFE, cat("pengen ngopi"));
    }

    @Test public void wholeWordsOnly() {
        // "rs" tidak boleh cocok di dalam "kursus"
        assertNull(cat("aku mau kursus"));
    }

    @Test public void emergencyGoesToHospital() {
        AiIntent a = AiRepository.local("temanku pingsan", false);
        assertTrue(a.emergency);
        assertEquals(AiIntent.DARURAT, a.intent);
        assertEquals(OsmCategory.RUMAH_SAKIT, a.query.category);
        assertTrue(a.offline);
    }

    @Test public void filtersFromText() {
        AiIntent a = AiRepository.local("apotek yang buka dalam 500 meter, aku jalan kaki", false);
        assertTrue(a.query.openNow);
        assertEquals(Integer.valueOf(500), a.query.maxDistanceM);
        assertEquals(RouteRepository.Mode.JALAN, a.query.mode);
        assertEquals(Integer.valueOf(2000), AiRepository.local("bengkel 2 km", false).query.maxDistanceM);
    }

    @Test public void vibeWalkMapsToParkOrWalkMode() {
        AiIntent a = AiRepository.local("jalan sore santai", false);
        assertEquals(OsmCategory.TAMAN, a.query.category);
        assertEquals(RouteRepository.Mode.JALAN, a.query.mode);
        assertEquals(OsmCategory.KAFE, cat("jalan sore santai cari kafe & taman"));
    }

    @Test public void vibeWithVehicleKeepsVehicleMode() {
        AiIntent a = AiRepository.local("santai naik motor cari taman", false);
        assertEquals(RouteRepository.Mode.KENDARAAN, a.query.mode);
    }

    @Test public void multipleCategoriesMentionTheOtherInReply() {
        AiIntent a = AiRepository.local("cari kafe dan taman", false);
        assertEquals(OsmCategory.KAFE, a.query.category);
        assertTrue(a.reply.contains("taman"));
        AiIntent single = AiRepository.local("cari kafe", false);
        assertTrue(!single.reply.contains("juga bisa"));
    }

    @Test public void unknownGivesHintWithoutQuery() {
        AiIntent a = AiRepository.local("halo apa kabar", false);
        assertNull(a.query);
        assertEquals(AiIntent.LAINNYA, a.intent);
        assertTrue(!a.reply.isEmpty());
    }

    // ---------- Peringkat ----------

    private static Place place(String id, float dist, int open) {
        Place p = new Place();
        p.osmId = id; p.name = id; p.distM = dist; p.openNow = open;
        return p;
    }

    private static PlaceHistory favorite(String id) {
        return new PlaceHistory() {
            @Override public int stars(String osmId) { return osmId.equals(id) ? 5 : 0; }
            @Override public boolean visited(String osmId) { return false; }
        };
    }

    @Test public void reasonsComeFromData() {
        Place a = place("a", 300, 1), b = place("b", 600, -1), c = place("c", 900, 0), d = place("d", 1200, -1);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(OsmCategory.APOTEK, null, false, null, null), Arrays.asList(a, b, c, d), PlaceHistory.NONE);
        assertEquals(3, r.top.size());
        assertSame(a, r.top.get(0).place);
        assertEquals(Arrays.asList("paling dekat", "buka sekarang"), r.top.get(0).reasons);
        assertTrue(r.top.get(1).reasons.isEmpty());
        assertEquals(4, r.all.size());
        assertNull(r.note);
    }

    @Test public void favoriteWithinReasonableDistanceFirst() {
        Place near = place("near", 300, -1), fav = place("fav", 600, -1);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(OsmCategory.APOTEK, null, false, null, null), Arrays.asList(near, fav), favorite("fav"));
        assertSame(fav, r.top.get(0).place);
        assertEquals(Arrays.asList("⭐ favoritmu"), r.top.get(0).reasons);
        assertEquals(Arrays.asList("paling dekat"), r.top.get(1).reasons);
    }

    @Test public void farFavoriteNotPromoted() {
        Place near = place("near", 300, -1), fav = place("fav", 5000, -1);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(OsmCategory.APOTEK, null, false, null, null), Arrays.asList(near, fav), favorite("fav"));
        assertSame(near, r.top.get(0).place);
    }

    @Test public void openNowFilterIsHonestWhenNothingKnownOpen() {
        Place a = place("a", 300, -1), b = place("b", 600, 0);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(OsmCategory.APOTEK, null, true, null, null), Arrays.asList(a, b), PlaceHistory.NONE);
        assertEquals(2, r.top.size());
        assertTrue(r.note != null && r.note.contains("buka"));
    }

    @Test public void openNowFilterKeepsOnlyOpen() {
        Place a = place("a", 300, -1), b = place("b", 600, 1);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(OsmCategory.APOTEK, null, true, null, null), Arrays.asList(a, b), PlaceHistory.NONE);
        assertEquals(1, r.top.size());
        assertSame(b, r.top.get(0).place);
    }

    @Test public void nameSearchKeepsRelevanceOrder() {
        Place far = place("far", 3000, -1), near = place("near", 100, -1);
        Recommendation.Result r = RecommendationRepository.rank(
            new PlaceQuery(null, "Tugu Pahlawan", false, null, null), Arrays.asList(far, near), PlaceHistory.NONE);
        assertSame(far, r.top.get(0).place);
    }
}
