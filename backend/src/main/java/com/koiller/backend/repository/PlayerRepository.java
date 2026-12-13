package com.koiller.backend.repository;

import java.util.List;
import com.koiller.backend.entity.Player;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<Player, Long>{
    Optional<Player> findByUsername(String username);
    Optional<Player> findByAuthToken(String authToken);
    List<Player> findTop10ByOrderByBestScoreDesc();
}
