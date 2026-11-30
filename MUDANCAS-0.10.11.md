# 0.10.11 · Conferência das regras no celular do mestre

Item difícil 2 da lista de pendências da 0.10.8 (`docs/roadmap/pendencias.md`).

## O que muda para quem usa
- No relatório de cada pedido de aprovação (aba Campanha), linhas de **aviso** aparecem no topo, em vermelho e negrito: "⚠ Atenção: Gasta 29 pontos (limite 27)". O mestre continua aprovando ou recusando como antes; o aviso só mostra o que foge da regra.
- Numa ficha nova, os avisos vêm logo depois da linha "Ficha nova: ...".
- Se uma ficha não tinha nenhuma mudança que precisasse de aprovação, mas fere uma regra (por exemplo, valores de criação mexidos), ela agora vira pedido, só com o aviso.

## O que é conferido (só em D&D 5e e 2024; os outros sistemas são livres)
- **Pontos de compra**: "Gasta X pontos (limite Y)"; valor base fora da faixa; valor fora do array padrão ou da rolagem, conforme o método da campanha.
- **Teto de atributo**: acima de 20, só se o valor mudou (para não repetir o aviso a cada pedido).
- **Valor final contra a criação**: o valor final precisa ser base + bônus + aumentos de nível e do mestre.
- **Ficha nova**: já no nível acima de 1, com histórico de nível ou com concessões do mestre; ou sem a calculadora de criação (se o método não for livre).
- **Nível e histórico**: nível acima do máximo; histórico além do nível, repetido, fora de ordem ou com level up sem concluir no meio; pontos de atributo do nível diferentes da regra; mais pontos gastos que concedidos; vida ganha acima do máximo possível (dado de vida + Constituição).
- **Proficiência**: diferente da esperada para o nível, se mudou.
- **Concessões do mestre**: mais pontos distribuídos que concedidos.

Só se conferem as partes que mudaram em relação à cópia do mestre. As concessões de atributo usadas na conferência são as do mestre (o jogador só traz o progresso).

## Código
- `engine/SheetRules.kt` (novo, Kotlin puro): `ruleWarnings`, `withWarnings`, `isWarningLine`, `WARNING_PREFIX`. Reaproveita `CreationRules` e `LevelRules`.
- `data/ApprovalHub.kt` (`receive`): roda a conferência e junta os avisos ao relatório.
- `ui/campaign/CampaignScreen.kt` (`PendingRequestsCard`): destaque dos avisos.
- Teste novo: `SheetRulesTest` (17 testes).

## Limites conhecidos
- É só aviso: nada é recusado sozinho.
- A vida ganha usa a Constituição atual; se o mestre baixar a Constituição depois do level up, um pedido com esse nível novo pode gerar um aviso a mais.
- Se o método de criação da campanha mudar depois que a ficha foi finalizada, os valores base são conferidos pelo método novo.
- O mestre editar atributo na edição livre da ficha dele não passa por esta conferência (ela vale para fichas que chegam).
- **Verificação:** lógica compilada e executada na JVM (382 testes; o único que falha, `TableTransportTest.reconnectingPlayerDoesNotCountTwice`, falha igual na 0.10.9 original). As telas **não** foram compiladas.
