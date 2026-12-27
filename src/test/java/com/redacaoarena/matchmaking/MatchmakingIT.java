package com.redacaoarena.matchmaking;

import static org.assertj.core.api.Assertions.assertThat;

import com.redacaoarena.duel.DuelService;
import com.redacaoarena.duel.ModoPartida;
import com.redacaoarena.duel.Partida;
import com.redacaoarena.duel.ParticipanteRepository;
import com.redacaoarena.duel.StatusPartida;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorRepository;
import com.redacaoarena.rating.Elo;
import com.redacaoarena.rating.EloRepository;
import com.redacaoarena.theme.Modalidade;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class MatchmakingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static GenericContainer<?> redisContainer =
        new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redisContainer::getHost);
        registry.add("spring.data.redis.port", () -> redisContainer.getMappedPort(6379));
    }

    @Autowired
    MatchmakingService matchmaking;

    @Autowired
    DuelService duels;

    @Autowired
    JogadorRepository jogadores;

    @Autowired
    EloRepository elos;

    @Autowired
    ParticipanteRepository participantes;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void limparFilas() {
        for (Modalidade modalidade : Modalidade.values()) {
            redis.delete("fila:" + modalidade.name());
            redis.delete("fila:hb:" + modalidade.name());
            redis.delete("fila:meta:" + modalidade.name());
        }
    }

    @Test
    void doisJogadoresMesmoNivelPareiam() {
        Jogador a = criarJogador("a");
        Jogador b = criarJogador("b");

        assertThat(matchmaking.entrar(a, Modalidade.ENEM)).isNull();
        UUID partidaId = matchmaking.entrar(b, Modalidade.ENEM);

        assertThat(partidaId).isNotNull();
        assertThat(matchmaking.status(b.getId()).partidaId()).isEqualTo(partidaId);
        assertThat(matchmaking.status(a.getId()).partidaId()).isEqualTo(partidaId);

        Partida partida = duels.obter(partidaId);
        assertThat(partida.getStatus()).isEqualTo(StatusPartida.WRITING);
        assertThat(partida.getTema()).isNotNull();
        assertThat(partida.getDeadlineEscrita()).isNotNull();
        assertThat(partida.getModo()).isEqualTo(ModoPartida.MATCHMAKING);
        assertThat(partida.getModalidade()).isEqualTo(Modalidade.ENEM);
    }

    @Test
    void sairAntesDeParear() {
        Jogador a = criarJogador("a");
        Jogador b = criarJogador("b");

        assertThat(matchmaking.entrar(a, Modalidade.ENEM)).isNull();
        matchmaking.sair(a.getId(), Modalidade.ENEM);
        assertThat(matchmaking.status(a.getId()).naFila()).isFalse();

        assertThat(matchmaking.entrar(b, Modalidade.ENEM)).isNull();

        MatchmakingService.StatusFila statusB = matchmaking.status(b.getId());
        assertThat(statusB.naFila()).isTrue();
        assertThat(statusB.partidaId()).isNull();
    }

    @Test
    void heartbeatVelhoExpurgado() {
        Jogador a = criarJogador("a");
        Jogador b = criarJogador("b");

        assertThat(matchmaking.entrar(a, Modalidade.ENEM)).isNull();
        long velho = System.currentTimeMillis() - 120_000;
        redis.opsForZSet().add("fila:hb:ENEM", a.getId().toString(), velho);

        matchmaking.expurgarVelhas();

        MatchmakingService.StatusFila statusA = matchmaking.status(a.getId());
        assertThat(statusA.naFila()).isFalse();
        assertThat(statusA.partidaId()).isNull();

        assertThat(matchmaking.entrar(b, Modalidade.ENEM)).isNull();
        MatchmakingService.StatusFila statusB = matchmaking.status(b.getId());
        assertThat(statusB.naFila()).isTrue();
        assertThat(statusB.partidaId()).isNull();
    }

    @Test
    void concorrenciaLuaExatamenteUmaPartidaPorJogador() throws Exception {
        List<Jogador> lista = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            lista.add(criarJogador("c" + i));
        }

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch prontos = new CountDownLatch(10);
        CountDownLatch largada = new CountDownLatch(1);
        try {
            List<Future<UUID>> futures = new ArrayList<>();
            for (Jogador jogador : lista) {
                futures.add(pool.submit(() -> {
                    prontos.countDown();
                    largada.await(5, TimeUnit.SECONDS);
                    return matchmaking.entrar(jogador, Modalidade.ENEM);
                }));
            }
            assertThat(prontos.await(5, TimeUnit.SECONDS)).isTrue();
            largada.countDown();
            for (Future<UUID> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        String placeholders = lista.stream().map(j -> "?").collect(Collectors.joining(","));
        Object[] ids = lista.stream().map(Jogador::getId).toArray();
        Integer partidasDistintas = jdbc.queryForObject(
            "SELECT COUNT(DISTINCT p.partida_id) FROM participante p "
                + "JOIN partida pa ON pa.id = p.partida_id "
                + "WHERE pa.modo = 'MATCHMAKING' AND pa.status = 'WRITING' "
                + "AND p.jogador_id IN (" + placeholders + ")",
            Integer.class, ids);
        assertThat(partidasDistintas).isEqualTo(5);

        Set<UUID> partidasDasChaves = new HashSet<>();
        for (Jogador jogador : lista) {
            Integer participacoes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM participante p "
                    + "JOIN partida pa ON pa.id = p.partida_id "
                    + "WHERE pa.modo = 'MATCHMAKING' AND p.jogador_id = ?",
                Integer.class, jogador.getId());
            assertThat(participacoes).isEqualTo(1);

            String matchKey = redis.opsForValue().get("match:" + jogador.getId());
            assertThat(matchKey).isNotNull();
            UUID partidaId = UUID.fromString(matchKey);
            partidasDasChaves.add(partidaId);
            assertThat(participantes.findByPartidaIdAndJogadorId(partidaId, jogador.getId()))
                .isPresent();
        }
        assertThat(partidasDasChaves).hasSize(5);
    }

    @Test
    void janelaExpandeComEspera() {
        Jogador a = criarJogador("a");
        Jogador b = criarJogador("b");
        elos.save(new Elo(b.getId(), Modalidade.ENEM, 1600, 0));

        assertThat(matchmaking.entrar(a, Modalidade.ENEM)).isNull();
        assertThat(matchmaking.entrar(b, Modalidade.ENEM)).isNull();

        long agora = System.currentTimeMillis();
        redis.opsForHash().put("fila:meta:ENEM", b.getId().toString(),
            String.valueOf(agora - 400_000));
        redis.opsForZSet().add("fila:hb:ENEM", a.getId().toString(), agora);
        redis.opsForZSet().add("fila:hb:ENEM", b.getId().toString(), agora);

        UUID partidaId = matchmaking.tentarParear(b.getId(), Modalidade.ENEM);
        if (partidaId == null) {
            partidaId = matchmaking.status(b.getId()).partidaId();
        }
        assertThat(partidaId).isNotNull();
        Partida partida = duels.obter(partidaId);
        assertThat(partida.getStatus()).isEqualTo(StatusPartida.WRITING);
        assertThat(partida.getModo()).isEqualTo(ModoPartida.MATCHMAKING);
        assertThat(partida.getTema()).isNotNull();
    }

    private Jogador criarJogador(String prefixo) {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String nickname = prefixo + "-" + sufixo;
        return jogadores.save(new Jogador(
            nickname,
            nickname.toLowerCase(Locale.ROOT),
            UUID.randomUUID().toString()));
    }
}
