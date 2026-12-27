# Spec Delta

## Purpose

Define o contrato da correção por IA: submissão idempotente e assíncrona dos dois textos, resultado por critério com evidências, uso de múltiplos provedores com fallback e a regra de nunca inventar nota a partir de resposta inutilizável.

## ADDED Requirements

### Requirement: Submissão idempotente e assíncrona
O envio do texto final SHALL ser idempotente por jogador na partida (repetir o mesmo envio não cria submissão duplicada nem dispara nova correção) e SHALL ser aceito sem esperar a correção, que ocorre em segundo plano.

#### Scenario: Duplo envio acidental
- **WHEN** o mesmo jogador envia o texto duas vezes (duplo clique, retry de rede)
- **THEN** existe uma única submissão válida dele na partida e uma única correção associada

#### Scenario: Oponente ainda escrevendo
- **WHEN** um jogador envia enquanto o outro ainda está na escrita
- **THEN** o envio é confirmado de imediato, o oponente continua escrevendo até o seu envio ou o prazo, e nenhum texto é revelado

### Requirement: Resultado por critério com evidências
Cada correção SHALL apresentar, por critério da modalidade, nota, justificativa, evidências textuais do próprio texto e orientação de melhoria, além de total, situação de anulação com motivos quando aplicável, e diagnóstico geral. A nota SHALL ser apresentada como estimativa da IA, não como nota oficial da banca.

#### Scenario: Correção concluída dos dois textos
- **WHEN** as duas correções terminam
- **THEN** ambos os jogadores veem simultaneamente o resultado completo dos dois, com notas por critério e trechos evidenciados de cada texto

#### Scenario: Texto anulado pelas regras da banca
- **WHEN** a correção identifica motivo de anulação (ex.: fuga total ao tema, texto insuficiente)
- **THEN** o resultado registra a anulação e seus motivos, e a nota do texto é zero

### Requirement: Fallback de provedores sem nota falsa
Se um provedor falhar (indisponibilidade, limite, tempo esgotado) ou devolver resposta sem os critérios exigidos, o sistema SHALL tentar o próximo provedor da cadeia configurada. Uma resposta inutilizável SHALL ser tratada como falha do provedor, nunca convertida em nota zero do aluno.

#### Scenario: Primeiro provedor fora do ar
- **WHEN** o provedor preferido falha durante a correção
- **THEN** a correção é concluída por outro provedor e o resultado registra qual provedor e modelo corrigiram

#### Scenario: Resposta sem critérios
- **WHEN** um provedor devolve texto ou JSON sem os critérios pedidos
- **THEN** aquela resposta é descartada como falha e a cadeia tenta o provedor seguinte

### Requirement: Erro explícito sem efeito colateral
Se todos os provedores falharem após as retentativas, a correção SHALL ser marcada como indisponível, a partida SHALL terminar em erro de correção e nenhum rating SHALL ser alterado por causa dela.

#### Scenario: Cadeia de provedores esgotada
- **WHEN** nenhum provedor produz correção válida dentro do orçamento de tentativas
- **THEN** os jogadores veem que a correção está indisponível (sem notas inventadas) e seus ratings permanecem inalterados

### Requirement: Revelação simultânea
Nenhum texto ou nota de um jogador SHALL ser visível ao oponente antes de os dois resultados estarem prontos ou de a partida terminar por outro motivo que não exponha correções parciais.

#### Scenario: Um termina antes do outro
- **WHEN** a correção de um jogador termina enquanto a do outro ainda está em andamento
- **THEN** nenhum dos dois vê notas até as duas correções terminarem
