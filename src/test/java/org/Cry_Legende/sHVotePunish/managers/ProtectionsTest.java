package org.Cry_Legende.sHVotePunish.managers;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ProtectionsTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long NOW = 100 * HOUR;

    private static Deque<Long> faits(long... instants) {
        Deque<Long> d = new ArrayDeque<>();
        for (long t : instants) d.addLast(t);
        return d;
    }

    @Test
    void nothingDoneYetIsAllowed() {
        assertNull(Protections.refusDelais(faits(), NOW, 10 * MINUTE, 3));
    }

    @Test
    void tooSoonAfterTheLastLaunch() {
        assertEquals("refus_delai_lancement", Protections.refusDelais(faits(NOW - 5 * MINUTE), NOW, 10 * MINUTE, 3));
        assertNull(Protections.refusDelais(faits(NOW - 11 * MINUTE), NOW, 10 * MINUTE, 3));
    }

    @Test
    void dailyCapCountsLastTwentyFourHoursOnly() {
        Deque<Long> three = faits(NOW - 20 * HOUR, NOW - 15 * HOUR, NOW - 12 * HOUR);
        assertEquals("refus_limite_jour", Protections.refusDelais(three, NOW, 10 * MINUTE, 3));
        // le plus ancien passe sous le jour écoulé : il est retiré, la place revient
        Deque<Long> expired = faits(NOW - 25 * HOUR, NOW - 15 * HOUR, NOW - 12 * HOUR);
        assertNull(Protections.refusDelais(expired, NOW, 10 * MINUTE, 3));
        assertEquals(2, expired.size());
    }

    @Test
    void zeroCapMeansNoLimit() {
        Deque<Long> many = faits(NOW - 5 * HOUR, NOW - 4 * HOUR, NOW - 3 * HOUR, NOW - 2 * HOUR, NOW - HOUR);
        assertNull(Protections.refusDelais(many, NOW, 10 * MINUTE, 0));
    }

    @Test
    void delayIsCheckedBeforeTheCap() {
        Deque<Long> full = faits(NOW - 3 * HOUR, NOW - 2 * HOUR, NOW - MINUTE);
        assertEquals("refus_delai_lancement", Protections.refusDelais(full, NOW, 10 * MINUTE, 3));
    }
}
