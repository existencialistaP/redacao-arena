package com.redacaoarena.theme;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GeneroRepository extends JpaRepository<Genero, UUID> {
    List<Genero> findByModalidade(Modalidade modalidade);
}
