package com.koiller.backend.service;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.koiller.backend.dto.AuthResponse;
import com.koiller.backend.dto.LoginRequest;
import com.koiller.backend.dto.RegisterRequest;
import com.koiller.backend.entity.Player;
import com.koiller.backend.repository.PlayerRepository;


import jakarta.transaction.Transactional;

/** Accounts: creates them, checks passwords and hands out the login tokens. */
@Service
public class AuthService {
    private final PlayerRepository playerRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(PlayerRepository playerRepository, PasswordEncoder passwordEncoder) {
        this.playerRepository = playerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Creates an account and logs it in. */
    public AuthResponse register(RegisterRequest req) {
        if (playerRepository.findByUsername(req.username()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username taken");
        }
        Player p = new Player(req.username(), hash(req.password()));
        p.setAuthToken(newToken());
        try {
            playerRepository.save(p);
        } catch (DataIntegrityViolationException e) {
            // Someone took the name after the check above: the database's unique rule caught it
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username taken");
        }
        return new AuthResponse(p.getAuthToken(), p.getUsername());
    }

    /** Checks the password and gives the player a new token. The old one stops working. */
    @Transactional
    public AuthResponse login(LoginRequest req) {
        Player p = playerRepository.findByUsername(req.username()).orElseThrow(AuthService::badLogin);
        if (!passwordEncoder.matches(req.password(), p.getPasswordHash())) { throw badLogin(); }

        p.setAuthToken(newToken());
        playerRepository.save(p);
        return new AuthResponse(p.getAuthToken(), p.getUsername());
    }

    private String hash(String password) {
        try {
            return passwordEncoder.encode(password);
        } catch (IllegalArgumentException e) { // BCrypt takes 72 bytes at most
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long");
        }
    }

    private static String newToken() { return UUID.randomUUID().toString(); }

    /** The same answer for a wrong name and a wrong password, so it doesn't say which of the two was wrong. */
    private static ResponseStatusException badLogin() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad username or password");
    }
}
