package com.redacaoarena.duel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorService;
import com.redacaoarena.theme.Modalidade;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@Import(ExpiracaoIT.TestConfig.class)
class ExpiracaoIT {

    static final Instant T0 = Instant.parse("2026-01-01T12:00:00Z");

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

    static class MutableClock extends Clock {
        private volatile Instant instante;

        MutableClock(Instant instante) {
            this.instante = instante;
        }

        void setInstant(Instant instante) {
            this.instante = instante;
        }

        void avancar(Duration duracao) {
            this.instante = this.instante.plus(duracao);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }

    static class HandlerStub implements ExpiracaoEscritaHandler {
        private final List<UUID> chamados = new CopyOnWriteArrayList<>();
        private volatile DuelService duels;
        private volatile boolean registrar = true;

        void apontarPara(DuelService duels) {
            this.duels = duels;
        }

        void reset() {
            chamados.clear();
            registrar = true;
        }

        void naoRegistrar() {
            registrar = false;
        }

        List<UUID> chamados() {
            return List.copyOf(chamados);
        }

        @Override
        public void aoExpirar(UUID partidaId, UUID jogadorId) {
            chamados.add(jogadorId);
            if (registrar) {
                duels.registrarSubmissao(partidaId, jogadorId);
            }
        }
    }

    static class ResultadoProviderStub implements ResultadoPartidaProvider {
        private final Map<UUID, List<ResultadoJogadorView>> porPartida = new ConcurrentHashMap<>();

        void registrar(UUID partidaId, List<ResultadoJogadorView> resultados) {
            porPartida.put(partidaId, resultados);
        }

        void limpar() {
            porPartida.clear();
        }

        @Override
        public List<ResultadoJogadorView> resultados(UUID partidaId) {
            return porPartida.getOrDefault(partidaId, List.of());
        }
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(T0);
        }

        @Bean
        @Primary
        HandlerStub expiracaoHandlerStub() {
            return new HandlerStub();
        }

        @Bean
        @Primary
        ResultadoProviderStub resultadoProviderStub() {
            return new ResultadoProviderStub();
        }
    }

    @Autowired
    MutableClock clock;

    @Autowired
    HandlerStub handler;

    @Autowired
    ResultadoProviderStub resultadoProvider;

    @Autowired
    DuelService duels;

    @Autowired
    JogadorService jogadores;

    @Autowired
    ParticipanteRepository participantes;

    @BeforeEach
    void preparar() {
        clock.setInstant(T0);
        handler.reset();
        handler.apontarPara(duels);
        resultadoProvider.limpar();
    }

    Jogador criarJogador(String prefixo) {
        String nickname = prefixo + UUID.randomUUID().toString().substring(0, 8);
        return jogadores.criar(nickname).jogador();
    }

    Partida dueloEmEscrita(Jogador a, Jogador b) {
        Partida partida = duels.criarSalaPrivada(a, Modalidade.ENEM);
        return duels.entrarSalaPrivada("  " + partida.getCodigoSala().toLowerCase() + " ", b);
    }

    @Test
    void expiracaoRegistraQuemNaoSubmeteuEMarcaCorrecting() {
        Jogador a = criarJogador("EA");
        Jogador b = criarJogador("EB");
        Partida partida = dueloEmEscrita(a, b);
        assertThat(partida.getStatus()).isEqualTo(StatusPartida.WRITING);
        assertThat(duels.obter(partida.getId()).getDeadlineEscrita())
            .isEqualTo(T0.plus(Duration.ofMinutes(30)));

        duels.registrarSubmissao(partida.getId(), a.getId());
        handler.reset();
        clock.avancar(Duration.ofMinutes(31));

        duels.expirarVencidas();

        assertThat(handler.chamados()).contains(b.getId()).doesNotContain(a.getId());
        assertThat(duels.obter(partida.getId()).getStatus()).isEqualTo(StatusPartida.CORRECTING);
        assertThat(participantes.findByPartidaId(partida.getId()))
            .allSatisfy(p -> assertThat(p.getStatus()).isEqualTo(StatusParticipante.SUBMETIDO));
    }

