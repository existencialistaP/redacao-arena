package com.redacaoarena.player;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JogadorRepository extends JpaRepository<Jogador, UUID> {
    Optional<Jogador> findByDeviceTokenHash(String deviceTokenHash);
    Optional<Jogador> findByNicknameLower(String nicknameLower);
    boolean existsByNicknameLower(String nicknameLower);
}
