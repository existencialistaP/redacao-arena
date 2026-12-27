package com.redacaoarena.correction;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.redacaoarena.rating.RatingService;
import com.redacaoarena.theme.Modalidade;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@TestPropertySource(properties = {
    "redacao.providers[0].id=simulado",
    "redacao.providers[0].name=Simulado",
    "redacao.providers[0].model=simulado-local",
    "redacao.providers[0].mock=true",
    "redacao.providers[0].enabled=true",
    "redacao.correction.worker-delay-ms=300"
})
class SubmissaoIT {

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

    @LocalServerPort
    int port;

    RestTemplate http;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RatingService rating;

    @BeforeEach
    void configurarCliente() {
        http = new RestTemplate(new JdkClientHttpRequestFactory());
        http.setErrorHandler(new ResponseErrorHandler() {
            @Override
            public boolean hasError(ClientHttpResponse response) {
                return false;
            }

            @Override
            public void handleError(ClientHttpResponse response) {
            }
        });
    }

    record JogadorCriado(UUID id, String nickname, String token) {}

    String url(String path) {
        return "http://localhost:" + port + path;
    }

    JogadorCriado criarJogador(String prefixo) {
        String nickname = prefixo + "-" + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<JsonNode> resp = http.postForEntity(
            url("/api/players"), Map.of("nickname", nickname), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode body = resp.getBody();
        return new JogadorCriado(
            UUID.fromString(body.get("id").asText()),
            body.get("nickname").asText(),
            body.get("token").asText());
    }

    HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Player-Token", token);
        return headers;
    }

