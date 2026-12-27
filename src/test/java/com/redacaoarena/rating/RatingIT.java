package com.redacaoarena.rating;

import static org.assertj.core.api.Assertions.assertThat;

import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorRepository;
import com.redacaoarena.theme.Modalidade;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class RatingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void props(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    JogadorRepository jogadores;

    @Autowired
    EloRepository elos;

    @Autowired
    RatingCriterioRepository criterios;

    @Autowired
    EloHistoricoRepository historico;

    @Autowired
    RatingService rating;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void vitoriaAtualizaEloCriteriaGuardaHistoricoEIdempotencia() {
        Jogador a = criarJogador("ana");
        Jogador b = criarJogador("bia");
        UUID partidaId = criarPartida();

        Map<String, Double> critA = Map.of(
            "C1", 0.8, "C2", 0.8, "C3", 0.8, "C4", 0.2, "C5", 0.8);
        Map<String, Double> critB = Map.of(
            "C1", 0.4, "C2", 0.4, "C3", 0.4, "C4", 0.6, "C5", 0.4);
        RatingService.Aplicacao aplicacao = new RatingService.Aplicacao(
            partidaId, Modalidade.ENEM,
            a.getId(), 0.8, critA,
            b.getId(), 0.4, critB);

        rating.aplicar(aplicacao);

        Elo eloA = elos.findByJogadorIdAndModalidade(a.getId(), Modalidade.ENEM).orElseThrow();
        Elo eloB = elos.findByJogadorIdAndModalidade(b.getId(), Modalidade.ENEM).orElseThrow();
        assertThat(eloA.getRating()).isGreaterThan(RatingService.RATING_INICIAL);
        assertThat(eloB.getRating()).isLessThan(RatingService.RATING_INICIAL);
        assertThat(eloA.getPartidas()).isEqualTo(1);
        assertThat(eloB.getPartidas()).isEqualTo(1);

        List<RatingCriterio> critApos = criterios
            .findByJogadorIdAndModalidade(a.getId(), Modalidade.ENEM);
        assertThat(critApos).extracting(RatingCriterio::getCriterioId)
            .containsExactlyInAnyOrder("C1", "C2", "C3", "C4", "C5");
        double ratingC4 = critApos.stream()
            .filter(c -> c.getCriterioId().equals("C4")).findFirst().orElseThrow().getRating();
        double ratingC3 = critApos.stream()
            .filter(c -> c.getCriterioId().equals("C3")).findFirst().orElseThrow().getRating();
        assertThat(ratingC4).isLessThan(RatingService.RATING_INICIAL);
        assertThat(ratingC3).isGreaterThan(RatingService.RATING_INICIAL);

        assertThat(historico.count()).isEqualTo(12);
        assertThat(historico.findByJogadorIdOrderByCriadoEmDesc(a.getId())).hasSize(6);
        assertThat(historico.findByJogadorIdOrderByCriadoEmDesc(b.getId())).hasSize(6);

        RatingService.RatingInfo infoA = rating.ratingGlobal(a.getId(), Modalidade.ENEM);
        assertThat(infoA.partidas()).isEqualTo(1);
        assertThat(infoA.provisorio()).isTrue();
        RatingService.RatingJogadorView viewA = rating.meuRating(a.getId(), Modalidade.ENEM);
        assertThat(viewA.provisorio()).isTrue();
        assertThat(viewA.porCriterio()).hasSize(5)
            .allMatch(c -> c.partidas() == 1 && c.provisorio());

        double eloAntesA = eloA.getRating();
        int partidasAntesA = eloA.getPartidas();
        Map<String, Double> critAntes = critApos.stream()
            .collect(Collectors.toMap(RatingCriterio::getCriterioId, RatingCriterio::getRating));

        rating.aplicar(aplicacao);

        assertThat(historico.count()).isEqualTo(12);
        Elo eloDepoisA = elos.findByJogadorIdAndModalidade(a.getId(), Modalidade.ENEM).orElseThrow();
        assertThat(eloDepoisA.getRating()).isEqualTo(eloAntesA);
        assertThat(eloDepoisA.getPartidas()).isEqualTo(partidasAntesA);
        List<RatingCriterio> critDepois = criterios
            .findByJogadorIdAndModalidade(a.getId(), Modalidade.ENEM);
        assertThat(critDepois).allSatisfy(c ->
            assertThat(c.getRating()).isEqualTo(critAntes.get(c.getCriterioId())));
    }

    @Test
    void empateComPercentuaisIguaisFazFavoritoPerderPontos() {
        Jogador favorito = criarJogador("carla");
        Jogador azarao = criarJogador("davi");

        Map<String, Double> critFavorito = Map.of(
            "C1", 0.8, "C2", 0.8, "C3", 0.8, "C4", 0.8, "C5", 0.8);
        Map<String, Double> critAzarao = Map.of(
            "C1", 0.4, "C2", 0.4, "C3", 0.4, "C4", 0.4, "C5", 0.4);
        rating.aplicar(new RatingService.Aplicacao(
            criarPartida(), Modalidade.ENEM,
            favorito.getId(), 0.8, critFavorito,
            azarao.getId(), 0.4, critAzarao));

        RatingService.RatingInfo antesFavorito =
            rating.ratingGlobal(favorito.getId(), Modalidade.ENEM);
        RatingService.RatingInfo antesAzarao =
            rating.ratingGlobal(azarao.getId(), Modalidade.ENEM);
        assertThat(antesFavorito.rating()).isGreaterThan(antesAzarao.rating());

        Map<String, Double> critEmpate = Map.of(
            "C1", 0.5, "C2", 0.5, "C3", 0.5, "C4", 0.5, "C5", 0.5);
        rating.aplicar(new RatingService.Aplicacao(
            criarPartida(), Modalidade.ENEM,
            favorito.getId(), 0.5, critEmpate,
            azarao.getId(), 0.5, critEmpate));

        RatingService.RatingInfo depoisFavorito =
            rating.ratingGlobal(favorito.getId(), Modalidade.ENEM);
        RatingService.RatingInfo depoisAzarao =
            rating.ratingGlobal(azarao.getId(), Modalidade.ENEM);
        assertThat(depoisFavorito.rating()).isLessThan(antesFavorito.rating());
        assertThat(depoisAzarao.rating()).isGreaterThan(antesAzarao.rating());
    }

    private Jogador criarJogador(String prefixo) {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String nickname = prefixo + sufixo;
        return jogadores.save(new Jogador(
            nickname,
            nickname.toLowerCase(Locale.ROOT),
            UUID.randomUUID().toString()));
    }

    private UUID criarPartida() {
        UUID id = UUID.randomUUID();
        jdbc.update(
            "INSERT INTO partida (id,modalidade,modo,status) VALUES (?,?, 'PRIVADA','FINISHED')",
            id, Modalidade.ENEM.name());
        return id;
    }
}
