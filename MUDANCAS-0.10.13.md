# 0.10.13 · A vida volta certa depois da luta

Item difícil 4 da lista de pendências da 0.10.8 (`docs/roadmap/pendencias.md`).

## O defeito
Durante a luta, o mestre tira vida do personagem e a ficha dele (no aparelho do mestre) acompanha. O jogador não recebia isso: a ficha dele continuava com a vida cheia. Quando ele mexia em qualquer coisa, a ficha cheia ia ao mestre e **apagava o dano** (e as condições) também dentro da luta.

## A regra
Estado ao vivo = PV atuais, PV temporários, salvaguardas contra a morte e condições.
- **Durante a luta** (o personagem está na lista de combate do mestre): vale o do mestre. A vida que vem na ficha do jogador é ignorada; o resto da ficha entra normalmente.
- **Fora da luta**: vale o que o jogador mandou (poção, descanso), como antes.
- **O jogador recebe** o estado do mestre na consulta de 20 s (linha `LS`) e, ao fim da luta, a vida final. Só aplica se a ficha dele não tem alteração ainda não enviada, para a resposta não apagar uma cura que ele acabou de fazer.
- Ao **aprovar** um pedido que esperava, vale a mesma regra (a vida do pedido não desfaz o dano que aconteceu depois).

## Rede
`LS|ficha|PV|PVtemp|sucessos|falhas|condições`, uma por ficha do jogador no aparelho do mestre. PV vazio = o sistema não tem recurso de vida. Versões antigas ignoram.

## Código
- `engine/LiveState.kt` (novo, Kotlin puro): `LiveState`, `liveStateOf`, `withLiveState`, `resolveLive` (lado do mestre), `adoptMasterLive` (lado do jogador), `liveLine`/`parseLiveLine`.
- `engine/SheetApproval.kt`: `PullReply.live`, `pullReplyLines(..., hpKeyOf)`, `parsePullReply`.
- `data/ApprovalHub.kt`: usa `resolveLive` em `receive` e `approve`; `hpKeyOf` (recurso de vida do sistema) e `inCombat` (personagem na lista de combate).
- `ui/campaign/SheetSync.kt`: aplica o estado do mestre em `applyReply`.
- Teste novo: `LiveStateTest` (12 testes), incluindo uma luta inteira entre os dois aparelhos.

## Limites conhecidos
- "Em luta" = o personagem está na lista de combate do mestre. Se o mestre terminar a sessão sem tocar em **Encerrar combate**, a vida do jogador continua sendo ignorada pelo mestre e o jogador continua recebendo a do mestre. Encerre o combate ao fim de cada luta.
- Uma cura que o jogador fizer na própria ficha **durante** a luta é descartada (na luta quem manda é o mestre); ele deve pedir ao mestre pela mesa (o toque de PV na mesa já existe).
- O máximo de PV não faz parte disso (muda por nível e por pedido de aprovação).
- A duração (rodadas) das condições existe só no combate e não vai ao jogador.
- **Verificação:** lógica compilada e executada na JVM (402 testes, todos passam). O que muda na tela (`SheetSync.applyReply`) **não** foi compilado. Teste em dois celulares: o mestre tira PV do jogador na luta; o jogador mexe na CA da ficha e envia; os PV do mestre não voltam ao máximo, e em até 20 s a ficha do jogador mostra a vida da luta. Depois de **Encerrar combate**, uma cura feita pelo jogador chega ao mestre.
