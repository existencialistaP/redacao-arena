package com.redacaoarena.correction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.redacaoarena.config.ProvedoresProperties;
import com.redacaoarena.theme.CriterioDef;
import com.redacaoarena.theme.Modalidade;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class ProvedorClientService {

    public static final String METRICA_LATENCIA = "correcao.provedor.latencia";

    private final ProvedoresProperties properties;
    private final CircuitBreakerRegistry circuitBreakers;
    private final MeterRegistry meterRegistry;
    private final Duration timeout;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, RestClient> clientes = new ConcurrentHashMap<>();

    public ProvedorClientService(
        ProvedoresProperties properties,
        CircuitBreakerRegistry circuitBreakers,
        MeterRegistry meterRegistry,
        @Value("${redacao.correction.provider-timeout:20s}") Duration timeout) {
        this.properties = properties;
        this.circuitBreakers = circuitBreakers;
        this.meterRegistry = meterRegistry;
        this.timeout = timeout;
    }

    public ResultadoProvedor corrigir(
        Modalidade modalidade,
        String tituloTema,
        String enunciado,
        String textosApoio,
        String textoAluno) {

        List<FalhaCadeiaException.Detalhe> falhas = new ArrayList<>();
        for (ProvedoresProperties.Provedor provedor : properties.habilitados()) {
            long inicio = System.nanoTime();
            try {
                ResultadoProvedor resultado;
                if (provedor.isMock()) {
                    CorrecaoIaDTO dto = gerarMock(modalidade, textoAluno);
                    String jsonBruto = serializar(dto);
                    long latencia = Duration.ofNanos(System.nanoTime() - inicio).toMillis();
                    resultado = new ResultadoProvedor(
                        provedor.getId(), provedor.getModel(), latencia, jsonBruto, dto);
                } else {
                    String promptSistema = PromptCorrecao.sistema(modalidade);
                    String promptUsuario = PromptCorrecao.usuario(
                        tituloTema, enunciado, textosApoio, textoAluno);
                    String conteudo = circuitBreakers.circuitBreaker(provedor.getId()).executeSupplier(
                        () -> chamarProvedor(provedor, promptSistema, promptUsuario));
                    CorrecaoIaDTO dto = lerDto(conteudo, provedor.getId());
                    validarEstrito(dto, modalidade, provedor.getId());
                    long latencia = Duration.ofNanos(System.nanoTime() - inicio).toMillis();
                    resultado = new ResultadoProvedor(
                        provedor.getId(), provedor.getModel(), latencia, conteudo, dto);
                }
                registrarLatencia(provedor, "ok", System.nanoTime() - inicio);
                return resultado;
            } catch (FalhaProvedorException e) {
                registrarLatencia(provedor, tagStatus(e.getTipo()), System.nanoTime() - inicio);
                falhas.add(new FalhaCadeiaException.Detalhe(
                    provedor.getId(), e.getTipo(), String.valueOf(e.getMessage())));
            } catch (CallNotPermittedException e) {
                registrarLatencia(provedor, "transiente", System.nanoTime() - inicio);
                falhas.add(new FalhaCadeiaException.Detalhe(
                    provedor.getId(), FalhaProvedorException.Tipo.TRANSIENTE,
                    "Circuit breaker aberto"));
            } catch (RuntimeException e) {
                registrarLatencia(provedor, "transiente", System.nanoTime() - inicio);
                falhas.add(new FalhaCadeiaException.Detalhe(
                    provedor.getId(), FalhaProvedorException.Tipo.TRANSIENTE,
                    String.valueOf(e.getMessage())));
            }
        }
        throw new FalhaCadeiaException(falhas);
    }

    private String chamarProvedor(
        ProvedoresProperties.Provedor provedor,
        String promptSistema,
        String promptUsuario) {

        String provedorId = provedor.getId();
        if (provedor.getBaseUrl() == null || provedor.getBaseUrl().isBlank()) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.CONFIGURACAO, "base-url ausente");
        }
        try {
            RestClient cliente = clientes.computeIfAbsent(
                provedorId + "|" + provedor.getBaseUrl(),
                chave -> criarCliente(provedor.getBaseUrl()));
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("model", provedor.getModel());
            corpo.put("temperature", 0.2);
            List<Map<String, String>> mensagens = new ArrayList<>();
            mensagens.add(Map.of("role", "system", "content", promptSistema));
            mensagens.add(Map.of("role", "user", "content", promptUsuario));
            corpo.put("messages", mensagens);

            var requisicao = cliente.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + (provedor.getApiKey() == null ? "" : provedor.getApiKey()))
                .contentType(MediaType.APPLICATION_JSON);
            if ("commandcode".equals(provedorId)) {
                requisicao = requisicao.header("CommandCode-Session-Id", java.util.UUID.randomUUID().toString());
            }
            String bruto = requisicao
                .body(corpo)
                .retrieve()
                .body(String.class);
            if (bruto == null || bruto.isBlank()) {
                throw new FalhaProvedorException(
                    provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA, "Resposta vazia");
            }
            JsonNode raiz;
            try {
                raiz = mapper.readTree(bruto);
            } catch (Exception e) {
                throw new FalhaProvedorException(
                    provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA,
                    "Corpo da resposta não é JSON", e);
            }
            JsonNode conteudo = raiz.path("choices").path(0).path("message").path("content");
            if (!conteudo.isTextual()) {
                throw new FalhaProvedorException(
                    provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA,
                    "choices[0].message.content ausente");
            }
            return limparCercas(conteudo.asText());
        } catch (FalhaProvedorException e) {
            throw e;
        } catch (RestClientResponseException e) {
            int codigo = e.getStatusCode().value();
            FalhaProvedorException.Tipo tipo;
            if (codigo == 401 || codigo == 403 || codigo == 404) {
                tipo = FalhaProvedorException.Tipo.CONFIGURACAO;
            } else if (codigo == 429 || codigo >= 500) {
                tipo = FalhaProvedorException.Tipo.TRANSIENTE;
            } else {
                tipo = FalhaProvedorException.Tipo.CONFIGURACAO;
            }
            throw new FalhaProvedorException(provedorId, tipo, "HTTP " + codigo, e);
        } catch (ResourceAccessException e) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.TRANSIENTE,
                "Falha de conexão ou timeout: " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.TRANSIENTE,
                "Erro ao chamar provedor: " + e.getMessage(), e);
        } catch (IllegalArgumentException e) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.CONFIGURACAO,
                "URL inválida: " + e.getMessage(), e);
        }
    }

    private RestClient criarCliente(String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int millis = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, timeout.toMillis()));
        factory.setConnectTimeout(millis);
        factory.setReadTimeout(millis);
        return RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(factory)
            .build();
    }

    private String serializar(CorrecaoIaDTO dto) {
        try {
            return mapper.writeValueAsString(dto);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao serializar correção simulada", e);
        }
    }

    private CorrecaoIaDTO lerDto(String conteudo, String provedorId) {
        try {
            CorrecaoIaDTO dto = mapper.readValue(conteudo, CorrecaoIaDTO.class);
            if (dto == null) {
                throw new FalhaProvedorException(
                    provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA, "JSON nulo");
            }
            return dto;
        } catch (FalhaProvedorException e) {
            throw e;
        } catch (Exception e) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA,
                "JSON inválido: " + e.getMessage(), e);
        }
    }

    private void validarEstrito(CorrecaoIaDTO dto, Modalidade modalidade, String provedorId) {
        if (dto == null) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA, "DTO nulo");
        }
        if (dto.getCriterios() == null) {
            throw new FalhaProvedorException(
                provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA, "critérios ausentes");
        }
        Map<String, CorrecaoIaDTO.Criterio> porId = new HashMap<>();
        for (CorrecaoIaDTO.Criterio c : dto.getCriterios()) {
            if (c != null && c.getId() != null) {
                porId.put(c.getId(), c);
            }
        }
        for (CriterioDef def : modalidade.getCriterios()) {
            CorrecaoIaDTO.Criterio c = porId.get(def.id());
            if (c == null) {
                throw invalida(provedorId, "critério ausente: " + def.id());
            }
            if (c.getValor() == null) {
                throw invalida(provedorId, "valor ausente no critério " + def.id());
            }
            if (c.getJustificativa() == null || c.getJustificativa().isBlank()) {
                throw invalida(provedorId, "justificativa ausente no critério " + def.id());
            }
            if (c.getEvidencias() == null
                || c.getEvidencias().stream().noneMatch(e -> e != null && !e.isBlank())) {
                throw invalida(provedorId, "evidências ausentes no critério " + def.id());
            }
            if (c.getComoMelhorar() == null || c.getComoMelhorar().isBlank()) {
                throw invalida(provedorId, "comoMelhorar ausente no critério " + def.id());
            }
        }
    }

    private static FalhaProvedorException invalida(String provedorId, String mensagem) {
        return new FalhaProvedorException(
            provedorId, FalhaProvedorException.Tipo.RESPOSTA_INVALIDA, mensagem);
    }

    private CorrecaoIaDTO gerarMock(Modalidade modalidade, String textoAluno) {
        String evidencia = primeiraLinha(textoAluno);
        int hashTexto = textoAluno == null ? 0 : textoAluno.hashCode();
        List<CorrecaoIaDTO.Criterio> criterios = new ArrayList<>();
        for (CriterioDef def : modalidade.getCriterios()) {
            int semente = Math.floorMod(hashTexto + def.id().hashCode(), 3);
            double valor;
            if (modalidade.isValorEmNivel()) {
                valor = 2 + semente;
            } else {
                double fracao = switch (semente) {
                    case 0 -> 0.4;
                    case 1 -> 0.6;
                    default -> 0.8;
                };
                valor = Math.round(fracao * def.nivelMaximo() * 100.0) / 100.0;
            }
            CorrecaoIaDTO.Criterio criterio = new CorrecaoIaDTO.Criterio();
            criterio.setId(def.id());
            criterio.setValor(valor);
            criterio.setJustificativa("Avaliação simulada do critério " + def.nome() + ".");
            criterio.setEvidencias(List.of(evidencia));
            criterio.setComoMelhorar("Revisão simulada do critério " + def.nome() + ".");
            criterios.add(criterio);
        }
        CorrecaoIaDTO dto = new CorrecaoIaDTO();
        dto.setCriterios(criterios);
        dto.setAnulada(false);
        dto.setMotivosAnulacao(List.of());
        dto.setDiagnostico("");
        dto.setPontosFortes(List.of());
        dto.setPontosFracos(List.of());
        dto.setPlanoMelhoria(List.of());
        dto.setConfianca(0.8);
        dto.setReescrita(null);
        dto.setTranscricao(null);
        return dto;
    }

    private static String primeiraLinha(String texto) {
        if (texto != null) {
            for (String linha : texto.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
                String limpa = linha.trim();
                if (!limpa.isEmpty()) {
                    return limpa.length() > 80 ? limpa.substring(0, 80) : limpa;
                }
            }
        }
        return "(texto vazio)";
    }

    private static String limparCercas(String texto) {
        String s = texto.trim();
        if (s.startsWith("```")) {
            int quebra = s.indexOf('\n');
            if (quebra >= 0) {
                s = s.substring(quebra + 1);
            } else {
                s = s.substring(3);
                if (s.startsWith("json")) {
                    s = s.substring(4);
                }
            }
            s = s.trim();
            if (s.endsWith("```")) {
                s = s.substring(0, s.length() - 3).trim();
            }
        }
        return s;
    }

    private void registrarLatencia(ProvedoresProperties.Provedor provedor, String status, long nanos) {
        String modelo = provedor.getModel() == null ? "desconhecido" : provedor.getModel();
        meterRegistry.timer(
                METRICA_LATENCIA,
                "provedor", String.valueOf(provedor.getId()),
                "modelo", modelo,
                "status", status)
            .record(Duration.ofNanos(Math.max(0L, nanos)));
    }

    private static String tagStatus(FalhaProvedorException.Tipo tipo) {
        return switch (tipo) {
            case TRANSIENTE -> "transiente";
            case CONFIGURACAO -> "configuracao";
            case RESPOSTA_INVALIDA -> "invalida";
        };
    }
}
