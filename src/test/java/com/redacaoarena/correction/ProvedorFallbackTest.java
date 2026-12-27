package com.redacaoarena.correction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.redacaoarena.config.ProvedoresProperties;
import com.redacaoarena.theme.CriterioDef;
import com.redacaoarena.theme.Modalidade;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProvedorFallbackTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void primeiro429AvancaParaSegundo() throws Exception {
        HttpServer primeiro = servidor(429, "{}");
        HttpServer segundo = servidor(200, respostaOpenAi(conteudoValido(Modalidade.ENEM)));
        try {
            SimpleMeterRegistry meter = new SimpleMeterRegistry();
            ProvedorClientService service = service(meter,
                provedor("primeiro", url(primeiro), false),
                provedor("segundo", url(segundo), false));

            ResultadoProvedor resultado = service.corrigir(
                Modalidade.ENEM, "Título", "Enunciado", "Apoio", "Texto do aluno");

            assertThat(resultado.provedorId()).isEqualTo("segundo");
            assertThat(resultado.dto().getCriterios()).hasSize(5);
            assertThat(resultado.jsonBruto()).contains("criterios");
            assertThat(meter.find("correcao.provedor.latencia")
                .tag("provedor", "primeiro").tag("status", "transiente").timer()).isNotNull();
            assertThat(meter.find("correcao.provedor.latencia")
                .tag("provedor", "segundo").tag("status", "ok").timer()).isNotNull();
        } finally {
            primeiro.stop(0);
            segundo.stop(0);
        }
    }

    @Test
    void jsonSemCriteriosAvancaParaSegundo() throws Exception {
        HttpServer primeiro = servidor(200,
            respostaOpenAi("{\"diagnostico\":\"sem criterios\"}"));
        HttpServer segundo = servidor(200, respostaOpenAi(conteudoValido(Modalidade.ENEM)));
        try {
            SimpleMeterRegistry meter = new SimpleMeterRegistry();
            ProvedorClientService service = service(meter,
                provedor("primeiro", url(primeiro), false),
                provedor("segundo", url(segundo), false));

            ResultadoProvedor resultado = service.corrigir(
                Modalidade.ENEM, "Título", "Enunciado", "Apoio", "Texto do aluno");

            assertThat(resultado.provedorId()).isEqualTo("segundo");
            assertThat(resultado.dto().getCriterios()).hasSize(5);
            assertThat(meter.find("correcao.provedor.latencia")
                .tag("provedor", "primeiro").tag("status", "invalida").timer()).isNotNull();
        } finally {
            primeiro.stop(0);
            segundo.stop(0);
        }
    }

    @Test
    void erroDeConfiguracao401AindaTentaSegundo() throws Exception {
        HttpServer primeiro = servidor(401, "{\"error\":\"unauthorized\"}");
        HttpServer segundo = servidor(200, respostaOpenAi(conteudoValido(Modalidade.ENEM)));
        try {
            SimpleMeterRegistry meter = new SimpleMeterRegistry();
            ProvedorClientService service = service(meter,
                provedor("primeiro", url(primeiro), false),
                provedor("segundo", url(segundo), false));

            ResultadoProvedor resultado = service.corrigir(
                Modalidade.ENEM, "Título", "Enunciado", "Apoio", "Texto do aluno");

            assertThat(resultado.provedorId()).isEqualTo("segundo");
            assertThat(resultado.dto().getCriterios()).hasSize(5);
            assertThat(meter.find("correcao.provedor.latencia")
                .tag("provedor", "primeiro").tag("status", "configuracao").timer()).isNotNull();
        } finally {
            primeiro.stop(0);
            segundo.stop(0);
        }
    }

    @Test
    void todosFalhamLancaFalhaCadeia() throws Exception {
        HttpServer primeiro = servidor(401, "{}");
        HttpServer segundo = servidor(429, "{}");
        HttpServer terceiro = servidor(401, "{}");
        try {
            ProvedorClientService service = service(new SimpleMeterRegistry(),
                provedor("primeiro", url(primeiro), false),
                provedor("segundo", url(segundo), false),
                provedor("terceiro", url(terceiro), false));

            FalhaCadeiaException erro = catchThrowableOfType(
                () -> service.corrigir(
                    Modalidade.ENEM, "Título", "Enunciado", "Apoio", "Texto do aluno"),
                FalhaCadeiaException.class);

            assertThat(erro).isNotNull();
            assertThat(erro.getFalhas()).hasSize(3);
            assertThat(erro.getFalhas()).extracting(FalhaCadeiaException.Detalhe::provedorId)
                .containsExactly("primeiro", "segundo", "terceiro");
            assertThat(erro.getFalhas().get(0).tipo())
                .isEqualTo(FalhaProvedorException.Tipo.CONFIGURACAO);
            assertThat(erro.getFalhas().get(1).tipo())
                .isEqualTo(FalhaProvedorException.Tipo.TRANSIENTE);
            assertThat(erro.isSoConfiguracao()).isFalse();

            ProvedorClientService soConfig = service(new SimpleMeterRegistry(),
                provedor("a", url(primeiro), false),
                provedor("b", url(terceiro), false));
            FalhaCadeiaException erroConfig = catchThrowableOfType(
                () -> soConfig.corrigir(
                    Modalidade.ENEM, "Título", "Enunciado", "Apoio", "Texto do aluno"),
                FalhaCadeiaException.class);
            assertThat(erroConfig).isNotNull();
            assertThat(erroConfig.isSoConfiguracao()).isTrue();
        } finally {
            primeiro.stop(0);
            segundo.stop(0);
            terceiro.stop(0);
        }
    }

    @Test
    void mockRetornaValidoParaEnemELivre() {
        SimpleMeterRegistry meter = new SimpleMeterRegistry();
        ProvedorClientService service = service(meter, provedor("simulado", null, true));

        String texto = "\n  Primeira linha da redação simulada com bastante conteúdo para evidenciar\nSegunda linha";
        ResultadoProvedor enem = service.corrigir(
            Modalidade.ENEM, "Título", "Enunciado", "Apoio", texto);
        assertThat(enem.provedorId()).isEqualTo("simulado");
        assertThat(enem.dto().getCriterios()).hasSize(5);
        assertThat(enem.dto().getCriterios()).allSatisfy(c -> {
            assertThat(c.getValor().doubleValue()).isBetween(2.0, 4.0);
            assertThat(c.getJustificativa()).isNotBlank();
            assertThat(c.getComoMelhorar()).isNotBlank();
            assertThat(c.getEvidencias()).hasSize(1).allMatch(e -> !e.isBlank());
        });
        assertThat(enem.dto().getCriterios().get(0).getEvidencias().get(0))
            .isEqualTo("Primeira linha da redação simulada com bastante conteúdo para evidenciar");
        assertThat(enem.dto().getAnulada().booleanValue()).isFalse();
        assertThat(enem.dto().getConfianca().doubleValue()).isEqualTo(0.8);
        assertThat(enem.dto().getPontosFortes()).isNotNull();
        assertThat(enem.dto().getPontosFracos()).isNotNull();
        assertThat(enem.dto().getPlanoMelhoria()).isNotNull();

        ResultadoProvedor enem2 = service.corrigir(
            Modalidade.ENEM, "Título", "Enunciado", "Apoio", texto);
        for (int i = 0; i < 5; i++) {
            assertThat(enem2.dto().getCriterios().get(i).getValor().doubleValue())
                .isEqualTo(enem.dto().getCriterios().get(i).getValor().doubleValue());
        }

        ResultadoProvedor livre = service.corrigir(
            Modalidade.LIVRE, "Título", "Enunciado", "Apoio", texto);
        assertThat(livre.dto().getCriterios()).hasSize(5);
        assertThat(livre.dto().getCriterios()).allSatisfy(c ->
            assertThat(List.of(8.0, 12.0, 16.0)).contains(c.getValor()));

        ResultadoProvedor vazio = service.corrigir(
            Modalidade.ENEM, "Título", "Enunciado", "Apoio", "   ");
        assertThat(vazio.dto().getCriterios().get(0).getEvidencias())
            .containsExactly("(texto vazio)");
        assertThat(meter.find("correcao.provedor.latencia")
            .tag("provedor", "simulado").tag("status", "ok").timer()).isNotNull();
    }

    private static ProvedorClientService service(SimpleMeterRegistry meter,
                                                 ProvedoresProperties.Provedor... provedores) {
        ProvedoresProperties props = new ProvedoresProperties();
        props.setProviders(List.of(provedores));
        return new ProvedorClientService(
            props, CircuitBreakerRegistry.ofDefaults(), meter, Duration.ofSeconds(5));
    }

    private static ProvedoresProperties.Provedor provedor(String id, String baseUrl, boolean mock) {
        ProvedoresProperties.Provedor p = new ProvedoresProperties.Provedor();
        p.setId(id);
        p.setName(id);
        p.setBaseUrl(baseUrl);
        p.setApiKey("chave");
        p.setModel("modelo-" + id);
        p.setEnabled(true);
        p.setMock(mock);
        return p;
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static HttpServer servidor(int status, String corpo) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            try {
                exchange.getRequestBody().readAllBytes();
                byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server;
    }

    private static String respostaOpenAi(String conteudo) throws Exception {
        Map<String, Object> mensagem = Map.of("role", "assistant", "content", conteudo);
        Map<String, Object> escolha = Map.of("index", 0, "message", mensagem);
        return MAPPER.writeValueAsString(Map.of(
            "id", "mock",
            "object", "chat.completion",
            "choices", List.of(escolha)));
    }

    private static String conteudoValido(Modalidade modalidade) throws Exception {
        List<Map<String, Object>> criterios = new ArrayList<>();
        for (CriterioDef def : modalidade.getCriterios()) {
            criterios.add(Map.of(
                "id", def.id(),
                "valor", 3,
                "justificativa", "Justificativa simulada",
                "evidencias", List.of("trecho literal"),
                "comoMelhorar", "Como melhorar simulado"));
        }
        Map<String, Object> dto = Map.of(
            "criterios", criterios,
            "anulada", false,
            "motivosAnulacao", List.of(),
            "diagnostico", "Diagnóstico",
            "pontosFortes", List.of("Ponto forte"),
            "pontosFracos", List.of("Ponto fraco"),
            "planoMelhoria", List.of("Plano"),
            "confianca", 0.7);
        return "```json\n" + MAPPER.writeValueAsString(dto) + "\n```";
    }
}
