# Redação Arena — Spec inicial

> **Status:** v0.1, para anotação/revisão. Não é scaffold ainda.
> **Tese:** transformar o `avaliador-redacao` (correção solo, Bun/TS) num jogo multiplayer de duelos de redação com correção por IA — o diferencial de CV não é a correção em si, é **realtime + matchmaking + ELO + IA assíncrona** num monolito Spring bem-feito.

## 1. O que é

Dois alunos recebem **o mesmo tema e gênero**, escrevem simultaneamente contra um **timer decidido pelo servidor**, enviam o texto, e uma IA corrige os dois pelos critérios da banca. O resultado é um placar por critério, ELO (global e por critério) e histórico de evolução.

**Loop central:** entrar na fila (ou criar sala privada) → duelo de redação cronometrado → correção por IA → radar C1–C5 → ELO sobe/desce.

**Fora de escopo v1:** foto da redação manuscrita, ligas/temporadas, bot, conta social completa, app mobile. Ficam como stretch explícito (§14).

## 2. Pra quem

- **Aluno ENEM** (terceirão): treino com feedback rápido e comparação justa com alguém do próprio nível.
- **Aluno UFPR:** segundo momento — gêneros variados do edital (resumo, comunicado, análise, crônica…), não v1 (§13 D2).
- MVP foca **ENEM**. A infra de modalidade é genérica, mas o duelo público inicial é ENEM.

## 3. Domínio herdado do `avaliador-redacao`

A spec **não reinventa** a correção: ela porta o domínio que já está no repo Bun.

| Modalidade | Total | Linhas | Critérios | Fonte |
|---|---|---|---|---|
| ENEM | 1000 (5 × 200, níveis 0–5 em múltiplos de 40) | 8–30 | C1 escrita formal · C2 tema/repertório · C3 argumentação · C4 coesão · C5 proposta de intervenção | Cartilha do Participante ENEM 2026 (INEP) |
| UFPR | 25 (longa) ou 15 (curta, ≤5 linhas) | 0–15 | a–f com peso igual assumido (edital não publica pesos) | Edital 50/2026-NC/PROGRAP, item 6.11 |
| Livre | 100 | 0–30 | a–e, rubrica genérica sem banca | Rubrica própria do avaliador |

- Regras e anulações vêm de `src/regras.ts` do avaliador e viram **constantes versionadas no Java** (enum/config), não texto solto no prompt.
- O contrato de saída da IA é o de `src/avaliacao.ts` / `src/prompt.ts`: por critério `{valor, justificativa, evidencias[], comoMelhorar}` + total, anulação com motivos, diagnóstico, pontos fortes/fracos, plano de melhoria e confiança estimada.
- Provedores são os mesmos três, todos OpenAI-compatible (`chat/completions`): Gemini (`GEMINI_API_KEY`), OpenRouter `:free`/`OPENROUTER_API_KEY`, Groq free (`GROQ_API_KEY`), com a mesma cadeia de fallback. Chaves **só no servidor** — diferente do avaliador solo, ninguém cola chave no browser.

## 4. Fluxos

### 4.1 Sala privada (caminho principal do MVP)

1. Jogador A cria duelo → servidor gera código de 6 letras → partida em `WAITING_OPPONENT`.
2. Jogador B entra com o código → partida `WRITING`, deadline = agora + duração do gênero (ENEM: 30 min; configurável por teste).
3. Os dois escrevem. Rascunho é salvo no servidor (debounce) — desconectar não perde o texto.
4. Submissão encerra a escrita daquele jogador. Com os dois submetidos (ou deadline estourado), partida vai para `CORRECTING`.
5. Workers corrigem as duas submissões; quando **ambas** terminam, `FINISHED` revela tudo de uma vez: textos, notas por critério, resumo da IA e novo ELO.

### 4.2 Matchmaking (fatia posterior)

1. Jogador entra na fila da modalidade; entra numa sorted set do Redis com score = ELO global.
2. Busca adversário na janela inicial de ±100 pontos, expandindo a cada ~10s até um teto (ex.: ±400).
3. Entradas com mais de 90s sem heartbeat são expurgadas. O pareamento é atômico (script Lua): ou remove os dois da fila e cria a partida, ou ninguém sai da fila.
4. Tema e gênero são sorteados **depois** do pareamento, iguais pros dois.

### 4.3 Máquina de estados da partida

