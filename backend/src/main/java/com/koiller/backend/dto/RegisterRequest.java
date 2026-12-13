package com.koiller.backend.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(@NotBlank @Size(min = 3, max = 20) String username,
 @NotBlank @Size(min = 6) String password) {}