    @Test
    void expiracaoRegistraAmbosQuandoNinguemSubmeteu() {
        Jogador a = criarJogador("FA");
        Jogador b = criarJogador("FB");
        Partida partida = dueloEmEscrita(a, b);
        handler.reset();
        clock.avancar(Duration.ofMinutes(31));

        duels.expirarVencidas();

        assertThat(handler.chamados()).contains(a.getId(), b.getId());
        assertThat(duels.obter(partida.getId()).getStatus()).isEqualTo(StatusPartida.CORRECTING);
        assertThat(participantes.findByPartidaId(partida.getId()))
            .allSatisfy(p -> assertThat(p.getStatus()).isEqualTo(StatusParticipante.SUBMETIDO));
    }

    @Test
    void rascunhoAposPrazoRetorna409PrazoEncerrado() {
        Jogador a = criarJogador("RA");
        Jogador b = criarJogador("RB");
        Partida partida = dueloEmEscrita(a, b);
        // Se o scheduler chamar o handler durante a janela, a partida permanece WRITING.
        handler.naoRegistrar();

        clock.setInstant(T0.plus(Duration.ofMinutes(30)).plusSeconds(2).plusMillis(1));
        ApiException erro = catchThrowableOfType(
            () -> duels.salvarRascunho(partida.getId(), a.getId(), "texto atrasado"),
            ApiException.class);
        assertThat(erro).isNotNull();
        assertThat(erro.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(erro.getCodigo()).isEqualTo("PRAZO_ENCERRADO");
        assertThat(participantes.findByPartidaIdAndJogadorId(partida.getId(), a.getId())
            .orElseThrow().getRascunhoTexto()).isNull();

        // Dentro da tolerância de 2s o rascunho ainda é aceito.
        clock.setInstant(T0.plus(Duration.ofMinutes(30)).plusSeconds(1));
        Participante salvo = duels.salvarRascunho(partida.getId(), a.getId(), "texto no prazo\nlinha 2");
        assertThat(salvo.getRascunhoTexto()).contains("linha 2");
        assertThat(salvo.getStatus()).isEqualTo(StatusParticipante.RASCUNHO_SALVO);
    }

    @Test
    void abandonoDuranteEscritaCancelaSemCancelarQuemJaSubmeteu() {
        Jogador a = criarJogador("XA");
        Jogador b = criarJogador("XB");
        Partida partida = dueloEmEscrita(a, b);

        Partida abandonada = duels.abandonar(partida.getId(), a.getId());
        assertThat(abandonada.getStatus()).isEqualTo(StatusPartida.CANCELLED);
        assertThat(abandonada.getFinalizadaEm()).isNotNull();
        assertThat(duels.obter(partida.getId()).getStatus()).isEqualTo(StatusPartida.CANCELLED);

        Jogador c = criarJogador("XC");
        Jogador d = criarJogador("XD");
        Partida partida2 = dueloEmEscrita(c, d);
        duels.registrarSubmissao(partida2.getId(), d.getId());
        Partida intacta = duels.abandonar(partida2.getId(), d.getId());
        assertThat(intacta.getStatus()).isEqualTo(StatusPartida.WRITING);
        assertThat(intacta.getFinalizadaEm()).isNull();
    }

    @Test
    void maquinaDeEstadosCorrecaoFinalizacaoEErro() {
        Jogador a = criarJogador("MA");
        Jogador b = criarJogador("MB");
        Partida partida = dueloEmEscrita(a, b);

        ApiException cedo = catchThrowableOfType(
            () -> duels.finalizar(partida.getId(), a.getId()), ApiException.class);
        assertThat(cedo).isNotNull();
        assertThat(cedo.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(cedo.getCodigo()).isEqualTo("ESTADO_INVALIDO");

        duels.registrarSubmissao(partida.getId(), a.getId());
        Partida corrigindo = duels.registrarSubmissao(partida.getId(), b.getId());
        assertThat(corrigindo.getStatus()).isEqualTo(StatusPartida.CORRECTING);

        duels.marcarCorrigido(partida.getId(), a.getId());
        duels.marcarFalhaCorrecao(partida.getId(), b.getId());
        assertThat(participantes.findByPartidaIdAndJogadorId(partida.getId(), a.getId())
            .orElseThrow().getStatus()).isEqualTo(StatusParticipante.CORRIGIDO);
        assertThat(participantes.findByPartidaIdAndJogadorId(partida.getId(), b.getId())
            .orElseThrow().getStatus()).isEqualTo(StatusParticipante.FALHA_DE_CORRECAO);

        Partida finalizada = duels.finalizar(partida.getId(), a.getId());
        assertThat(finalizada.getStatus()).isEqualTo(StatusPartida.FINISHED);
        assertThat(finalizada.getFinalizadaEm()).isNotNull();
        assertThat(finalizada.getVencedor()).isNotNull();
        assertThat(finalizada.getVencedor().getId()).isEqualTo(a.getId());
        assertThat(finalizada.isValeElo()).isTrue();

        Partida novamente = duels.finalizar(partida.getId(), b.getId());
        assertThat(novamente.getStatus()).isEqualTo(StatusPartida.FINISHED);
        assertThat(novamente.getFinalizadaEm()).isNotNull();
        assertThat(duels.marcarErro(partida.getId()).getStatus()).isEqualTo(StatusPartida.FINISHED);
    }

    @Test
    void marcarErroEmCorrecaoNaoMexeEmPartidaTerminal() {
        Jogador a = criarJogador("NA");
        Jogador b = criarJogador("NB");
        Partida partida = dueloEmEscrita(a, b);
        duels.registrarSubmissao(partida.getId(), a.getId());
        duels.registrarSubmissao(partida.getId(), b.getId());

        Partida erro = duels.marcarErro(partida.getId());
        assertThat(erro.getStatus()).isEqualTo(StatusPartida.ERROR);
        assertThat(erro.getFinalizadaEm()).isNotNull();
        assertThat(duels.marcarErro(partida.getId()).getStatus()).isEqualTo(StatusPartida.ERROR);
    }

    @Test
    void snapshotNaoVazaTextoAlheioAntesDoFimEMostraResultadosNoFim() {
        Jogador a = criarJogador("SA");
        Jogador b = criarJogador("SB");
        Partida partida = dueloEmEscrita(a, b);
        duels.salvarRascunho(partida.getId(), a.getId(), "meu segredo");
        duels.salvarRascunho(partida.getId(), b.getId(), "segredo do outro");

        DuelService.SnapshotPartida snapB = duels.snapshot(partida.getId(), b);
        assertThat(snapB.status()).isEqualTo("WRITING");
        assertThat(snapB.resultados()).isEmpty();
        assertThat(snapB.participantes()).hasSize(2);
        for (DuelService.ParticipanteView view : snapB.participantes()) {
            if (view.jogadorId().equals(b.getId())) {
                assertThat(view.meuRascunho()).isEqualTo("segredo do outro");
                assertThat(view.souEu()).isTrue();
            } else {
                assertThat(view.meuRascunho()).isNull();
                assertThat(view.souEu()).isFalse();
            }
        }

        duels.registrarSubmissao(partida.getId(), a.getId());
        duels.registrarSubmissao(partida.getId(), b.getId());
        DuelService.SnapshotPartida corrigindo = duels.snapshot(partida.getId(), a);
        assertThat(corrigindo.status()).isEqualTo("CORRECTING");
        assertThat(corrigindo.resultados()).isEmpty();

        duels.finalizar(partida.getId(), a.getId());
        ResultadoJogadorView resultadoA = new ResultadoJogadorView(
            a.getId(), "texto final", 1, 900, 1000, 90, false, List.of(),
            "simulado", "simulado-local", 0.9, "diag",
            List.of("ponto forte"), List.of(), List.of(), List.of());
        resultadoProvider.registrar(partida.getId(), List.of(resultadoA));

        DuelService.SnapshotPartida fim = duels.snapshot(partida.getId(), b);
        assertThat(fim.status()).isEqualTo("FINISHED");
        assertThat(fim.vencedorId()).isEqualTo(a.getId());
        assertThat(fim.finalizadaEm()).isNotNull();
        assertThat(fim.resultados()).hasSize(1);
        assertThat(fim.resultados().get(0).texto()).isEqualTo("texto final");
        for (DuelService.ParticipanteView view : fim.participantes()) {
            if (view.jogadorId().equals(b.getId())) {
                assertThat(view.meuRascunho()).isEqualTo("segredo do outro");
            } else {
                assertThat(view.meuRascunho()).isNull();
            }
        }
    }
}