```mermaid
stateDiagram-v2
    [*] --> WAITING_OPPONENT: sala privada criada
    WAITING_OPPONENT --> WRITING: 2º jogador entra / matchmaking casa
    WRITING --> CORRECTING: os 2 enviam ou deadline expira
    WRITING --> CANCELLED: oponente abandona antes de enviar
    CORRECTING --> FINISHED: as 2 correções ok
    CORRECTING --> ERROR: correção esgotou retries
    FINISHED --> [*]
    CANCELLED --> [*]
    ERROR --> [*]
```

Estado por participante (dentro da partida): `ESCREVENDO → RASCUNHO_SALVO → SUBMETIDO → CORRIGIDO | FALHA_DE_CORRECAO`.

```mermaid
sequenceDiagram
    participant A as Jogador A
    participant S as Spring Boot
    participant R as Redis (fila)
    participant W as Worker IA
    A->>S: POST /matchmaking/queue (ENEM)
    S->>R: ZADD elo=jogadorA
    Note over S,R: B entra e o pareamento Lua casa A+B
    S-->>A: WS DuelMatched (tema, deadline)
    A->>S: PATCH rascunho (debounce)
    A->>S: POST submit (Idempotency-Key)
    S->>W: job de correção (os dois)
    W-->>S: notas por critério + anulação
    S-->>A: WS DuelFinished (placar, ELO novo)
```

## 5. Correção por IA (a regra de ouro herdada)

1. `POST submit` **não** corrige na request: grava submissão + job `PENDING` e responde `202`. Worker pega com `FOR UPDATE SKIP LOCKED`, processa com timeout total orçado (~45s) e grava o resultado.
2. A cadeia tenta os provedores em ordem; só desiste diante de falha real — resposta sem critérios pedidos **não é nota**, é falha e passa pro próximo provedor (mesma regra do `avaliacaoUtil` atual).
3. Retry só para erro passageiro (429/5xx/JSON inválido/timeout), com backoff. Erro de configuração (401, modelo inexistente) falha rápido e aparece no log/metricas, sem mascarar como zero pro aluno.
4. Se a cadeia esgotar: partida `ERROR`, **nenhum ELO muda**, jogadores veem "correção indisponível, tente de novo" e podem reenfileirar a correção.
5. Cada execução grava provedor, modelo, latência e hash do JSON bruto — é o que alimenta a página de observabilidade do README.
6. Texto do aluno é evidência pro modelo citar nos critérios; o front destaca os trechos de `evidencias` no resultado. A nota é apresentada como **estimativa da IA**, nunca como nota oficial da banca.

## 6. ELO

- **Global** (pareamento): fórmula clássica `E = 1 / (1 + 10^((Rb−Ra)/400))`, `K = 24` fixo no MVP. Vitória/derrota/empate pelo total normalizado (% do máximo da modalidade — anulação vale 0).
- **Por critério:** para cada critério (C1…C5 no ENEM), os dois jogadores comparam pontos normalizados; quem pontuou mais naquele critério "vence" o mini-duelo, com `K = 8`. Nasce o radar que o aluno acompanha.
- Primeiros 5 duelos: rating exibido como **provisório** (mas já vale no matchmaking).
- Empate nos dois: ninguém muda. Um anulado e outro não: o não-anulado vence.
- Só partidas `FINISHED` com as duas correções ok mexem no ELO. `ERROR`/`CANCELLED` não mexem.
- Toda mudança grava snapshot (`rating_antes/depois` por jogador) em `elo_historico` — auditoria e replay de placar.

## 7. Anti-trapaça e justiça (v1 honesto, sem teatro)

| Mecanismo | MVP | Nota |
|---|---|---|
| Timer só no servidor | ✅ | Cliente exibe contagem a partir do `deadline` retornado; submit após deadline (+2s de graça) é rejeitado |
| Revelação simultânea | ✅ | Nenhum texto/nota vaza antes de `FINISHED` |
| Idempotência | ✅ | Duplo clique/retry não cria submissão duplicada nem cobra duas correções |
| Similaridade entre textos | sinalizar | Jaccard de 5-grams entre os dois textos; acima do limiar, partida fica `suspeita` e **não** mexe no ELO (sem acusação pública) |
| Embedding pgvector | stretch | Comparar com banco de textos-modelo quando existir corpus |
| Velocidade de digitação | ❌ não usar | Paste legítimo existe; punir por isso é injusto |

## 8. Identidade de jogador (decisão D1 em aberto)