    ResponseEntity<JsonNode> criarSala(String token) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url("/api/duels/private"), HttpMethod.POST,
            new HttpEntity<>(Map.of("modalidade", "ENEM"), headers), JsonNode.class);
    }

    ResponseEntity<JsonNode> join(String token, String codigo) {
        return http.exchange(url("/api/duels/private/" + codigo + "/join"), HttpMethod.POST,
            new HttpEntity<>(headers(token)), JsonNode.class);
    }

    ResponseEntity<JsonNode> patchDraft(String token, UUID partidaId, String texto) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url("/api/duels/" + partidaId + "/draft"), HttpMethod.PATCH,
            new HttpEntity<>(Map.of("texto", texto), headers), JsonNode.class);
    }

    ResponseEntity<JsonNode> submit(String token, UUID partidaId, String chave, String texto) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (chave != null) {
            headers.set("Idempotency-Key", chave);
        }
        return http.exchange(url("/api/duels/" + partidaId + "/submit"), HttpMethod.POST,
            new HttpEntity<>(Map.of("texto", texto), headers), JsonNode.class);
    }

    ResponseEntity<JsonNode> snapshot(String token, UUID partidaId) {
        return http.exchange(url("/api/duels/" + partidaId), HttpMethod.GET,
            new HttpEntity<>(headers(token)), JsonNode.class);
    }

    long contar(String sql, Object... args) {
        Long total = jdbc.queryForObject(sql, Long.class, args);
        return total == null ? 0 : total;
    }

    @Test
    void fluxoCompletoSubmitIdempotenteCorrecaoMockFinalizacaoEElo() throws Exception {
        JogadorCriado a = criarJogador("SA");
        JogadorCriado b = criarJogador("SB");

        ResponseEntity<JsonNode> criada = criarSala(a.token());
        assertThat(criada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID partidaId = UUID.fromString(criada.getBody().get("id").asText());
        String codigo = criada.getBody().get("codigoSala").asText();
        assertThat(join(b.token(), codigo).getStatusCode()).isEqualTo(HttpStatus.OK);

        String textoA = "Linha um sobre educação e tecnologia\n"
            + "Linha dois defendendo investimento público\n"
            + "Linha três citando dados escolares\n"
            + "Linha quatro discutindo formação docente\n"
            + "Linha cinco apontando desigualdades regionais\n"
            + "Linha sexta propondo laboratórios nas escolas\n"
            + "Linha sétima conectando comunidade e escola\n"
            + "Linha oitava concluindo com síntese propositiva";
        String textoB = "Primeira frase aborda saúde preventiva\n"
            + "Segunda frase destaca saneamento básico\n"
            + "Terceira frase menciona vacinação infantil\n"
            + "Quarta frase lembra vigilância sanitária\n"
            + "Quinta frase discute acesso desigual\n"
            + "Sexta frase sugere agentes comunitários\n"
            + "Sétima frase integra clínicas e bairros\n"
            + "Oitava frase encerra com metas públicas";
        assertThat(patchDraft(a.token(), partidaId, textoA).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(patchDraft(b.token(), partidaId, textoB).getStatusCode()).isEqualTo(HttpStatus.OK);

        String chave = "chave-" + UUID.randomUUID();
        ResponseEntity<JsonNode> primeiro = submit(a.token(), partidaId, chave, textoA);
        assertThat(primeiro.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        JsonNode aceite = primeiro.getBody();
        assertThat(aceite.path("partidaId").asText()).isEqualTo(partidaId.toString());
        assertThat(aceite.path("jogadorId").asText()).isEqualTo(a.id().toString());
        assertThat(aceite.path("status").asText()).isEqualTo("ACEITO");
        assertThat(Instant.parse(aceite.path("enviadaEm").asText())).isNotNull();

        assertThat(contar(
            "SELECT count(*) FROM submissao WHERE partida_id=? AND jogador_id=?",
            partidaId, a.id())).isEqualTo(1);
        assertThat(contar(
            "SELECT count(*) FROM job_correcao WHERE partida_id=? AND jogador_id=?",
            partidaId, a.id())).isEqualTo(1);

        ResponseEntity<JsonNode> repetido = submit(a.token(), partidaId, chave, textoA);
        assertThat(repetido.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(repetido.getBody().path("status").asText()).isEqualTo("ACEITO");
        assertThat(Instant.parse(repetido.getBody().path("enviadaEm").asText())
                .truncatedTo(java.time.temporal.ChronoUnit.MILLIS))
            .isEqualTo(Instant.parse(aceite.path("enviadaEm").asText())
                .truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        assertThat(contar(
            "SELECT count(*) FROM submissao WHERE partida_id=? AND jogador_id=?",
            partidaId, a.id())).isEqualTo(1);
        assertThat(contar(
            "SELECT count(*) FROM job_correcao WHERE partida_id=? AND jogador_id=?",
            partidaId, a.id())).isEqualTo(1);

        ResponseEntity<JsonNode> chaveNova = submit(
            a.token(), partidaId, "outra-" + UUID.randomUUID(), textoA);
        assertThat(chaveNova.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(chaveNova.getBody().path("codigo").asText()).isEqualTo("JA_SUBMETIDO");

        ResponseEntity<JsonNode> envioB = submit(
            b.token(), partidaId, "chave-b-" + UUID.randomUUID(), textoB);
        assertThat(envioB.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        JsonNode snapCorrigindo = snapshot(a.token(), partidaId).getBody();
        assertThat(snapCorrigindo.path("status").asText()).isIn("CORRECTING", "FINISHED");

        long limite = System.currentTimeMillis() + 60_000;
        JsonNode snap = null;
        while (System.currentTimeMillis() < limite) {
            ResponseEntity<JsonNode> resp = snapshot(a.token(), partidaId);
            if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                snap = resp.getBody();
                if ("FINISHED".equals(snap.path("status").asText())) {
                    break;
                }
            }
            Thread.sleep(300);
        }
        assertThat(snap).isNotNull();
        assertThat(snap.path("status").asText()).as("partida deve finalizar").isEqualTo("FINISHED");
        assertThat(snap.path("suspeita").asBoolean()).isFalse();

        JsonNode participantes = snap.path("participantes");
        assertThat(participantes).hasSize(2);
        for (JsonNode p : participantes) {
            assertThat(p.path("status").asText()).isEqualTo("CORRIGIDO");
        }

        JsonNode resultados = snap.path("resultados");
        assertThat(resultados).hasSize(2);
        assertThat(resultados).extracting(n -> n.path("jogadorId").asText())
            .containsExactlyInAnyOrder(a.id().toString(), b.id().toString());
        for (JsonNode r : resultados) {
            assertThat(r.path("total").asDouble()).isGreaterThan(0.0);
            assertThat(r.path("percentual").asDouble()).isGreaterThan(0.0);
            assertThat(r.path("anulada").asBoolean()).isFalse();
            assertThat(r.path("provedor").asText()).isEqualTo("simulado");
            assertThat(r.path("modelo").asText()).isEqualTo("simulado-local");
            JsonNode criterios = r.path("criterios");
            assertThat(criterios).hasSize(5);
            for (JsonNode c : criterios) {
                assertThat(c.path("pontos").asDouble()).isGreaterThan(0.0);
                assertThat(c.path("maximo").asDouble()).isGreaterThan(0.0);
                assertThat(c.path("evidencias")).isNotEmpty();
                for (JsonNode ev : c.path("evidencias")) {
                    assertThat(ev.asText()).isNotBlank();
                }
            }
        }

        assertThat(contar(
            "SELECT count(*) FROM job_correcao WHERE partida_id=? AND status='DONE'",
            partidaId)).isEqualTo(2);

        assertThat(rating.ratingGlobal(a.id(), Modalidade.ENEM).partidas()).isEqualTo(1);
        assertThat(rating.ratingGlobal(b.id(), Modalidade.ENEM).partidas()).isEqualTo(1);
    }
}
