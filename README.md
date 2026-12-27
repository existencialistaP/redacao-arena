# Redação Arena

Duelos 1v1 de redação ENEM com correção por IA: dois alunos, mesmo tema, timer do servidor, nota por critério (C1–C5) e ELO global + por critério.

- Spec de produto completa: [`docs/SPEC.md`](docs/SPEC.md)
- Change OpenSpec do MVP: [`openspec/changes/redacao-arena-mvp/`](openspec/changes/redacao-arena-mvp/)

```mermaid
flowchart TB
    Browser["2 navegadores<br/>(front vanilla em static/)"] -->|REST + polling| API["Spring Boot 3.3<br/>monolito modular"]
    Browser -.->|STOMP /ws (dica)| API
    API --> PG[("Postgres + Flyway<br/>fonte da verdade")]
    API --> RD[("Redis<br/>fila de matchmaking")]
    W["Worker de correção<br/>SKIP LOCKED"] --> PG
    W -->|fallback| G[Gemini]
    W -->|fallback| O[OpenRouter :free]
    W -->|fallback| Q[Groq]
    API --> RT["RatingService<br/>ELO K24/K8"]
```

## Stack

Java 17 · Spring Boot 3.3 · Maven · Postgres 16 + Flyway · Redis 7 (só fila) ·
STOMP/WebSocket · Resilience4j · Actuator/Micrometer · Testcontainers.
Pacotes por feature: `player`, `duel`, `correction`, `rating`, `matchmaking`, `theme`.

## Rodar a demo

```bash
docker compose up --build
```

Sobe app + Postgres + Redis; Flyway cria o schema e semeia gêneros/temas do zero.
Abra <http://localhost:8080>. Sem nenhuma chave de IA, a cadeia usa o **provedor
simulado** (`PROVIDER_SIMULADO_ENABLED=true` no compose): correção determinística,
bom para demo e testes. Para correção real, exporte `GEMINI_API_KEY`,
`OPENROUTER_API_KEY` e/ou `GROQ_API_KEY` (OpenAI-compatible) — a cadeia tenta
Gemini → OpenRouter → Groq, e resposta sem os critérios pedidos conta como falha
do provedor, nunca como nota zero.

### Roteiro: duelo completo em dois navegadores

1. Abra a home em **dois navegadores** (ou perfil anônimo nos dois) e entre com
   apelidos diferentes (cada um guarda seu token no `localStorage`).
2. No navegador A: **Criar sala privada** → copie o código de 6 letras.
3. No B: cole o código em **Entrar com código**. Os dois caem no editor com o
   **mesmo tema** e a contagem regressiva do servidor (30 min no ENEM).
4. Digite algumas linhas nos dois. O rascunho salva sozinho no servidor
   (debounce de 1s): feche a aba do A no meio e reabra a URL do duelo —
   o texto salvo continua lá.
5. Envie a redação dos dois lados (o botão dispara uma única vez mesmo com
   duplo clique — `Idempotency-Key`). A partida entra em **CORRECTING**;
   nenhum dos dois vê nota antes de as duas correções terminarem.
6. Ao finalizar, os dois veem simultaneamente textos, radar C1–C5 com
   evidências destacadas, total/percentual (estimativa da IA), vencedor,
   provedor/modelo usados — e no lobby o novo rating (provisório nas 5
   primeiras partidas) e o leaderboard.
7. Alternativa à sala: **Entrar na fila** nos dois navegadores pareia por ELO
   (janela ±100 expandindo a cada ~10s até ±400).

### Problemas conhecidos / comportamento honesto

- Se todos os provedores reais falharem, o duelo termina em **erro de
  correção**, sem notas inventadas e **sem mexer no ELO**.
- Texto com menos de 8 linhas no ENEM é anulado pelas regras da banca (zero).
- Par de textos muito parecidos (Jaccard de 5-grams ≥ 0,8) marca a partida
  como **suspeita**: resultado aparece, mas o ELO não se move.