MVP proposto: **nickname + token de dispositivo** gerado no primeiro acesso (guardado no localStorage). Sem senha, sem e-mail, sem dado pessoal — o nickname é o único identificador visível, o que combina com a regra de anulação do ENEM sobre identificação. Spring Security + JWT entra como fatia de portfólio depois, junto com login real. Rate-limit de fila/submissão por jogador desde o início, mesmo sem conta.

## 9. Modelo de dados (Postgres + Flyway)

```mermaid
erDiagram
    JOGADOR ||--o{ PARTICIPANTE : entra
    PARTIDA ||--o{ PARTICIPANTE : tem
    TEMA ||--o{ PARTIDA : sorteado
    PARTICIPANTE ||--o{ SUBMISSAO : envia
    SUBMISSAO ||--|| AVALIACAO : resulta
    AVALIACAO ||--o{ CRITERIO_RESULTADO : detalha
    JOGADOR ||--o{ ELO_HISTORICO : evolui
    PARTIDA ||--o{ ELO_HISTORICO : gera
```

| Tabela | Campos-chave |
|---|---|
| `jogador` | `id` uuid, `nickname` único case-insensitive, `device_token_hash`, `criado_em` |
| `tema` | `id`, `modalidade`, `genero_id`, `titulo`, `enunciado`, `textos_apoio` |
| `partida` | `id`, `modalidade`, `tema_id`, `modo` (`PRIVADA`/`MATCHMAKING`), `codigo_sala` único anulável, `status`, `deadline_escrita`, `criada_em`, `iniciada_em`, `finalizada_em`, `vencedor_id` anulável (empate = nulo com status `FINISHED`) |
| `participante` | PK `(partida_id, jogador_id)`, `slot`, `rascunho_texto`, `rascunho_atualizado_em`, `status` |
| `submissao` | PK `(partida_id, jogador_id)`, `texto`, `linhas_contadas`, `caracteres`, `enviada_em`, `idempotency_key` única |
| `avaliacao` | `submissao_id` PK, `status`, `provedor`, `modelo`, `latencia_ms`, `json_bruto_hash`, `total`, `total_maximo`, `percentual`, `anulada`, `motivos_anulacao` (text[]), `confianca`, `diagnostico`, `pontos_fortes/fracos` (text[]), `plano_melhoria` (text[]), `reescrita` (jsonb anulável), `transcricao` anulável |
| `criterio_resultado` | PK `(avaliacao_id, criterio_id)`, `valor`, `pontos`, `maximo`, `justificativa`, `evidencias` (text[]), `como_melhorar` |
| `elo` | PK `(jogador_id, modalidade)`, `global` |

Entram depois: `rating_criterio (jogador, modalidade, criterio_id)`, `liga_semanal`, `job_correcao` — ver §12.

Redis é **efêmero**: fila de matchmaking e presença. Postgres é a fonte da verdade; perder o Redis não perde duelo em andamento (só a fila).

## 10. API

REST (snapshot é a fonte da verdade — reconecta e busca o estado aqui):

| Método e rota | Uso |
|---|---|
| `GET /api/config` | Modalidades, critérios, gêneros e linhas — mesmo contrato do avaliador atual |
| `POST /api/players` | Cria jogador por nickname, devolve id + token |
| `POST /api/duels/private` | Cria sala, devolve código |
| `POST /api/duels/private/{codigo}/join` | Entra na sala |
| `GET /api/duels/{id}` | Snapshot completo da partida (reconexão) |
| `PATCH /api/duels/{id}/draft` | Salva rascunho |
| `POST /api/duels/{id}/submit` | Envia texto (`Idempotency-Key` obrigatória) → `202` |
| `POST /api/matchmaking/queue` · `DELETE …/queue` | Entra/sai da fila |
| `GET /api/players/me/history` · `/rating` | Histórico e ELO atual |
| `GET /api/leaderboard?modalidade=` | Top ELO |

WebSocket (STOMP): tópico por duelo com eventos `DuelMatched` (tema + deadline), `OpponentSubmitted`, `CorrectionStarted`, `DuelFinished` (resultado completo), `DuelCancelled`. Evento é **dica**, não verdade: cliente perdido busca o snapshot via REST.

Erros: envelope único `{codigo, mensagem}` com status HTTP coerente (404 duelo inexistente, 409 estado inválido, 422 texto fora dos limites da modalidade).

## 11. Stack e arquitetura

Seguindo o padrão que você já usa no trabalho, sem importar infra corporativa:

