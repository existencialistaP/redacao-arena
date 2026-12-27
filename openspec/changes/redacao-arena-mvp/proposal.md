# Proposal

## Why

O `avaliador-redacao` atual corrige uma redação por vez, sem histórico nem engajamento — bom produto solo, portfólio fraco. A oportunidade é transformar a mesma correção (regras ENEM/UFPR transcritas das fontes oficiais, provedores gratuitos com fallback) num jogo multiplayer: duelos cronometrados com matchmaking, ELO por critério e fila assíncrona de IA. É o diferencial técnico demonstrável em entrevista (realtime + concorrência + IA) sem reescrever o domínio que já existe.

## What Changes

- Novo backend Spring Boot 3.3/Java 17 (monolito modular) com Postgres+Flyway como fonte da verdade e Redis efêmero só para fila de matchmaking.
- Duelos por sala privada com código (caminho principal do MVP) e, em fatia posterior, matchmaking por ELO com pareamento atômico.
- Timer de escrita decidido pelo servidor, rascunho salvo no servidor para reconexão, snapshot REST como verdade do estado e eventos WebSocket/STOMP como dica de tempo real.
- Correção por IA assíncrona via job em tabela (`202` no submit, worker dedicado), com a cadeia de provedores do avaliador atual (Gemini → OpenRouter → Groq), JSON inválido tratado como falha do provedor — nunca como nota zero.
- ELO global de pareamento e ELO separado por critério (C1–C5), histórico de partidas e leaderboard simples.
- Anti-cópia v1 por similaridade textual entre os dois textos do duelo, apenas sinalizando a partida suspeita (sem ELO), sem acusação pública.

## Capabilities

### New Capabilities

- `duelo`: partida entre dois jogadores pelo mesmo tema/gênero — sala privada, timer do servidor, rascunho e reconexão, máquina de estados e revelação simultânea do resultado.
- `pareamento`: entrada em duelo sem código — fila por modalidade/nível, pareamento justo sem duplicidade, expiração de quem sai ou cai.
- `correcao-ia`: submissão idempotente, correção assíncrona por IA com fallback de provedores, resultado por critério com evidências, e erro explícito sem nota falsa.
- `classificacao`: ELO global e por critério, rating provisório inicial, histórico auditável de mudanças e leaderboard.

### Modified Capabilities

Nenhuma. Projeto novo; o domínio de regras/provedores é portado do `avaliador-redacao` (Bun/TS), que continua existindo fora deste repo.

## Impact

- **Código:** projeto greenfield em `~/Projetos/redacao-arena` — backend Spring (módulos `player`, `duel`, `matchmaking`, `correction`, `rating`, `theme`) e front mínimo (lobby, editor, resultado). Nenhum código do trabalho (Grappo/busco) é copiado.
- **Dados:** tabelas `jogador`, `tema`, `partida`, `participante`, `submissao`, `avaliacao`, `criterio_resultado`, `elo`, `elo_historico` (+ `job_correcao`); modelo completo na spec de produto.
- **APIs:** REST de config/jogador/duelos/matchmaking/histórico/leaderboard e tópico WebSocket por duelo; contrato detalhado na spec de produto §10.
- **Sistemas externos:** provedores de IA OpenAI-compatible já usados no avaliador (Gemini/OpenRouter/Groq free tiers), com chaves só no servidor.
- **Fora de escopo do MVP:** foto de redação manuscrita, ligas sazonais, bot oponente, login social.
