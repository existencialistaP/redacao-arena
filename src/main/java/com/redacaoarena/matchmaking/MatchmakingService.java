package com.redacaoarena.matchmaking;

import com.redacaoarena.duel.DuelService;
import com.redacaoarena.duel.Partida;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorRepository;
import com.redacaoarena.rating.RatingService;
import com.redacaoarena.theme.Modalidade;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class MatchmakingService {

    private static final Logger log = LoggerFactory.getLogger(MatchmakingService.class);

    public static final double JANELA_INICIAL = 100;
    public static final double PASSO_JANELA = 50;
    public static final double JANELA_TETO = 400;
    public static final long HEARTBEAT_MAX_MS = 90000;
    private static final Duration VALIDADE_MATCH = Duration.ofSeconds(600);

    public record StatusFila(boolean naFila, UUID partidaId) {}

    private static final String LUA_TENTAR_PAREAR = """
        local fila = KEYS[1]
        local hb = KEYS[2]
        local meta = KEYS[3]
        local eu = ARGV[1]
        local eloAtual = redis.call('ZSCORE', fila, eu)
        if not eloAtual then
            return nil
        end
        eloAtual = tonumber(eloAtual)
        local nowMs = tonumber(ARGV[3])
        local janelaInicial = tonumber(ARGV[4])
        local passo = tonumber(ARGV[5])
        local teto = tonumber(ARGV[6])
        local hbMax = tonumber(ARGV[7])
        local metaEu = redis.call('HGET', meta, eu)
        local esperaMs = 0
        if metaEu then
            esperaMs = nowMs - tonumber(metaEu)
            if esperaMs < 0 then
                esperaMs = 0
            end
        end
        local esperaS = math.floor(esperaMs / 1000)
        local janela = math.min(teto, janelaInicial + math.floor(esperaS / 10) * passo)
        local candidatos = redis.call('ZRANGEBYSCORE', fila, eloAtual - janela, eloAtual + janela)
        local melhor = nil
        local melhorDiff = nil
        for _, candidato in ipairs(candidatos) do
            if candidato ~= eu then
                local hbCandidato = redis.call('ZSCORE', hb, candidato)
                if hbCandidato and (nowMs - tonumber(hbCandidato)) <= hbMax then
                    local eloCandidato = tonumber(redis.call('ZSCORE', fila, candidato))
                    if eloCandidato then
                        local diff = math.abs(eloCandidato - eloAtual)
                        if not melhorDiff or diff < melhorDiff then
                            melhor = candidato
                            melhorDiff = diff
                        end
                    end
                end
            end
        end
        if not melhor then
            return nil
        end
        redis.call('ZREM', fila, eu, melhor)
        redis.call('ZREM', hb, eu, melhor)
        redis.call('HDEL', meta, eu, melhor)
        return melhor
        """;

    private static final RedisScript<String> SCRIPT_TENTAR_PAREAR =
        new DefaultRedisScript<>(LUA_TENTAR_PAREAR, String.class);

    private final StringRedisTemplate redis;
    private final JogadorRepository jogadores;
    private final RatingService ratingService;
    private final DuelService duels;

    public MatchmakingService(
        StringRedisTemplate redis,
        JogadorRepository jogadores,
        RatingService ratingService,
        DuelService duels) {
        this.redis = redis;
        this.jogadores = jogadores;
        this.ratingService = ratingService;
        this.duels = duels;
    }

    public UUID entrar(Jogador jogador, Modalidade modalidade) {
        UUID jogadorId = jogador.getId();
        String membro = jogadorId.toString();
        double elo = ratingService.ratingGlobal(jogadorId, modalidade).rating();
        long agora = System.currentTimeMillis();
        redis.opsForZSet().add(fila(modalidade), membro, elo);
        redis.opsForZSet().add(heartbeats(modalidade), membro, agora);
        redis.opsForHash().putIfAbsent(metas(modalidade), membro, String.valueOf(agora));
        return tentarParear(jogadorId, modalidade);
    }

    public void sair(UUID jogadorId, Modalidade modalidade) {
        String membro = jogadorId.toString();
        redis.opsForZSet().remove(fila(modalidade), membro);
        redis.opsForZSet().remove(heartbeats(modalidade), membro);
        redis.opsForHash().delete(metas(modalidade), membro);
    }

    public boolean heartbeat(UUID jogadorId, Modalidade modalidade) {
        String membro = jogadorId.toString();
        if (redis.opsForZSet().score(fila(modalidade), membro) == null) {
            return false;
        }
        redis.opsForZSet().add(heartbeats(modalidade), membro, System.currentTimeMillis());
        return true;
    }

    public StatusFila status(UUID jogadorId) {
        String partidaId = redis.opsForValue().get(match(jogadorId));
        if (partidaId != null) {
            return new StatusFila(false, UUID.fromString(partidaId));
        }
        String membro = jogadorId.toString();
        for (Modalidade modalidade : Modalidade.values()) {
            if (redis.opsForZSet().score(fila(modalidade), membro) != null) {
                return new StatusFila(true, null);
            }
        }
        return new StatusFila(false, null);
    }

    public UUID tentarParear(UUID jogadorId, Modalidade modalidade) {
        String membro = jogadorId.toString();
        String fila = fila(modalidade);
        Double eloAtual = redis.opsForZSet().score(fila, membro);
        if (eloAtual == null) {
            return null;
        }
        String oponenteId = redis.execute(
            SCRIPT_TENTAR_PAREAR,
            List.of(fila, heartbeats(modalidade), metas(modalidade)),
            membro,
            String.valueOf(eloAtual),
            String.valueOf(System.currentTimeMillis()),
            String.valueOf(JANELA_INICIAL),
            String.valueOf(PASSO_JANELA),
            String.valueOf(JANELA_TETO),
            String.valueOf(HEARTBEAT_MAX_MS));
        if (oponenteId == null) {
            return null;
        }
        Jogador a = jogadores.findById(jogadorId).orElse(null);
        Jogador b = jogadores.findById(UUID.fromString(oponenteId)).orElse(null);
        if (a == null) {
            if (b != null) {
                reinserir(b, modalidade);
            }
            return null;
        }
        if (b == null) {
            reinserir(a, modalidade);
            return null;
        }
        Partida partida = duels.criarPartidaPareada(a, b, modalidade);
        redis.opsForValue().set(match(a.getId()), partida.getId().toString(), VALIDADE_MATCH);
        redis.opsForValue().set(match(b.getId()), partida.getId().toString(), VALIDADE_MATCH);
        return partida.getId();
    }

    public void expurgarVelhas() {
        long limite = System.currentTimeMillis() - HEARTBEAT_MAX_MS;
        for (Modalidade modalidade : Modalidade.values()) {
            String hbKey = heartbeats(modalidade);
            Set<String> candidatos =
                redis.opsForZSet().rangeByScore(hbKey, 0, limite);
            if (candidatos == null) {
                continue;
            }
            for (String membro : candidatos) {
                Double hb = redis.opsForZSet().score(hbKey, membro);
                if (hb != null && hb < limite) {
                    redis.opsForZSet().remove(fila(modalidade), membro);
                    redis.opsForZSet().remove(hbKey, membro);
                    redis.opsForHash().delete(metas(modalidade), membro);
                }
            }
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void expurgarVelhasAgendado() {
        try {
            expurgarVelhas();
        } catch (RuntimeException e) {
            log.warn("Falha ao expurgar fila de matchmaking", e);
        }
    }

    @Scheduled(fixedDelay = 3000)
    public void parearPendentes() {
        for (Modalidade modalidade : Modalidade.values()) {
            Set<String> membros = redis.opsForZSet().range(fila(modalidade), 0, 99);
            if (membros == null) {
                continue;
            }
            for (String membro : membros) {
                try {
                    if (redis.opsForZSet().score(fila(modalidade), membro) == null) {
                        continue;
                    }
                    tentarParear(UUID.fromString(membro), modalidade);
                } catch (RuntimeException e) {
                    log.warn("Falha ao parear jogador {} na modalidade {}", membro, modalidade, e);
                }
            }
        }
    }

    private void reinserir(Jogador jogador, Modalidade modalidade) {
        UUID jogadorId = jogador.getId();
        String membro = jogadorId.toString();
        double elo = ratingService.ratingGlobal(jogadorId, modalidade).rating();
        long agora = System.currentTimeMillis();
        redis.opsForZSet().add(fila(modalidade), membro, elo);
        redis.opsForZSet().add(heartbeats(modalidade), membro, agora);
        redis.opsForHash().putIfAbsent(metas(modalidade), membro, String.valueOf(agora));
    }

    private static String fila(Modalidade modalidade) {
        return "fila:" + modalidade.name();
    }

    private static String heartbeats(Modalidade modalidade) {
        return "fila:hb:" + modalidade.name();
    }

    private static String metas(Modalidade modalidade) {
        return "fila:meta:" + modalidade.name();
    }

    private static String match(UUID jogadorId) {
        return "match:" + jogadorId;
    }
}
