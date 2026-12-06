package org.Cry_Legende.sHVotePunish.managers;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActiveVoteTest {

    private static VoteManager.ActiveVote vote(int required) {
        return new VoteManager.ActiveVote(UUID.randomUUID(), "Initiateur", UUID.randomUUID(), "Cible", required);
    }

    @Test
    void initiatorCountsAsFirstVoter() {
        VoteManager.ActiveVote vote = vote(3);
        assertEquals(1, vote.getCurrentVotes());
        assertTrue(vote.hasVoted(vote.getInitiatorUUID()));
        assertFalse(vote.isSuccessful());
    }

    @Test
    void sameVoterIsCountedOnce() {
        VoteManager.ActiveVote vote = vote(3);
        UUID voter = UUID.randomUUID();
        assertTrue(vote.addVoter(voter, "A"));
        assertFalse(vote.addVoter(voter, "A"));
        assertEquals(2, vote.getCurrentVotes());
    }

    @Test
    void successIsReachedAtTheRequiredCount() {
        VoteManager.ActiveVote vote = vote(3);
        vote.addVoter(UUID.randomUUID(), "A");
        assertFalse(vote.isSuccessful());
        vote.addVoter(UUID.randomUUID(), "B");
        assertTrue(vote.isSuccessful());
    }

    /** Des votes au même instant : chaque votant n'est compté qu'une fois, et un seul appel voit « nouveau » par votant. */
    @Test
    void concurrentVotesAreNeitherLostNorCountedTwice() throws Exception {
        VoteManager.ActiveVote vote = vote(1_000);
        int voters = 200;
        UUID[] ids = new UUID[voters];
        for (int i = 0; i < voters; i++) ids[i] = UUID.randomUUID();
        AtomicInteger firstTimes = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch go = new CountDownLatch(1);
        for (int thread = 0; thread < 8; thread++) {
            pool.execute(() -> {
                try {
                    go.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (UUID id : ids) {
                    if (vote.addVoter(id, "joueur")) firstTimes.incrementAndGet();
                }
            });
        }
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(voters, firstTimes.get());
        assertEquals(voters + 1, vote.getCurrentVotes());
    }

    @Test
    void mirrorVotersFollowTheOwnerWithoutBeingEmptyInBetween() {
        VoteManager.ActiveVote copy = vote(3);
        UUID kept = UUID.randomUUID();
        UUID gone = UUID.randomUUID();
        copy.addVoter(gone, "Parti");
        Map<UUID, String> fresh = new LinkedHashMap<>();
        fresh.put(kept, "Reste");
        fresh.put(copy.getInitiatorUUID(), "Initiateur");
        copy.replaceVoters(fresh);
        assertTrue(copy.hasVoted(kept));
        assertFalse(copy.hasVoted(gone));
        assertEquals("Reste", copy.nameOf(kept));
        assertEquals(2, copy.getCurrentVotes());
    }

    @Test
    void oneVotePerAddress() {
        VoteManager.ActiveVote vote = vote(3);
        assertTrue(vote.ajouterIp("203.0.113.7"));
        assertFalse(vote.ajouterIp("203.0.113.7"));
        assertTrue(vote.ajouterIp("203.0.113.8"));
    }

    @Test
    void viewersAreAddedAndRemoved() {
        VoteManager.ActiveVote vote = vote(3);
        UUID viewer = UUID.randomUUID();
        vote.addViewer(viewer);
        assertTrue(vote.getViewers().contains(viewer));
        vote.removeViewer(viewer);
        assertFalse(vote.getViewers().contains(viewer));
    }
}
