package com.koiller.backend.dto;

import jakarta.validation.constraints.Min;

public record RunRequest(@Min(0) int score, @Min(0) int waveReached, @Min(0) int durationSeconds) {}
