package com.koiller.backend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.koiller.backend.dto.LeaderboardEntry;
import com.koiller.backend.entity.Player;
import com.koiller.backend.repository.PlayerRepository;

import java.util.ArrayList;
import java.util.List;

@RestController
public class LeaderboardController {
    private final PlayerRepository playerRepository;

    public LeaderboardController(PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    @GetMapping("/api/leaderboard")
    public List<LeaderboardEntry> leaderboard() {
        List<Player> players = playerRepository.findTop10ByOrderByBestScoreDesc();

        List<LeaderboardEntry> entries = new ArrayList<>();

        for (Player p : players) {
            entries.add(new LeaderboardEntry(p.getUsername(), p.getBestScore()));
        }

        return entries;
    }
}
