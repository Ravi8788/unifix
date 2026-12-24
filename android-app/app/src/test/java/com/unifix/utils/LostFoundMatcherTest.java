package com.unifix.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.unifix.models.LostFoundItem;

import org.junit.Test;

public final class LostFoundMatcherTest {
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;

    @Test
    public void synonymAndAccentedTextProduceDeterministicScoreAndReasons() {
        LostFoundItem lost = item("Mobile Phone", "A blue cellphone with a cracked corner.", "loc_a");
        LostFoundItem found = item("Smartphone", "A blue phone with a cracked corner.", "loc_a");
        lost.setNameNormalized("mobile phone");
        found.setNameNormalized("smartphone");
        lost.setLostAt(1_000L);
        found.setFoundAt(1_000L + DAY_MS);

        LostFoundMatcher.MatchScore score = LostFoundMatcher.score(lost, found);

        assertNotNull("lostAt=" + lost.getLostAt() + ", foundAt=" + found.getFoundAt()
                + ", name=" + lost.getNameNormalized() + "/" + found.getNameNormalized()
                + ", description=" + lost.getDescription() + "/" + found.getDescription(),
                score);
        assertEquals(99, score.getScore());
        assertTrue(score.getReasons().containsKey("category"));
        assertTrue(score.getReasons().containsKey("description"));
        assertTrue(score.getReasons().containsKey("location"));
    }

    @Test
    public void missingOptionalTextDoesNotEarnPointsButAvailableFieldsAreNormalized() {
        LostFoundItem lost = item("Bóttle", "", "loc_a");
        LostFoundItem found = item("Bottle", "", "loc_b");
        lost.setDescription(null);
        found.setDescription(null);
        lost.setLostAt(1_000L);
        found.setFoundAt(1_000L);

        LostFoundMatcher.MatchScore score = LostFoundMatcher.score(lost, found);

        assertNotNull(score);
        assertEquals(81, score.getScore());
        assertFalse(score.getReasons().containsKey("description"));
    }

    @Test
    public void rejectsNoSharedTermsAndEventsOutsideFourteenDayWindow() {
        LostFoundItem lost = item("Wallet", "Black leather wallet", "loc_a");
        LostFoundItem unrelated = item("Umbrella", "Green rain umbrella", "loc_a");
        lost.setLostAt(1_000L);
        unrelated.setFoundAt(1_000L);
        assertNull(LostFoundMatcher.score(lost, unrelated));

        LostFoundItem found = item("Wallet", "Black leather wallet", "loc_a");
        found.setFoundAt(1_000L + LostFoundMatcher.MATCH_WINDOW_MS + 1);
        assertNull(LostFoundMatcher.score(lost, found));
    }

    @Test
    public void thresholdIsInclusiveAndBounded() {
        LostFoundItem lost = item("Blue wallet", "Leather wallet", "loc_a");
        LostFoundItem found = item("Blue wallet", "Leather wallet", "loc_a");
        lost.setLostAt(5_000L);
        found.setFoundAt(5_000L);
        LostFoundMatcher.MatchScore score = LostFoundMatcher.score(lost, found);

        assertNotNull(score);
        assertTrue(LostFoundMatcher.meetsThreshold(score, score.getScore()));
        assertFalse(LostFoundMatcher.meetsThreshold(score, score.getScore() + 1));
        assertFalse(LostFoundMatcher.meetsThreshold(score, 9));
    }

    private static LostFoundItem item(String name, String description, String location) {
        LostFoundItem item = new LostFoundItem();
        item.setName(name);
        item.setNameNormalized(name.toLowerCase(java.util.Locale.ROOT));
        item.setItemCategory("electronics");
        item.setDescription(description);
        item.setLocationId(location);
        return item;
    }
}
