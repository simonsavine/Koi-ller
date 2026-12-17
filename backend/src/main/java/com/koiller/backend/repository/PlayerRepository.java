package com.koiller.backend.repository;

import com.koiller.backend.entity.Player;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface PlayerRepository extends JpaRepository<Player, Long> {
    Optional<Player> findByUsername(String username);

    // Locks the player's row until the transaction ends: two runs saved at once take turns,
    // so a lower score can't overwrite a better one
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Player> findByAuthToken(String authToken);

    List<Player> findTop10ByOrderByBestScoreDesc();
}