- O prazo é do servidor: enviar após o deadline (+2s) é recusado e vale o
  rascunho salvo. Quem não envia não reduz o ELO do oponente (duelo por
  expiração corrige, mas não vale ELO — decisão D5 da spec).

## API (resumo)

| Rota | Uso |
|---|---|
| `GET /api/config` | Modalidades, critérios, gêneros, provedores |
| `POST /api/players` | Cria jogador (nickname) → `{id, nickname, token}` |
| `POST /api/duels/private` · `POST /api/duels/private/{codigo}/join` | Sala privada |
| `GET /api/duels/{id}` | Snapshot completo (fonte da verdade; reconexão usa só isto) |
| `PATCH /api/duels/{id}/draft` | Salva rascunho |
| `POST /api/duels/{id}/submit` | `Idempotency-Key` obrigatória → `202` |
| `DELETE /api/duels/{id}/leave` | Desiste (cancela se ainda não enviou) |
| `POST/DELETE /api/matchmaking/queue`, `POST …/queue/heartbeat`, `GET /api/matchmaking/status` | Fila por ELO |
| `GET /api/players/me/rating` · `/me/history` · `/api/leaderboard` | Rating, histórico auditável, ranking |

Autenticação das rotas de jogo: header `X-Player-Token` (token devolvido na
criação do jogador; o banco guarda só o SHA-256). Eventos STOMP em
`/ws` → `/topic/duels/{id}/events` (`DuelMatched`, `OpponentSubmitted`,
`CorrectionStarted`, `DuelFinished`, `DuelCancelled`) são apenas dica —
o cliente reconstrói tudo pelo snapshot REST.

## Testes

```bash
DOCKER_HOST=unix:///run/docker.sock mvn test
```

Unidade (modalidades/normalização, ELO, similaridade) + integração
Testcontainers (sala/draft/expiração/STOMP, submit idempotente, worker,
fallback de provedores com servidor mock, pareamento Lua concorrente,
erro sem ELO). Docker 29+ exige Testcontainers 1.21.4+ (o `pom.xml` já fixa).

## Métricas

`/actuator/metrics` expõe `correcao.provedor.latencia` (tags provedor/modelo/
status), `correcao.fila.pendentes` (gauge) e `duelos.finalizados`; logs do
worker correlacionam por `partidaId` (MDC).

## Decisões e premissas (spec §13)

- **D1 identidade:** nickname + token de dispositivo (hash no banco), sem
  senha/e-mail. JWT/conta é fatia posterior.
- **D2 modalidades:** infra genérica ENEM/UFPR/Livre portada das regras
  versionadas; duelo público inicial é ENEM. Os critérios UFPR a–f usam
  rótulos genéricos (o edital não publica pesos; peso igual assumido).
- **D3 temas:** 10 temas originais semeados via Flyway (6 ENEM, 2 UFPR, 2 Livre).
- **D5 abandono/prazo:** ao expirar, o rascunho é corrigido, mas a partida
  **não vale ELO** se alguém não enviou a tempo.

## Pontos de CV (a partir do MVP entregue)

- Monolito Spring modular com jobs assíncronos em Postgres (`FOR UPDATE SKIP LOCKED`,
  backoff, idempotência) em vez de broker — fila de correção de IA desacoplada do submit.
- Matchmaking atômico em Redis (sorted set + Lua, janela crescente, heartbeat/expurgo),
  garantido por teste concorrente (10 jogadores → exatamente 5 partidas).
- IA com cadeia de fallback entre 3 provedores, validação estrita do JSON
  (resposta sem critérios ≠ nota zero), circuit breaker e métricas por provedor.
- Estado autoritativo no servidor: snapshot REST como verdade, WebSocket como
  dica, timer/draft persistidos — reconexão nunca perde texto.
- ELO clássico + ELO por critério com histórico auditável antes/depois por partida.
