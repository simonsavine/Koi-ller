package com.koiller.backend.service;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.koiller.backend.dto.AuthResponse;
import com.koiller.backend.dto.LoginRequest;
import com.koiller.backend.dto.RegisterRequest;
import com.koiller.backend.entity.Player;
import com.koiller.backend.repository.PlayerRepository;


@Service
public class AuthService {
    private final PlayerRepository playerRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService (PlayerRepository playerRepository, PasswordEncoder passwordEncoder) {
        this.playerRepository = playerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public AuthResponse register(RegisterRequest req) {

        if (playerRepository.findByUsername(req.username()).isPresent()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Username taken");
            }
        Player p = new Player(req.username(), passwordEncoder.encode(req.password()));
        String token = UUID.randomUUID().toString();
        p.setAuthToken(token);

        playerRepository.save(p);
        
        return new AuthResponse(token, p.getUsername());
    }

    public AuthResponse login(LoginRequest req) {
        Player p = playerRepository.findByUsername(req.username()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad username or password"));

        if (!passwordEncoder.matches(req.password(), p.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad username or password"); }

        String token = UUID.randomUUID().toString();
        p.setAuthToken(token);

        playerRepository.save(p);

        return new AuthResponse(token, p.getUsername());
    }

    
}
