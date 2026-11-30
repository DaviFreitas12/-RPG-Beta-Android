# 0.10.10 · O nível do mestre chega ao jogador

Item difícil 1 da lista de pendências da 0.10.8 (`docs/roadmap/pendencias.md`).

## O que muda para quem usa
- O mestre sobe, remove ou define o nível de um personagem (aba Campanha ou ficha) e, em até 20 segundos, o jogador recebe: nível, bônus de proficiência e histórico de nível. Ao subir, aparece "Subiu de nível" e o assistente de level up abre. Ao remover, a vida e os pontos de atributo daquele nível saem da ficha do jogador, mesmo já gastos.
- Acabou o pedido errado "Nível: 4 → 3" no relatório do mestre quando o jogador mexe na ficha antes de receber o nível novo.
- Aprovar um pedido que esperava não desfaz mais um nível que o mestre subiu ou removeu nesse meio tempo.

## Como funciona
- O nível, a proficiência e o histórico de nível são **do mestre**. Os dois lados "alinham" a ficha ao nível que o mestre tem (`alignToMaster`):
  - **jogador**: ao receber a linha `LV` na resposta do `PULL` (`SheetSync.applyReply`);
  - **mestre**: ao receber a ficha (`ApprovalHub.receive`) e ao aprovar (`ApprovalHub.approve`).
- Mestre acima: sobem nível e proficiência e entram as entradas de level up ainda não concluídas. Mestre abaixo: o `removeLevel` é aplicado na ficha do jogador, nível por nível. Mesmo nível: nada muda (o jogador pode ter concluído o assistente e esperar aprovação).
- O dado de vida **não** vai na linha `LV`: quem o escolhe é o jogador no assistente, e o mestre o recebe pela aprovação.
- Só em sistemas com regra de nível (D&D 5e e 2024). Nos outros o nível segue livre.

## Rede
`LV|ficha|nível|proficiência|histórico`, uma por ficha do jogador no aparelho do mestre. O histórico é `nível,vida,pontos,feito,nota,atributos` por entrada, separadas por `;`, tudo codificado. Versões antigas ignoram a linha.

## Código
- `engine/MasterLevel.kt` (novo, Kotlin puro): `MasterLevel`, `alignToMaster`, `encodeLevelHistory`/`decodeLevelHistory`, `levelLine`/`parseLevelLine`.
- `engine/SheetApproval.kt`: `PullReply.levels`, `pullReplyLines` e `parsePullReply`.
- `ui/campaign/SheetSync.kt`, `data/ApprovalHub.kt`: ligação dos dois lados.
- Teste novo: `MasterLevelSyncTest` (14 testes): linha da rede, nível 1 a 20 e de volta entre dois aparelhos, remoção com level up ainda sem aprovação, remoção de dois níveis, nível livre sem histórico, ficha atrasada sem pedido de queda de nível.

## Limites conhecidos
- Se o mestre tiver uma entrada de nível **já concluída** que o jogador não tem (só acontece com app reinstalado ou outro aparelho), a ficha do jogador não é alinhada, para não inventar vida e atributos.
- A conferência de regras (item difícil 2) ainda não existe: o mestre continua decidindo sozinho se o level up concluído pelo jogador está certo.
- **Verificação:** a lógica pura (data e engine) foi compilada e executada na JVM: 365 testes, 364 passam. O que falha, `TableTransportTest.reconnectingPlayerDoesNotCountTwice`, falha igual na 0.10.9 original e não tem relação com esta mudança. As telas (Compose) **não** foram compiladas: rode o build no GitHub e teste com dois celulares (mestre sobe, jogador recebe; mestre remove; mestre sobe com o jogador mexendo na ficha).
