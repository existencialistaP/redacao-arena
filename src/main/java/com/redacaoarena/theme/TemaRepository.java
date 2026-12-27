package com.redacaoarena.theme;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TemaRepository extends JpaRepository<Tema, UUID> {
    List<Tema> findByModalidade(Modalidade modalidade);
    List<Tema> findByGenero(Genero genero);
}
