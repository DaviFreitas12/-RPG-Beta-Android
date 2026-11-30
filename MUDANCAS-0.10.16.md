# 0.10.16 · Características criadas pelo jogador chegam ao mestre

Parte B do item difícil 5 (passo a passo: `RPG-Sombrio-Item-5-Passo-a-Passo.pdf`). A parte A (itens e magias) é a 0.10.15; a parte C (foto) vem na 0.10.17.

## O que o código mostrou (passo B1 do PDF)
As características **não** vão dentro da ficha: a ficha guarda só os ids (`traitIds`) e o texto fica na biblioteca (`TraitEntry`), como nos itens. Por isso elas viajam como na 0.10.15, no campo novo `customTraits` do JSON da ficha (e não numa linha `FTR|...`, que um mestre antigo não entenderia e fecharia a conexão). Nível e classe não concedem características aqui: toda `TraitEntry` nasce na biblioteca, então o "cuidado" do PDF (não relatar o que vem do histórico de nível) não se aplica.

## O que muda para quem usa
- **Criar**: o pedido mostra "Característica criada pelo jogador: Visão Aguçada (Vantagem, 5 pts, Sentidos)", além da linha "Característica nova: Visão Aguçada" que já existia (a ficha ganhou o id).
- **Remover**: "Característica removida: Visão Aguçada" (já existia; passa a mostrar o nome certo quando o mestre tem a característica).
- **Editar**: se o jogador muda uma característica que o mestre já tem, vira pedido mesmo sem outra mudança na ficha, com uma linha por mudança: custo, tipo (vantagem/desvantagem), categoria, sistema, nome ("renomeada para ...") e "texto alterado".
- **Aprovar** grava as criadas na biblioteca (mesmo id não duplica; mesmo nome com conteúdo diferente: as duas ficam e o relatório avisa) e troca a versão do mestre pela editada. **Recusar** descarta.

## Código
- `engine/CustomEntries.kt`: `CustomEntries.traits`; `selectChangedEntries`, `replaceById`; `mergeCustomTraits`, `sameTraitContent`, `traitSummary`, `traitChangeLines`, `traitReportLines`; o limite total é dividido entre itens, magias e características.
- `engine/SheetApproval.kt`: `PendingSheet.newTraits` e `changedTraits`; formato gravado de 14 campos (ainda lê os de 10 e 12).
- `data/SheetModels.kt`: `traitFromJson`, `TraitEntry.toJsonString`, `customTraits` na ficha.
- `data/ApprovalHub.kt`: `receive` separa criadas de editadas comparando com a biblioteca do mestre; `approve` grava e substitui.
- `ui/campaign/SheetSync.kt`: o jogador envia as características que a ficha usa.
- Teste novo: `CustomTraitsTest`.

## Limites conhecidos
- Quem pode editar o quê: se o jogador mandar uma característica com o id de uma do próprio mestre, ela aparece como "editada" no relatório; o mestre vê a mudança e decide. Nada é trocado sem aprovação.
- Itens e magias já aprovados que o jogador edita depois **não** têm esse relatório (só as características). Fica para uma próxima versão, se quiser.
- Remover uma característica da ficha não a apaga da biblioteca do mestre.
- **Verificação:** esta versão **não** foi compilada nem executada (o ambiente não tem o compilador). Rode o build e os testes no GitHub; a leitura de JSON só se confirma no aparelho. Teste em dois celulares: o jogador cria "Visão Aguçada" e a adiciona à ficha, o mestre vê o nome e aprova e ela aparece na biblioteca dele; o jogador muda o custo, o mestre vê "custo 5 → 10", aprova e a biblioteca muda; o jogador remove, o mestre vê a linha de removida; recusar não muda a biblioteca; aprovar duas vezes não duplica.
