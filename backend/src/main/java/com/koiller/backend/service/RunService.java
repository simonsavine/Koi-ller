package com.koiller.backend.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.koiller.backend.dto.RunRequest;
import com.koiller.backend.entity.Player;
import com.koiller.backend.entity.Run;
import com.koiller.backend.repository.PlayerRepository;
import com.koiller.backend.repository.RunRepository;

import jakarta.transaction.Transactional;

/** Saves finished runs. */
@Service
public class RunService {
    private final PlayerRepository playerRepository;
    private final RunRepository runRepository;

    public RunService(PlayerRepository playerRepository, RunRepository runRepository) {
        this.playerRepository = playerRepository;
        this.runRepository = runRepository;
    }

    /** Saves the run and, if it beats it, the player's best score: both or neither. */
    @Transactional
    public void submitRun(String token, RunRequest req) {
        Player p = playerRepository.findByAuthToken(token).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid token"));
        Run r = new Run(p, req.score(), req.waveReached(), req.durationSeconds());
        runRepository.save(r);

        if (req.score() > p.getBestScore()) {
            p.setBestScore(req.score());
            playerRepository.save(p);
        }
    }
}
