package com.redacaoarena.correction;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.redacaoarena.rating.RatingService;
import com.redacaoarena.theme.Modalidade;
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
    "redacao.providers[0].id=gemini",
    "redacao.providers[0].name=Gemini",
    "redacao.providers[0].base-url=http://127.0.0.1:1/api",
    "redacao.providers[0].api-key=chave-teste",
    "redacao.providers[0].model=x",
    "redacao.providers[0].mock=false",
    "redacao.providers[0].enabled=true",
    "redacao.providers[1].api-key=",
    "redacao.providers[2].api-key=",
    "redacao.providers[3].api-key=",
    "redacao.correction.max-attempts=1",
    "redacao.correction.worker-delay-ms=300"
})
class CorrecaoErroIT {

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

    ResponseEntity<JsonNode> submit(String token, UUID partidaId, String chave, String texto) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Idempotency-Key", chave);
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
    void esgotarCadeiaMarcaErroSemAlterarRating() throws Exception {
        JogadorCriado a = criarJogador("EA");
        JogadorCriado b = criarJogador("EB");
        ResponseEntity<JsonNode> criada = criarSala(a.token());
        UUID partidaId = UUID.fromString(criada.getBody().get("id").asText());
        String codigo = criada.getBody().get("codigoSala").asText();
        assertThat(join(b.token(), codigo).getStatusCode()).isEqualTo(HttpStatus.OK);

        String texto = "Linha um de texto qualquer\nLinha dois de texto qualquer\n"
            + "Linha três de texto qualquer\nLinha quatro de texto qualquer\n"
            + "Linha cinco de texto qualquer\nLinha seis de texto qualquer\n"
            + "Linha sete de texto qualquer\nLinha oito de texto qualquer";

        assertThat(submit(a.token(), partidaId, "erro-a-" + UUID.randomUUID(), texto)
            .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(submit(b.token(), partidaId, "erro-b-" + UUID.randomUUID(), texto)
            .getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        long limite = System.currentTimeMillis() + 60_000;
        boolean completo = false;
        while (System.currentTimeMillis() < limite) {
            long erro = contar("SELECT count(*) FROM partida WHERE id=? AND status='ERROR'", partidaId);
            long avaliacoesFalha = contar(
                "SELECT count(*) FROM avaliacao WHERE submissao_partida_id=? AND status='FALHA'",
                partidaId);
            long jobsFalhos = contar(
                "SELECT count(*) FROM job_correcao WHERE partida_id=? AND status='FAILED'", partidaId);
            if (erro == 1 && avaliacoesFalha == 2 && jobsFalhos == 2) {
                completo = true;
                break;
            }
            Thread.sleep(300);
        }
        assertThat(completo)
            .as("partida deve ficar ERROR com avaliações e jobs FALHA")
            .isTrue();

        assertThat(contar(
            "SELECT count(*) FROM elo_historico WHERE partida_id=?", partidaId)).isZero();

        JsonNode snap = snapshot(a.token(), partidaId).getBody();
        assertThat(snap.path("status").asText()).isEqualTo("ERROR");

        RatingService.RatingInfo infoA = rating.ratingGlobal(a.id(), Modalidade.ENEM);
        RatingService.RatingInfo infoB = rating.ratingGlobal(b.id(), Modalidade.ENEM);
        assertThat(infoA.rating()).isEqualTo(1200.0);
        assertThat(infoA.partidas()).isZero();
        assertThat(infoB.rating()).isEqualTo(1200.0);
        assertThat(infoB.partidas()).isZero();
    }
}
