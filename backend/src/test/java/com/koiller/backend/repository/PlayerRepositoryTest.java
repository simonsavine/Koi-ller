package com.koiller.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;

import com.koiller.backend.entity.Player;

/**
 * Tests the repository queries against the real koiller database (Postgres must be running).
 * Each test runs in a transaction that is rolled back afterwards, so nothing is left behind.
 * Test players get scores far above any real ones, so existing rows cannot change the results.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = Replace.NONE)
class PlayerRepositoryTest {

    private static final int BASE = 1_000_000_000;

    @Autowired
    private PlayerRepository playerRepository;

    private Player savePlayer(String name, int bestScore) {
        Player p = new Player(name, "not-a-real-hash");
        p.setBestScore(bestScore);
        return playerRepository.save(p);
    }

    @Test
    void top10ReturnsTheTenHighestScoresHighestFirst() {
        for (int i = 1; i <= 12; i++) {
            savePlayer("repo_test_" + i, BASE + i * 10);
        }

        List<Player> top = playerRepository.findTop10ByOrderByBestScoreDesc();

        assertEquals(10, top.size());
        assertEquals("repo_test_12", top.get(0).getUsername());
        assertEquals("repo_test_3", top.get(9).getUsername());
        for (int i = 1; i < top.size(); i++) {
            assertTrue(top.get(i - 1).getBestScore() >= top.get(i).getBestScore(),
                    "leaderboard must be sorted highest first");
        }
        List<String> names = top.stream().map(Player::getUsername).toList();
        assertFalse(names.contains("repo_test_1"), "11th and 12th place must be left out");
        assertFalse(names.contains("repo_test_2"), "11th and 12th place must be left out");
    }

    @Test
    void findByUsernameAndByAuthToken() {
        Player saved = savePlayer("repo_test_lookup", 0);
        saved.setAuthToken("repo-test-token");
        playerRepository.save(saved);

        assertTrue(playerRepository.findByUsername("repo_test_lookup").isPresent());
        assertTrue(playerRepository.findByUsername("repo_test_nobody").isEmpty());
        assertEquals("repo_test_lookup",
                playerRepository.findByAuthToken("repo-test-token").orElseThrow().getUsername());
        assertTrue(playerRepository.findByAuthToken("no-such-token").isEmpty());
    }
}
