# 0.10.15 · Itens e magias criados pelo jogador chegam ao mestre

Parte A do item difícil 5 (passo a passo: `RPG-Sombrio-Item-5-Passo-a-Passo.pdf`). Partes B (características) e C (foto) vêm nas 0.10.16 e 0.10.17.

## O que muda para quem usa
- **O pedido de aprovação mostra o que o jogador criou**: "Novo item: Espada de Prata (1d8 cortante)" e "Nova magia: Bola Sombria (Nível 2, Evocação)". A linha "Item novo: Espada de Prata (x1)" (inventário) também passa a mostrar o nome em vez de "item desconhecido".
- **Aprovar** grava o item ou a magia na biblioteca do mestre. Aprovar de novo não duplica (mesmo id). Se a biblioteca já tem algo com o mesmo nome e conteúdo diferente, os dois ficam e o relatório avisa ("Atenção: já existe um item chamado ...").
- **Recusar** descarta o que veio no pedido. A ficha do jogador continua com o item (para o mestre ele segue "não aprovado", como o resto).
- Itens e magias que já vêm no app (`demo-...`) não são enviados.

## Como viaja (diferença em relação ao PDF)
O PDF previa linhas novas `ITM|id|json` e `SPL|id|json` na conversa. O mestre de versão antiga **fecha a conexão** ao ler uma linha que não conhece, então o envio da ficha falharia até todos atualizarem. Por isso o que o jogador criou vai **dentro do JSON da própria ficha**, nos campos `customItems` e `customSpells` (listas de textos JSON, um por item ou magia). Versões antigas leem a ficha pelos campos que conhecem e ignoram estes: não quebra, só não mostra o nome até o mestre atualizar. A ficha e o que ela criou chegam juntos, numa mensagem só.

## Código
- `engine/CustomEntries.kt` (novo, Kotlin puro): limites de tamanho, escolha do que é novo, junção sem duplicar, linhas do relatório.
- `engine/SheetApproval.kt`: `PendingSheet` ganha `newItems` e `newSpells`; o formato gravado passa de 10 para 12 campos e ainda lê o de 10.
- `data/SheetModels.kt`: `itemFromJson`, `spellFromJson`, `toJsonStringWithCustom`, `customEntriesFromSheetJson`.
- `data/ApprovalHub.kt`: `receive` guarda no pedido (sem tocar na biblioteca) e acrescenta as linhas; `approve` grava; `reject` não muda (o pedido leva tudo embora).
- `ui/campaign/SheetSync.kt`: o jogador junta os itens e magias que a ficha usa e que não são do app; a impressão digital do envio passa a incluí-los. `ui/combat/TableSession.kt`: repassa ao `receive`.
- Teste novo: `CustomEntriesTest`.

## Limites conhecidos
- Só vale o que a ficha **usa**: item no inventário, magia na lista de magias. Um item criado e não usado não é enviado.
- Se o jogador **editar depois** um item que o mestre já aprovou (mesmo id), a mudança não chega: o mestre mantém o que aprovou. Corrigir isso pede um relatório de "item alterado" (fica para depois).
- O item aprovado entra na biblioteca com o mesmo id do jogador; o mesmo nome e conteúdo sob outro id também entra (senão a ficha voltaria a mostrar "item desconhecido"), sem aviso.
- Itens acima de 8 KB, além de 20 por ficha ou de 80 KB no total são ignorados em silêncio.
- **Verificação:** esta versão **não** foi compilada nem executada (o ambiente em que foi escrita não tem o compilador). Rode o build e os testes no GitHub. A leitura de JSON (`org.json`) só se confirma no aparelho: os testes usam um leitor de mentira. Teste em dois celulares: o jogador cria "Espada de Prata" e a equipa; o mestre vê o pedido com o nome e o resumo; aprova; a espada aparece na biblioteca do mestre e no ataque em combate; o jogador cria outra e o mestre recusa: nada entra na biblioteca; aprova duas vezes: uma cópia só.
