package com.koiller.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "runs")
public class Run {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "player_id")
    private Player player;
    private int score;
    private int waveReached;
    private int durationSeconds;
    private Instant playedAt;

    public Long getId() { return id; }
    public Player getPlayer() { return player; }
    public int getScore() { return score; }
    public int getWaveReached() { return waveReached; }
    public int getDurationSeconds() { return durationSeconds; }
    public Instant getPlayedAt() { return playedAt; }

    protected Run() {} // for JPA

    public Run(Player player, int score, int waveReached, int durationSeconds) {
        this.player = player;
        this.score = score;
        this.waveReached = waveReached;
        this.durationSeconds = durationSeconds;

        this.playedAt = Instant.now();
    }
}
