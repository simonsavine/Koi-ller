package com.koiller.backend.repository;

import java.util.List;
import com.koiller.backend.entity.Run;
import com.koiller.backend.entity.Player;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunRepository extends JpaRepository<Run, Long> {
    List<Run> findByPlayerOrderByPlayedAtDesc(Player player);
}
