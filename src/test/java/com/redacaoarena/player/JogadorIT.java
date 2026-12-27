package com.redacaoarena.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.redacaoarena.common.ApiException;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class JogadorIT {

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

    @Autowired
    JogadorService jogadores;

    @Autowired
    JogadorRepository repo;

    @SuppressWarnings("unchecked")
    ResponseEntity<Map<String, Object>> criar(String nickname) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) http.postForEntity(
            "/api/players", new HttpEntity<>(Map.of("nickname", nickname), headers), Map.class);
    }

    @Test
    void criaJogadorComTokenEHashNoRepositorio() {
        String nickname = "Ana" + UUID.randomUUID().toString().substring(0, 8);
        var resp = criar(nickname);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getBody()).containsKeys("id", "nickname", "token");
        String token = (String) resp.getBody().get("token");
        UUID id = UUID.fromString((String) resp.getBody().get("id"));
        assertThat(resp.getBody().get("nickname")).isEqualTo(nickname);
        assertThat(token).isNotBlank();

        Jogador salvo = repo.findById(id).orElseThrow();
        assertThat(salvo.getNicknameLower()).isEqualTo(nickname.toLowerCase(java.util.Locale.ROOT));
        assertThat(salvo.getDeviceTokenHash()).isNotEqualTo(token);
        assertThat(salvo.getDeviceTokenHash()).isEqualTo(JogadorService.hashToken(token));
    }

    @Test
    void rejeitaNicknameDuplicadoIgnorandoCaixa() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        assertThat(criar("Ana" + sufixo).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var dup = criar("ana" + sufixo);

        assertThat(dup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(dup.getBody().get("codigo")).isEqualTo("NICKNAME_EM_USO");
    }

    @Test
    void mesmoTokenResolveMesmoJogadorETokenInvalidoDa401() {
        String nickname = "Bia" + UUID.randomUUID().toString().substring(0, 8);
        var resp = criar(nickname);
        String token = (String) resp.getBody().get("token");
        UUID id = UUID.fromString((String) resp.getBody().get("id"));

        assertThat(jogadores.buscarPorToken(token).getId()).isEqualTo(id);

        assertThatThrownBy(() -> jogadores.buscarPorToken("token-invalido"))
            .isInstanceOf(ApiException.class)
            .satisfies(ex -> {
                ApiException api = (ApiException) ex;
                assertThat(api.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                assertThat(api.getCodigo()).isEqualTo("NAO_AUTORIZADO");
            });
    }
}
