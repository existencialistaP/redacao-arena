# Spec Delta

## Purpose

Define como o desempenho nos duelos vira classificação: rating global usado no pareamento, rating separado por critério que alimenta o radar de evolução do aluno, e o registro auditável de cada mudança.

## ADDED Requirements

### Requirement: Rating global da partida
Ao final de uma partida válida, o sistema SHALL atualizar o rating global dos dois jogadores a partir do resultado (vitória, derrota ou empate pelo percentual do total da modalidade), usando a expectativa calculada dos ratings anteriores à partida.

#### Scenario: Vitória de quem tinha rating menor
- **WHEN** um jogador vence uma partida válida contra um oponente de rating maior
- **THEN** o ganho de rating do vencedor é maior que o ganho que teria se também tivesse o rating maior

#### Scenario: Empate
- **WHEN** os dois jogadores terminam com o mesmo percentual de nota
- **THEN** os ratings se movem apenas na direção da expectativa prévia (quem era favorito perde pontos, quem era azarão ganha)

### Requirement: Rating por critério
O sistema SHALL manter, além do global, um rating por critério da modalidade para cada jogador, atualizado comparando o desempenho dos dois naquele critério a cada partida válida.

#### Scenario: Evolução visível por competência
- **WHEN** um jogador supera repetidamente o oponente em coesão (C4) mas perde em argumentação (C3)
- **THEN** seu rating de C4 sobe e o de C3 desce, de forma independente do total da partida

### Requirement: Rating inicial provisório
Jogadores novos SHALL começar com o rating inicial padrão e seus ratings SHALL ser exibidos como provisórios até completar o mínimo de partidas válidas definido.

#### Scenario: Jogador recém-chegado
- **WHEN** um jogador ainda não completou o mínimo de partidas válidas
- **THEN** seu perfil e o leaderboard o marcam como provisório, sem esconder o valor numérico

### Requirement: Efeito nulo em partidas inválidas
Partidas canceladas, com erro de correção ou sinalizadas como suspeitas por similaridade excessiva entre os textos SHALL NOT alterar ratings. Um texto anulado em partida válida conta como nota zero para fins de resultado.

#### Scenario: Correção indisponível
- **WHEN** uma partida termina em erro de correção
- **THEN** os ratings de ambos permanecem exatamente como antes da partida

#### Scenario: Um texto anulado
- **WHEN** um texto é anulado pelas regras da banca e o outro não
- **THEN** o jogador não anulado vence a partida para fins de rating

### Requirement: Histórico auditável e ranking
Toda mudança de rating SHALL ser registrada com valores anterior e posterior do jogador e da partida que a causou. O sistema SHALL expor um ranking dos jogadores por modalidade, respeitando a marcação provisória.

#### Scenario: Auditoria de uma partida antiga
- **WHEN** um jogador consulta seu histórico
- **THEN** ele consegue ver, para cada partida, quanto seu rating global e por critério mudaram e por quê (vitória, derrota ou empate)
