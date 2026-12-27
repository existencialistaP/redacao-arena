package com.redacaoarena.duel;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class SalaPrivadaIT {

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
    ParticipanteRepository participantes;

    @BeforeEach
    void configurarCliente() {
        // JdkClientHttpRequestFactory suporta PATCH no cliente de teste.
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

    ResponseEntity<JsonNode> criarSala(String token, Map<String, Object> body) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url("/api/duels/private"), HttpMethod.POST,
            new HttpEntity<>(body, headers), JsonNode.class);
    }

    ResponseEntity<JsonNode> join(String token, String codigo) {
        return http.exchange(url("/api/duels/private/" + codigo + "/join"), HttpMethod.POST,
            new HttpEntity<>(headers(token)), JsonNode.class);
    }

    ResponseEntity<JsonNode> snapshot(String token, UUID partidaId) {
        return http.exchange(url("/api/duels/" + partidaId), HttpMethod.GET,
            new HttpEntity<>(headers(token)), JsonNode.class);
    }

    ResponseEntity<JsonNode> patchDraft(String token, UUID partidaId, String texto) {
        HttpHeaders headers = headers(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url("/api/duels/" + partidaId + "/draft"), HttpMethod.PATCH,
            new HttpEntity<>(Map.of("texto", texto), headers), JsonNode.class);
    }

    ResponseEntity<JsonNode> leave(String token, UUID partidaId) {
        return http.exchange(url("/api/duels/" + partidaId + "/leave"), HttpMethod.DELETE,
            new HttpEntity<>(headers(token)), JsonNode.class);
    }

    JsonNode participanteNode(JsonNode snapshot, UUID jogadorId) {
        for (JsonNode p : snapshot.path("participantes")) {
            if (p.path("jogadorId").asText().equals(jogadorId.toString())) {
                return p;
            }
        }
        throw new AssertionError("Participante não encontrado no snapshot: " + jogadorId);
    }

    String textoDoParticipante(JsonNode snapshot, UUID jogadorId) {
        JsonNode node = participanteNode(snapshot, jogadorId).path("meuRascunho");
        return node.isNull() || node.isMissingNode() ? null : node.asText();
    }

    @Test
    void cicloCriarEntrarRascunhoRejeicoesESnapshot() {
        JogadorCriado a = criarJogador("A");
        JogadorCriado b = criarJogador("B");
        JogadorCriado c = criarJogador("C");

        ResponseEntity<JsonNode> criada = criarSala(a.token(), Map.of("modalidade", "ENEM"));
        assertThat(criada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID partidaId = UUID.fromString(criada.getBody().get("id").asText());
        String codigo = criada.getBody().get("codigoSala").asText();
        assertThat(codigo).hasSize(6).matches("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}");
        assertThat(criada.getBody().get("status").asText()).isEqualTo("WAITING_OPPONENT");
        assertThat(criada.getBody().get("modalidade").asText()).isEqualTo("ENEM");

        ResponseEntity<JsonNode> antes = snapshot(a.token(), partidaId);
        assertThat(antes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(antes.getBody().path("status").asText()).isEqualTo("WAITING_OPPONENT");
        assertThat(antes.getBody().path("modo").asText()).isEqualTo("PRIVADA");
        assertThat(antes.getBody().path("tema").isNull()).isTrue();
        assertThat(antes.getBody().path("resultados").size()).isZero();

        ResponseEntity<JsonNode> invalido = join(c.token(), "zzzzzz");
        assertThat(invalido.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(invalido.getBody().path("codigo").asText()).isEqualTo("SALA_NAO_ENCONTRADA");

        ResponseEntity<JsonNode> entrou = join(b.token(), codigo.toLowerCase());
        assertThat(entrou.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode snapB = entrou.getBody();
        assertThat(snapB.path("status").asText()).isEqualTo("WRITING");
        assertThat(snapB.path("participantes").size()).isEqualTo(2);
        String temaId = snapB.path("tema").path("id").asText();
        String deadline = snapB.path("deadlineEscrita").asText();
        assertThat(temaId).isNotBlank();
        assertThat(snapB.path("tema").path("titulo").asText()).isNotBlank();
        assertThat(snapB.path("tema").path("enunciado").asText()).isNotBlank();
        assertThat(snapB.path("tema").path("generoNome").asText()).isNotBlank();
        assertThat(Instant.parse(deadline)).isAfter(Instant.now());
        assertThat(participanteNode(snapB, b.id()).path("souEu").asBoolean()).isTrue();
        assertThat(participanteNode(snapB, a.id()).path("souEu").asBoolean()).isFalse();

        JsonNode snapA = snapshot(a.token(), partidaId).getBody();
        assertThat(snapA.path("status").asText()).isEqualTo("WRITING");
        assertThat(snapA.path("tema").path("id").asText()).isEqualTo(temaId);
        assertThat(snapA.path("deadlineEscrita").asText()).isEqualTo(deadline);

        // Reentrar como o mesmo jogador devolve a partida sem criar terceira vaga.
        assertThat(join(b.token(), codigo).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> cheia = join(c.token(), codigo);
        assertThat(cheia.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(cheia.getBody().path("codigo").asText()).isEqualTo("SALA_CHEIA");
        assertThat(participantes.countByPartidaId(partidaId)).isEqualTo(2);

        ResponseEntity<JsonNode> negado = snapshot(c.token(), partidaId);
        assertThat(negado.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(negado.getBody().path("codigo").asText()).isEqualTo("NAO_PARTICIPANTE");

        String texto = "Primeira linha\nSegunda linha\nTerceira linha";
        ResponseEntity<JsonNode> draft = patchDraft(a.token(), partidaId, texto);
        assertThat(draft.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(draft.getBody().path("linhas").asInt()).isEqualTo(3);
        assertThat(Instant.parse(draft.getBody().path("atualizadoEm").asText())).isBeforeOrEqualTo(Instant.now());

        JsonNode donoA = snapshot(a.token(), partidaId).getBody();
        JsonNode oponenteB = snapshot(b.token(), partidaId).getBody();
        assertThat(textoDoParticipante(donoA, a.id())).isEqualTo(texto);
        assertThat(textoDoParticipante(oponenteB, a.id())).isNull();
        assertThat(textoDoParticipante(donoA, b.id())).isNull();
        assertThat(participanteNode(donoA, a.id()).path("status").asText()).isEqualTo("RASCUNHO_SALVO");
    }

    @Test
    void modalidadePadraoEValidacao() {
        JogadorCriado a = criarJogador("M");

        ResponseEntity<JsonNode> semModalidade = criarSala(a.token(), Map.of());
        assertThat(semModalidade.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(semModalidade.getBody().path("modalidade").asText()).isEqualTo("ENEM");

        ResponseEntity<JsonNode> invalida = criarSala(a.token(), Map.of("modalidade", "XYZ"));
        assertThat(invalida.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(invalida.getBody().path("codigo").asText()).isEqualTo("MODALIDADE_INVALIDA");

        ResponseEntity<JsonNode> livre = criarSala(a.token(), Map.of("modalidade", "livre"));
        assertThat(livre.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(livre.getBody().path("modalidade").asText()).isEqualTo("LIVRE");
    }

    @Test
    void sairDuranteEscritaCancelaPartida() {
        JogadorCriado a = criarJogador("L");
        JogadorCriado b = criarJogador("O");
        ResponseEntity<JsonNode> criada = criarSala(a.token(), Map.of("modalidade", "ENEM"));
        UUID partidaId = UUID.fromString(criada.getBody().get("id").asText());
        String codigo = criada.getBody().get("codigoSala").asText();
        assertThat(join(b.token(), codigo).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> saiu = leave(a.token(), partidaId);
        assertThat(saiu.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        JsonNode snapB = snapshot(b.token(), partidaId).getBody();
        assertThat(snapB.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(snapB.path("finalizadaEm").isNull()).isFalse();

        // Sair de novo em partida terminal não a altera.
        assertThat(leave(a.token(), partidaId).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
