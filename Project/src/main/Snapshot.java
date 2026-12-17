package main;

/** What an enemy needs to know to decide: a copy that can't change, so a pool thread can read it safely. */
public record Snapshot(double enemyX, double enemyY, double speed, double playerX, double playerY) {}