- **Java 17 + Spring Boot 3.3.x + Maven**, Web + WebSocket/STOMP, Data JPA, Flyway, Postgres, Spring Data Redis.
- **Monolito modular** por feature: `player`, `duel`, `matchmaking`, `correction`, `rating`, `theme`. Sem Kafka na v1: job de correção em tabela no Postgres (`FOR UPDATE SKIP LOCKED` + backoff), scheduler de expiração de timer/fila. Kafka é stretch se o portfólio pedir.
- **RestClient** pros provedores; Resilience4j para timeout/retry/circuit-breaker por provedor.
- Actuator + Micrometer (métricas de fila, latência de correção por provedor, duelos/min) expostas no README.
- Docker Compose (app + Postgres + Redis) sobe a demo inteira; Testcontainers nos testes de integração.
- Front: páginas mínimas funcionais (lobby, editor com timer, resultado/radar). Framework é D4 (§13) — o backend é a estrela.

## 12. MVP fatiado

1. **Fundação:** scaffold Boot, Compose, Flyway, `GET /api/config` com regras portadas e testadas (inclui a normalização de escala do `avaliacao.ts`).
2. **Sala privada:** criar/entrar, timer do servidor, rascunho salvo, snapshot pra reconexão.
3. **Correção:** submit idempotente `202`, worker com fallback de provedores, resultado com radar por critério, erro sem ELO.
4. **ELO:** global + por critério, histórico, leaderboard simples.
5. **Matchmaking:** fila Redis com pareamento atômico Lua e expiração.

**Critério de pronto da demo:** `docker compose up` → dois navegadores (ou dois perfis) jogam um duelo completo pela sala privada; matar/contar queda no meio não perde rascunho; provider simulado falho cai pro próximo sem zerar ninguém.

## 13. Decisões abertas (anotar aqui)

- **D1 — Identidade:** nickname+token de dispositivo (§8) ou já nascer com Spring Security/JWT e conta?
- **D2 — Escopo de modalidade:** MVP só ENEM (proposto) ou ENEM+UFPR desde o início, pagando o custo dos 11 gêneros?
- **D3 — Banco de temas:** quem escreve os ~10 temas iniciais (originais, sem copiar textos motivadores do INEP)?
- **D4 — Front:** vanilla TS igual ao avaliador atual ou Vite+React? (Impacta pouco o backend.)
- **D5 — Abandono:** se um jogador não envia e o deadline expira, o outro ainda é corrigido e leva ELO? (Proposto: corrige, mas sem ELO — vitória por WO distorce rating de quem só fez o básico.)

## 14. Stretch (pós-MVP, nesta ordem)

1. Foto da redação manuscrita (visão, modelo já tem variante de esquema com transcrição).
2. Bot oponente pós-timeout de fila (sem valer ELO).
3. Embedding pgvector anti-cópia/banco de textos.
4. Ligas semanais com job agendado e pódio.
5. Login social/JWT e exclusão de conta/dados.

## 15. Riscos

- **Qualidade da IA:** nota de LLM é estimativa subjetiva. Mitigação: evidências textuais obrigatórias por critério, normalização determinística da escala da banca, e comunicação clara de que não é nota oficial.
- **Custo/limite free tier:** fila + rate-limit + worker desacoplado; testes usam provider simulado (mock server), demo pública nunca depende de chave real.
- **Elo vazio:** matchmaking sem jogadores é fila infinita. Por isso a sala privada é o caminho principal do MVP e o matchmaking vem depois.
- **Latência de correção (10–60s):** estados visíveis (`CORRECTING` com progresso) em vez de spinner mudo.

## 16. Testes

- Unidade: normalização de escala por banca, ELO (empate, anulado, K), máquina de estados do duelo, Jaccard anti-cópia.
- Integração (Testcontainers): submit idempotente sob retry, pareamento Lua concorrente (dois jogadores não caem no mesmo `ZADD`), worker com `SKIP LOCKED`.
- Contrato: provider mock devolvendo JSON inválido/429 → fallback sem nota falsa.
- Manual roteirizado no README: duelo completo em dois navegadores + queda de conexão no meio.

## 17. Glossário

- **Duelo/partida:** uma disputa completa entre dois jogadores pelo mesmo tema.
- **Modalidade:** banca simulada (ENEM, UFPR, Livre) com regras próprias de nota.
- **Snapshot:** resposta de `GET /api/duels/{id}` — verdade do estado, independente do WebSocket.
