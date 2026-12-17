package com.koiller.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        // No quotes, backslashes or control characters: the game reads and writes its JSON by hand
        @NotBlank @Size(min = 3, max = 20) @Pattern(regexp = "[^\"\\\\\\p{Cntrl}]*") String username,
        @NotBlank @Size(min = 6) String password) {}
