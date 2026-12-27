# Tasks

Cada tarefa declara como verificar o feito (teste, comando ou comportamento observável). Um arquivo pertence a um único writer por fatia.

## 1. Fundação

- [x] 1.1 Scaffold Spring Boot 3.3/Java 17/Maven com Web, WebSocket, Data JPA, Flyway, Redis, Actuator e Resilience4j; verificação: `docker compose up` sobe app+Postgres+Redis e `/actuator/health` responde UP
- [x] 1.2 Portar as regras das modalidades (ENEM C1–C5 0–1000, UFPR 15/25 critérios a–f, Livre 100) de `avaliador-redacao/src/regras.ts` para enum/config versionado, com a normalização de escala do `avaliacao.ts`; verificação: testes unitários das três modalidades passam (anulação, total UFPR por linhas, tetos por critério)
- [x] 1.3 `GET /api/config` no mesmo formato do avaliador atual; verificação: contrato testado contra fixture com modalidades, critérios, gêneros e provedores
- [x] 1.4 Migrations Flyway das tabelas da spec (`jogador`, `tema`, `partida`, `participante`, `submissao`, `avaliacao`, `criterio_resultado`, `elo`, `elo_historico`, `job_correcao`); verificação: contexto sobe do zero com Testcontainers e schema confere com a spec

## 2. Identidade e sala privada (duelo)

- [ ] 2.1 Criar jogador por nickname com token de dispositivo (hash no banco) e resolução do jogador atual nas requests; verificação: IT cria jogador, rejeita nickname duplicado ignorando caixa, e identifica o mesmo jogador numa segunda request (pressupõe D1 — reverter aqui se o autor preferir JWT)
- [ ] 2.2 Criar sala privada com código único e entrada do segundo jogador; verificação: IT do ciclo criar→entrar→cheia rejeita terceiro e código inválido
- [ ] 2.3 Sorteio de tema/gênero ao fechar a dupla e máquina de estados da partida (`WAITING_OPPONENT`, `WRITING`, …); verificação: testes da máquina de estados incluindo abandono→`CANCELLED` sem efeito em rating
- [ ] 2.4 Timer do servidor com deadline persistido, expiração por scheduler e rejeição de submit fora do prazo (+2s); verificação: teste com relógio controlado cobre prazo estourando e submit atrasado usando rascunho salvo

## 3. Escrita, rascunho e tempo real

- [ ] 3.1 `PATCH draft` com salvamento do rascunho e contagem de linhas no servidor; verificação: IT persiste rascunho e snapshot após reconexão mostra o mesmo texto
- [ ] 3.2 Snapshot `GET /api/duels/{id}` completo e suficiente para reconstruir o estado sem eventos WS; verificação: teste do snapshot em cada estado da partida
- [ ] 3.3 Eventos STOMP por duelo (`DuelMatched`, `OpponentSubmitted`, `CorrectionStarted`, `DuelFinished`, `DuelCancelled`); verificação: IT com dois clientes WS recebe a sequência esperada sem vazar texto/nota antes da hora
- [ ] 3.4 Front mínimo: lobby de sala, editor com timer e tela de resultado; verificação: roteiro manual em dois navegadores completa um duelo só com rascunhos (correção mockada)

## 4. Correção por IA (`correcao-ia`)

- [ ] 4.1 `POST submit` idempotente (`Idempotency-Key`, unicidade por partida+jogador) respondendo `202` e enfileirando job; verificação: IT envia duas vezes com a mesma chave e mantém uma submissão e um job
- [ ] 4.2 Worker de correção com `FOR UPDATE SKIP LOCKED`, orçamento de tentativas/backoff e registro de provedor/modelo/latência; verificação: IT com dois workers concorrentes processa cada job uma única vez
- [ ] 4.3 Cliente OpenAI-compatible por provedor (Gemini/OpenRouter/Groq) com a cadeia de fallback e validação estrita do JSON de saída (DTO); verificação: testes de contrato com servidor mock — 429/5xx/timeout e JSON inválido avançam a cadeia, e nenhum deles vira nota zero
- [ ] 4.4 Normalização do resultado na escala da banca (critérios, anulação, evidências) e gravação de `avaliacao`/`criterio_resultado`; verificação: fixtures do avaliador atual geram o mesmo resultado normalizado esperado
- [ ] 4.5 Fechamento da partida só quando as duas correções terminam (revelação simultânea) e caminho de erro sem ELO; verificação: IT cobre revelação simultânea e esgotamento da cadeia marcando `ERROR` com ratings intactos

## 5. Classificação (`classificacao`)

- [ ] 5.1 Serviço de ELO global (`K=24`) e por critério (`K=8`), inicial 1200 e provisório nas 5 primeiras; verificação: testes unitários de vitória do azarão, empate, anulação e critério independente
- [ ] 5.2 Aplicação transacional do ELO ao finalizar a partida com snapshot em `elo_historico`, ignorando `ERROR`/`CANCELLED`/suspeitas; verificação: IT confere antes/depois e a ausência de mudança nos caminhos inválidos
- [ ] 5.3 Histórico do jogador e `GET /api/leaderboard?modalidade=`; verificação: IT lista partidas com deltas e o ranking respeita a marcação provisória
- [ ] 5.4 Anti-cópia v1 por Jaccard de 5-grams entre os textos do duelo, marcando suspeita sem mexer em rating; verificação: testes unitários com textos idênticos, parecidos e distintos

## 6. Matchmaking (`pareamento`)

- [ ] 6.1 Endpoints de entrada/saída da fila com heartbeat e expurgo de entradas velhas; verificação: IT entra, sai e confirma ausência de pareamento; entrada sem heartbeat some após o limite
- [ ] 6.2 Pareamento atômico em Lua (sorted set por modalidade, janela ±100 expandindo ~10s até ±400); verificação: IT concorrente com N jogadores garante exatamente uma partida por jogador
- [ ] 6.3 Criação da partida a partir do pareamento com tema único sorteado e evento `DuelMatched` para os dois; verificação: IT em dois jogadores completa o fluxo da fila até `WRITING`

## 7. Fechamento do MVP

- [ ] 7.1 Métricas (fila, latência de correção por provedor, duelos/min) e logs correlacionados por partida; verificação: `/actuator/metrics` expõe as séries após um duelo completo
- [ ] 7.2 CI com build+testes (Testcontainers) e `docker compose` de demo; verificação: pipeline verde e `docker compose up` do zero reproduz a demo
- [ ] 7.3 README com diagrama, roteiro de demo em dois navegadores (incluindo queda de conexão) e bullets de CV derivados do que foi entregue; verificação: roteiro executado do zero seguindo só o README

## Workflow follow-up

- Validar a change (`openspec validate redacao-arena-mvp --strict`) antes do apply e arquivá-la ao concluir o MVP.
