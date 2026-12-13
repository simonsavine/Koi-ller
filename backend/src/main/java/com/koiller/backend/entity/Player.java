package com.koiller.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "players")
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private String username;
    @Column(nullable = false)
    private String passwordHash;
    @Column(nullable = true)
    private String authToken;
    private int bestScore;
    private Instant createdAt;

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getAuthToken() { return authToken; }
    public int getBestScore() { return bestScore; }
    public Instant getCreatedAt() { return createdAt; }

    public void setAuthToken(String authToken) { this.authToken = authToken; }
    public void setBestScore(int bestScore) { this.bestScore = bestScore; }

    protected Player(){}

    public Player(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;

        this.createdAt = Instant.now();
        this.bestScore = 0;
    }
}

