# Spec Delta

## Purpose

Define como dois jogadores que buscam um duelo entram numa partida sem código: fila por modalidade e nível, pareamento justo e único, e saída limpa de quem desiste ou cai no meio do caminho.

## ADDED Requirements

### Requirement: Entrada e saída da fila
Um jogador SHALL entrar na fila de uma modalidade informando seu identificador, e SHALL poder sair a qualquer momento antes de ser pareado. Entradas cuja presença não é renovada SHALL ser removidas automaticamente após o limite de inatividade.

#### Scenario: Jogador desiste da fila
- **WHEN** um jogador solicita a saída antes de ser pareado
- **THEN** ele não é mais considerado para pareamento e nenhum oponente é afetado

#### Scenario: Jogador some no meio da fila
- **WHEN** um jogador para de renovar a presença além do limite configurado
- **THEN** a entrada dele é removida e ele nunca é pareado a partir dela

### Requirement: Pareamento por nível com janela crescente
O pareamento SHALL preferir adversários de rating global próximo dentro da mesma modalidade, ampliando gradualmente a faixa aceitável de diferença enquanto o jogador espera.

#### Scenario: Dois jogadores de nível próximo na fila
- **WHEN** dois jogadores da mesma modalidade aguardam com ratings dentro da janela inicial um do outro
- **THEN** eles são pareados entre si, e não com jogadores distantes que também aguardam

#### Scenario: Espera longa amplia a busca
- **WHEN** um jogador aguarda além da janela inicial sem pareamento
- **THEN** a faixa de diferença aceitável aumenta em passos até o teto configurado

### Requirement: Pareamento único e atômico
Um jogador SHALL participar de no máximo uma partida originada da fila, e dois jogadores SHALL ser retirados da fila de forma indivisível ao serem pareados — sob concorrência, nenhum jogador pode cair em duas partidas.

#### Scenario: Pareamento concorrente
- **WHEN** vários jogadores entram na fila ao mesmo tempo e múltiplos pareamentos são possíveis
- **THEN** cada jogador aparece em exatamente uma partida e ninguém fica pareado consigo mesmo nem com quem já está em outra partida

### Requirement: Tema comum sorteado após o pareamento
Após o pareamento, o sistema SHALL sortear um único tema do gênero escolhido para a modalidade e atribuí-lo aos dois jogadores da partida.

#### Scenario: Partida criada pela fila
- **WHEN** um pareamento é concluído
- **THEN** os dois jogadores recebem o mesmo tema e o mesmo prazo de escrita
