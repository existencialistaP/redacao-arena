# Design

## Context

Ver `proposal.md` — Why para motivação e `docs/SPEC.md` para o domínio completo. Restrições que guiam este desenho: (1) reaproveitar o domínio do `avaliador-redacao` — regras das bancas em `regras.ts`, contrato de saída em `avaliacao.ts`/`prompt.ts`, cadeia de provedores com a regra "JSON sem critérios não é nota" de `provedores.ts`; (2) a fila de correção é longa (10–60s por avaliação no avaliador atual), então submit síncrono não serve; (3) o autor já opera Spring Boot 3.3/Java 17/Maven/Postgres/Flyway/Redis no trabalho — este projeto segue esse padrão sem importar infra corporativa.

## Goals / Non-Goals

**Goals:**

- Monolito modular (um artefato, `docker compose up` sobe a demo) com Postgres como fonte da verdade e Redis descartável.
- Duelo privado ponta a ponta jogável por dois navegadores, incluindo reconexão sem perder rascunho.
- Correção assíncrona resiliente: fallback de provedor, retry só em erro passageiro, erro explícito sem ELO quando a cadeia esgota.
- ELO global e por critério auditável (snapshot antes/depois por partida).

**Non-Goals:**

- Microserviços/Kafka nesta change; foto manuscrita; ligas; bot; login social.
- Precisão de nota comparável à banca oficial — o resultado é estimativa com evidências citadas.

## Decisions

### D-1 Monolito modular Spring Boot 3.3/Java 17, pacotes por feature

`player`, `duel`, `matchmaking`, `correction`, `rating`, `theme` num único deploy. Alternativa (microserviços à imagem do trabalho) rejeitada: pareamento, timer e correção compartilham transação/estado e um deploy só simplifica demo e CI. O mesmo Boot/Java do trabalho reduz atrito de toolchain.

### D-2 Job de correção em tabela no Postgres, não Kafka/Rabbit na v1

`POST submit` grava submissão + `job_correcao(PENDING)` e responde `202`. Worker reclama linhas com `SELECT … FOR UPDATE SKIP LOCKED`, orçamento total de ~60s por avaliação (timeouts por provedor menores), backoff exponencial, teto de tentativas → partida `ERROR` sem ELO. Alternativa rejeitada por ora: broker real — YAGNI até a fila precisar escalar além de um nó; fila em tabela usa a infra que a demo já sobe.

### D-3 Provedores via um `RestClient` OpenAI-compatible por provedor, cadeia configurável

Mesmas bases/env do avaliador (Gemini, OpenRouter `:free`, Groq). Validação do JSON de saída contra DTO tipado (Jackson) antes de normalizar; resposta que não valida conta como falha daquele provedor e avança a cadeia (porta a regra do `avaliacaoUtil` atual). Resilience4j (timeout/retry/circuit-breaker) por provedor. Chaves apenas em variáveis de ambiente do servidor.

### D-4 Timer e verdade de estado no servidor; WebSocket é dica

`partida.deadline_escrita` (timestamptz) decide o fim; cliente só exibe a contagem. Eventos STOMP (`DuelMatched`, `OpponentSubmitted`, `CorrectionStarted`, `DuelFinished`, `DuelCancelled`) são hints — reconexão sempre busca snapshot via `GET /api/duels/{id}`. Rascunho via `PATCH draft` com debounce do cliente; submit exige `Idempotency-Key` com unicidade por `(partida, jogador)`.

### D-5 Matchmaking: Redis sorted set por modalidade, pareamento atômico em Lua

Score = ELO global; janela inicial ±100 expandindo a cada ~10s até ±400; entradas sem heartbeat >90s expurgadas por job. Script Lua remove o par e cria a partida numa única operação (ninguém é pareado duas vezes); se o script falha, os dois voltam à fila. Tema/gênero sorteados após o pareamento. Redis é efêmero: derrubar o Redis perde a fila, nunca uma partida em andamento.

### D-6 ELO clássico + ELO por critério

Global: `E = 1/(1+10^((Rb−Ra)/400))`, `K=24`, resultado pelo percentual do total (anulação = 0). Por critério: mini-duelo C1…C5 com `K=8` sobre pontos normalizados do critério. Rating inicial 1200, exibido como provisório nas 5 primeiras partidas. Toda aplicação grava `elo_historico` (antes/depois) na mesma transação que finaliza a partida; partidas `ERROR`/`CANCELLED`/suspeitas não alteram rating.

### D-7 Anti-cópia v1: Jaccard de 5-grams, só sinalizar

Similaridade entre os dois textos acima do limiar marca a partida como suspeita e suprime a mudança de ELO. Sem punição automática nem nome público — embraces falso-positivo (temas com repertório comum). Embedding pgvector fica para quando houver corpus de textos-modelo.

### D-8 Identidade mínima sem conta (assumido, pendente D1 da spec)

Nickname + token de dispositivo (hash no banco, token só no cliente), rate-limit por jogador. Spring Security/JWT e login social são fatia posterior. Se o autor preferir conta desde já, esta decisão muda sem tocar nas demais capacidades.

## Risks / Trade-offs

- [Nota de IA subjetiva/instável entre provedores] → evidências obrigatórias por critério, normalização determinística da escala da banca, registro de provedor/modelo por avaliação; UI rotula como estimativa.
- [Free tiers limitam/oscilam (429)] → fila de jobs desacopla do submit, circuit-breaker por provedor, testes com provider mock; demo nunca depende de chave real para o caminho de testes.
- [Fila de matchmaking vazia] → sala privada é o caminho principal do MVP; matchmaking só entra na fatia 5.
- [Latência de correção percebida como travamento] → estados `CORRECTING` visíveis via WS + snapshot; métricas de latência por provedor no Actuator.
- [ELO por critério pode confundir o aluno] → fórmula versionada e documentada no módulo `rating`, snapshots permitem recalcular e explicar cada mudança.

## Migration Plan

Projeto greenfield, sem migração de dados. Deploy da demo: `docker compose up` (app + Postgres + Redis) com Flyway aplicando o schema do zero. Rollback = remover a change; nada em produção é afetado.

## Open Questions

- D1 (spec §13): identidade nickname+token vs Spring Security/JWT desde o início — padrão assumido neste desenho: nickname+token (D-8).
- D2 (spec §13): MVP só ENEM (assumido) vs ENEM+UFPR — a infra é genérica por modalidade; entrar UFPR custa banco de temas/gêneros.
- D3: autoria do banco inicial de temas ENEM (originais, sem copiar textos motivadores do INEP).
- D5: no timeout de escrita sem submissão do oponente, corrigir o texto presente sem valer ELO (proposto) vs cancelar a partida.
