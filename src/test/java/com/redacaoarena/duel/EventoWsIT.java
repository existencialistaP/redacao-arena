package com.redacaoarena.duel;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class EventoWsIT {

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
    TestRestTemplate http;

    @LocalServerPort
    int port;

    record JogadorCriado(UUID id, String nickname, String token) {}

    JogadorCriado criarJogador(String prefixo) {
        String nickname = prefixo + "-" + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<JsonNode> resp = http.postForEntity(
            "/api/players", Map.of("nickname", nickname), JsonNode.class);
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

    @Test
    @SuppressWarnings("unchecked")
    void joinPublicaDuelMatchedNoTopicoDaPartida() throws Exception {
        JogadorCriado a = criarJogador("WA");
        JogadorCriado b = criarJogador("WB");

        HttpHeaders headersCriar = headers(a.token());
        headersCriar.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> criada = http.exchange(
            "/api/duels/private", HttpMethod.POST,
            new HttpEntity<>(Map.of("modalidade", "ENEM"), headersCriar), JsonNode.class);
        assertThat(criada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID partidaId = UUID.fromString(criada.getBody().get("id").asText());
        String codigo = criada.getBody().get("codigoSala").asText();

        WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient());
        stomp.setMessageConverter(new MappingJackson2MessageConverter());
        StompSession session = stomp
            .connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS);
        try {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<Map<String, Object>> recebido = new AtomicReference<>();
            session.subscribe("/topic/duels/" + partidaId + "/events", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return Map.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    Map<String, Object> evento = (Map<String, Object>) payload;
                    if ("DuelMatched".equals(evento.get("tipo"))) {
                        recebido.set(evento);
                        latch.countDown();
                    }
                }
            });
            // Aguarda o broker processar o frame SUBSCRIBE antes do join.
            Thread.sleep(500);

            ResponseEntity<JsonNode> entrou = http.exchange(
                "/api/duels/private/" + codigo + "/join", HttpMethod.POST,
                new HttpEntity<>(headers(b.token())), JsonNode.class);
            assertThat(entrou.getStatusCode()).isEqualTo(HttpStatus.OK);

            assertThat(latch.await(10, TimeUnit.SECONDS))
                .as("DuelMatched recebido via STOMP").isTrue();
            Map<String, Object> evento = recebido.get();
            assertThat(evento.get("tipo")).isEqualTo("DuelMatched");
            assertThat(evento.get("partidaId")).isEqualTo(partidaId.toString());
            assertThat(evento.get("modalidade")).isEqualTo("ENEM");
            assertThat(evento.get("temaId")).isNotNull();
            assertThat(evento.get("temaTitulo")).isNotNull();
            assertThat(evento.get("temaEnunciado")).isNotNull();
            assertThat(evento.get("deadlineEscrita")).isNotNull();
            assertThat(evento).doesNotContainKeys("texto", "meuRascunho", "resultados");
        } finally {
            session.disconnect();
            stomp.stop();
        }
    }
}
