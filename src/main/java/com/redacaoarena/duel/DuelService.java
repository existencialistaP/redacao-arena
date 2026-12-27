package com.redacaoarena.duel;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorRepository;
import com.redacaoarena.theme.Modalidade;
import com.redacaoarena.theme.Tema;
import com.redacaoarena.theme.TemaService;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DuelService {

    private static final Logger log = LoggerFactory.getLogger(DuelService.class);
    private static final String ALFABETO_SALA = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public record TemaView(
        UUID id,
        String titulo,
        String enunciado,
        String textosApoio,
        String generoNome) {}

    public record ParticipanteView(
        UUID jogadorId,
        String nickname,
        int slot,
        String status,
        boolean souEu,
        String meuRascunho) {}

    public record SnapshotPartida(
        UUID id,
        String modalidade,
        String modo,
        String status,
        String codigoSala,
        Instant deadlineEscrita,
        Instant criadaEm,
        Instant iniciadaEm,
        Instant finalizadaEm,
        UUID vencedorId,
        boolean valeElo,
        boolean suspeita,
        TemaView tema,
        List<ParticipanteView> participantes,
        List<ResultadoJogadorView> resultados) {}

    private final TemaService temas;
    private final PartidaRepository partidas;
    private final ParticipanteRepository participantes;
    private final JogadorRepository jogadores;
    private final DuelEventService eventos;
    private final Clock clock;
    private final ObjectProvider<ExpiracaoEscritaHandler> expiracaoHandlers;
    private final ObjectProvider<ResultadoPartidaProvider> resultadosProvider;
    private final Duration duracaoEnem;
    private final Duration duracaoDefault;
    private final Duration gracaSubmissao;
    private final int comprimentoCodigoSala;

    public DuelService(
        TemaService temas,
        PartidaRepository partidas,
        ParticipanteRepository participantes,
        JogadorRepository jogadores,
        DuelEventService eventos,
        Clock clock,
        ObjectProvider<ExpiracaoEscritaHandler> expiracaoHandlers,
        ObjectProvider<ResultadoPartidaProvider> resultadosProvider,
        @Value("${redacao.duel.writing-duration-enem:30m}") Duration duracaoEnem,
        @Value("${redacao.duel.writing-duration-default:30m}") Duration duracaoDefault,
        @Value("${redacao.duel.submit-grace:2s}") Duration gracaSubmissao,
        @Value("${redacao.duel.room-code-length:6}") int comprimentoCodigoSala) {
        this.temas = temas;
        this.partidas = partidas;
        this.participantes = participantes;
        this.jogadores = jogadores;
        this.eventos = eventos;
        this.clock = clock;
        this.expiracaoHandlers = expiracaoHandlers;
        this.resultadosProvider = resultadosProvider;
        this.duracaoEnem = duracaoEnem;
        this.duracaoDefault = duracaoDefault;
        this.gracaSubmissao = gracaSubmissao;
        this.comprimentoCodigoSala = comprimentoCodigoSala;
    }

    @Transactional
    public Partida criarSalaPrivada(Jogador criador, Modalidade modalidade) {
        Instant agora = clock.instant();
        Partida partida = new Partida(modalidade, ModoPartida.PRIVADA, gerarCodigoUnico(), agora);
        partida.setStatus(StatusPartida.WAITING_OPPONENT);
        partida.setValeElo(true);
        partida.setSuspeita(false);
        partida = partidas.save(partida);
        participantes.save(new Participante(partida, criador, 0, StatusParticipante.ESCREVENDO));
        return partida;
    }

    @Transactional
    public Partida entrarSalaPrivada(String codigo, Jogador jogador) {
        String normalizado = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        Partida partida = partidas.findByCodigoSala(normalizado)
            .orElseThrow(() -> ApiException.naoEncontrado("SALA_NAO_ENCONTRADA", "Sala não encontrada"));
        Optional<Participante> existente =
            participantes.findByPartidaIdAndJogadorId(partida.getId(), jogador.getId());
        if (existente.isPresent()) {
            return partida;
        }
        List<Participante> atuais = participantes.findByPartidaId(partida.getId());
        if (atuais.size() >= 2) {
            throw ApiException.conflito("SALA_CHEIA", "Sala já está cheia");
        }
        if (partida.getStatus() != StatusPartida.WAITING_OPPONENT) {
            throw ApiException.conflito("ESTADO_INVALIDO", "Partida não está aguardando oponente");
        }
        int proximoSlot = atuais.stream().mapToInt(Participante::getSlot).max().orElse(-1) + 1;
        participantes.save(new Participante(partida, jogador, proximoSlot, StatusParticipante.ESCREVENDO));
        iniciarEscrita(partida);
        return partida;
    }

    @Transactional
    public Partida criarPartidaPareada(Jogador a, Jogador b, Modalidade modalidade) {
        Instant agora = clock.instant();
        Partida partida = new Partida(modalidade, ModoPartida.MATCHMAKING, null, agora);
        partida.setStatus(StatusPartida.WAITING_OPPONENT);
        partida.setValeElo(true);
        partida.setSuspeita(false);
        partida = partidas.save(partida);
        participantes.save(new Participante(partida, a, 0, StatusParticipante.ESCREVENDO));
        participantes.save(new Participante(partida, b, 1, StatusParticipante.ESCREVENDO));
        iniciarEscrita(partida);
        return partida;
    }

    private void iniciarEscrita(Partida partida) {
        Tema tema = temas.sortear(partida.getModalidade());
        Instant agora = clock.instant();
        partida.setTema(tema);
        partida.setDeadlineEscrita(agora.plus(duracao(partida.getModalidade())));
        partida.setIniciadaEm(agora);
        partida.setStatus(StatusPartida.WRITING);
        partidas.save(partida);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("modalidade", partida.getModalidade().getId());
        payload.put("temaId", tema.getId());
        payload.put("temaTitulo", tema.getTitulo());
        payload.put("temaEnunciado", tema.getEnunciado());
        payload.put("temaTextosApoio", tema.getTextosApoio());
        payload.put("deadlineEscrita", partida.getDeadlineEscrita());
        eventos.publicar(partida.getId(), "DuelMatched", payload);
    }

    @Transactional(readOnly = true)
    public Partida obter(UUID id) {
        return partidas.findById(id)
            .orElseThrow(() -> ApiException.naoEncontrado("DUEL_NAO_ENCONTRADO", "Partida não encontrada"));
    }

    @Transactional(readOnly = true)
    public Participante participanteDe(UUID partidaId, UUID jogadorId) {
        return participantes.findByPartidaIdAndJogadorId(partidaId, jogadorId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.FORBIDDEN, "NAO_PARTICIPANTE", "Jogador não participa desta partida"));
    }

    @Transactional
    public Participante salvarRascunho(UUID partidaId, UUID jogadorId, String texto) {
        Participante participante = participanteDe(partidaId, jogadorId);
        Partida partida = obter(partidaId);
        if (partida.getStatus() != StatusPartida.WRITING) {
            throw ApiException.conflito("ESTADO_INVALIDO", "Partida não está em escrita");
        }
        if (participante.getStatus() == StatusParticipante.SUBMETIDO) {
            throw ApiException.conflito("JA_SUBMETIDO", "Texto já foi submetido");
        }
        Instant agora = clock.instant();
        if (agora.isAfter(partida.getDeadlineEscrita().plus(gracaSubmissao))) {
            throw ApiException.conflito("PRAZO_ENCERRADO", "O prazo de escrita encerrou");
        }
        participante.setRascunhoTexto(texto);
        participante.setRascunhoAtualizadoEm(agora);
        if (participante.getStatus() == StatusParticipante.ESCREVENDO) {
            participante.setStatus(StatusParticipante.RASCUNHO_SALVO);
        }
        return participantes.save(participante);
    }

    @Transactional
    public Partida registrarSubmissao(UUID partidaId, UUID jogadorId) {
        Participante participante = participanteDe(partidaId, jogadorId);
        Partida partida = obter(partidaId);
        participante.setStatus(StatusParticipante.SUBMETIDO);
        participantes.save(participante);
        if (partida.getStatus() == StatusPartida.WRITING) {
            List<Participante> todos = participantes.findByPartidaId(partidaId);
            boolean todosSubmetidos = todos.size() == 2
                && todos.stream().allMatch(p -> p.getStatus() == StatusParticipante.SUBMETIDO);
            if (todosSubmetidos) {
                partida.setStatus(StatusPartida.CORRECTING);
                partidas.save(partida);
                eventos.publicar(partidaId, "CorrectionStarted", Map.of());
            }
        }
        return partida;
    }

    @Transactional
    public void marcarCorrigido(UUID partidaId, UUID jogadorId) {
        Participante participante = participanteDe(partidaId, jogadorId);
        participante.setStatus(StatusParticipante.CORRIGIDO);
        participantes.save(participante);
    }

    @Transactional
    public void marcarFalhaCorrecao(UUID partidaId, UUID jogadorId) {
        Participante participante = participanteDe(partidaId, jogadorId);
        participante.setStatus(StatusParticipante.FALHA_DE_CORRECAO);
        participantes.save(participante);
    }

    @Transactional
    public Partida finalizar(UUID partidaId, UUID vencedorIdNullable) {
        Partida partida = obter(partidaId);
        if (partida.getStatus() == StatusPartida.FINISHED) {
            return partida;
        }
        if (partida.getStatus() != StatusPartida.CORRECTING) {
            throw ApiException.conflito("ESTADO_INVALIDO", "Partida não está em correção");
        }
        Jogador vencedor = vencedorIdNullable == null
            ? null
            : jogadores.findById(vencedorIdNullable).orElse(null);
        partida.setVencedor(vencedor);
        partida.setStatus(StatusPartida.FINISHED);
        partida.setFinalizadaEm(clock.instant());
        partidas.save(partida);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("vencedorId", vencedorIdNullable);
        eventos.publicar(partidaId, "DuelFinished", payload);
        return partida;
    }

    @Transactional
    public Partida marcarErro(UUID partidaId) {
        Partida partida = obter(partidaId);
        if (terminal(partida.getStatus())) {
            return partida;
        }
        partida.setStatus(StatusPartida.ERROR);
        partida.setFinalizadaEm(clock.instant());
        partidas.save(partida);
        eventos.publicar(partidaId, "DuelFinished", Map.of("erro", true));
        return partida;
    }

    @Transactional
    public Partida abandonar(UUID partidaId, UUID jogadorId) {
        Participante participante = participanteDe(partidaId, jogadorId);
        Partida partida = obter(partidaId);
        if (terminal(partida.getStatus()) || participante.getStatus() == StatusParticipante.SUBMETIDO) {
            return partida;
        }
        partida.setStatus(StatusPartida.CANCELLED);
        partida.setFinalizadaEm(clock.instant());
        partidas.save(partida);
        eventos.publicar(partidaId, "DuelCancelled", Map.of());
        return partida;
    }

    @Transactional
    public void expirarVencidas() {
        Instant agora = clock.instant();
        List<Partida> vencidas =
            partidas.findByStatusAndDeadlineEscritaBefore(StatusPartida.WRITING, agora);
        ExpiracaoEscritaHandler handler = expiracaoHandlers.getIfAvailable();
        if (handler == null) {
            return;
        }
        for (Partida partida : vencidas) {
            for (Participante participante : participantes.findByPartidaId(partida.getId())) {
                if (participante.getStatus() != StatusParticipante.SUBMETIDO) {
                    handler.aoExpirar(partida.getId(), participante.getJogadorId());
                }
            }
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void expirarVencidasAgendado() {
        try {
            expirarVencidas();
        } catch (RuntimeException e) {
            log.warn("Falha ao expirar partidas vencidas", e);
        }
    }

    @Transactional(readOnly = true)
    public SnapshotPartida snapshot(UUID partidaId, Jogador solicitante) {
        Partida partida = obter(partidaId);
        participanteDe(partidaId, solicitante.getId());
        Tema tema = partida.getTema();
        TemaView temaView = tema == null ? null : new TemaView(
            tema.getId(),
            tema.getTitulo(),
            tema.getEnunciado(),
            tema.getTextosApoio(),
            tema.getGenero().getNome());

        List<Participante> listaParticipantes = participantes.findByPartidaId(partidaId);
        List<ParticipanteView> participantesView = listaParticipantes.stream()
            .sorted(Comparator.comparingInt(Participante::getSlot))
            .map(p -> {
                boolean souEu = p.getJogadorId().equals(solicitante.getId());
                String meuRascunho = souEu ? p.getRascunhoTexto() : null;
                String nickname = p.getJogador() == null ? null : p.getJogador().getNickname();
                return new ParticipanteView(
                    p.getJogadorId(), nickname, p.getSlot(), p.getStatus().name(), souEu, meuRascunho);
            })
            .toList();

        List<ResultadoJogadorView> resultados = List.of();
        if (partida.getStatus() == StatusPartida.FINISHED) {
            ResultadoPartidaProvider provider = resultadosProvider.getIfAvailable();
            if (provider != null) {
                List<ResultadoJogadorView> encontrados = provider.resultados(partidaId);
                resultados = encontrados == null ? List.of() : encontrados;
            }
        }

        return new SnapshotPartida(
            partida.getId(),
            partida.getModalidade().getId(),
            partida.getModo().name(),
            partida.getStatus().name(),
            partida.getCodigoSala(),
            partida.getDeadlineEscrita(),
            partida.getCriadaEm(),
            partida.getIniciadaEm(),
            partida.getFinalizadaEm(),
            partida.getVencedor() == null ? null : partida.getVencedor().getId(),
            partida.isValeElo(),
            partida.isSuspeita(),
            temaView,
            participantesView,
            resultados);
    }

    private Duration duracao(Modalidade modalidade) {
        return modalidade == Modalidade.ENEM ? duracaoEnem : duracaoDefault;
    }

    private String gerarCodigoUnico() {
        for (int tentativa = 0; tentativa < 20; tentativa++) {
            String codigo = gerarCodigo();
            if (partidas.findByCodigoSala(codigo).isEmpty()) {
                return codigo;
            }
        }
        throw ApiException.conflito("CODIGO_INDISPONIVEL", "Não foi possível gerar um código de sala único");
    }

    private String gerarCodigo() {
        StringBuilder codigo = new StringBuilder(comprimentoCodigoSala);
        for (int i = 0; i < comprimentoCodigoSala; i++) {
            codigo.append(ALFABETO_SALA.charAt(RANDOM.nextInt(ALFABETO_SALA.length())));
        }
        return codigo.toString();
    }

    private static boolean terminal(StatusPartida status) {
        return status == StatusPartida.FINISHED
            || status == StatusPartida.CANCELLED
            || status == StatusPartida.ERROR;
    }
}
