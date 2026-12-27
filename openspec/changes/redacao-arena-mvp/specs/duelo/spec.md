# Spec Delta

## Purpose

Define a partida de duelo entre dois jogadores: como ela nasce (sala privada), como o tempo de escrita é controlado pelo servidor, como o texto sobrevive a desconexões e quando o resultado pode ser revelado.

## ADDED Requirements

### Requirement: Sala privada de duelo
Um jogador SHALL conseguir criar uma sala privada recebendo um código único, e um segundo jogador SHALL conseguir entrar nela com o código. A partida SHALL exigir exatamente dois jogadores para começar a escrita.

#### Scenario: Criar e entrar numa sala
- **WHEN** um jogador cria a sala e outro entra com o código válido
- **THEN** a partida sai de aguardando oponente para escrita, com o mesmo tema e gênero atribuídos aos dois jogadores

#### Scenario: Código inválido ou sala cheia
- **WHEN** um jogador informa um código inexistente ou de uma partida que já tem dois jogadores
- **THEN** a entrada é recusada sem criar terceira vaga nem alterar a partida existente

### Requirement: Timer de escrita autoritativo
O servidor SHALL registrar o instante final da escrita no início da partida e rejeitar submissões recebidas após esse instante (tolerância máxima de 2s). O cliente SHALL apenas exibir a contagem regressiva a partir do prazo informado pelo servidor.

#### Scenario: O prazo expira durante a escrita
- **WHEN** o instante final chega sem submissão de um jogador
- **THEN** a escrita desse jogador é encerrada com o rascunho salvo e a partida avança para correção

#### Scenario: Submissão atrasada
- **WHEN** um jogador envia o texto depois do prazo (além da tolerância)
- **THEN** o envio é recusado e o texto considerado é o rascunho salvo anteriormente

### Requirement: Rascunho contínuo e reconexão
O sistema SHALL salvar o rascunho do jogador durante a escrita e SHALL permitir que ele reconecte (inclusive de outro navegador com suas credenciais) continuando do texto já salvo, dentro do prazo restante.

#### Scenario: Queda de conexão no meio da escrita
- **WHEN** um jogador perde a conexão e volta antes do prazo
- **THEN** ele vê o próprio rascunho preservado e o tempo restante real da partida

### Requirement: Snapshot como fonte da verdade do estado
O estado completo de uma partida SHALL ser obtido pelo servidor a qualquer momento (consulta de snapshot), independentemente de eventos em tempo real terem sido recebidos pelo cliente.

#### Scenario: Cliente perde eventos em tempo real
- **WHEN** um jogador reconecta após perder eventos da partida
- **THEN** o cliente reconstrói o estado atual apenas com o snapshot, sem depender de eventos antigos

### Requirement: Estados da partida e cancelamento
A partida SHALL seguir os estados aguardando oponente, escrita, correção, finalizada, cancelada e erro de correção. Abandono do oponente antes da própria submissão SHALL cancelar a partida sem alterar classificação dos jogadores.

#### Scenario: Oponente abandona antes de enviar
- **WHEN** um dos jogadores sai da partida durante a escrita sem ter enviado o texto
- **THEN** a partida é cancelada, o outro jogador é avisado e nenhum rating é alterado
