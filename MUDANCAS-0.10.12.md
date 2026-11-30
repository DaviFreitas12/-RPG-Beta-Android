# 0.10.12 · A campanha acompanha o mestre e a mesa já vem preenchida

Item difícil 3 da lista de pendências da 0.10.8 (`docs/roadmap/pendencias.md`), em parte.

## O que muda para quem usa
- **Campanha sempre em dia.** Se o mestre muda o nome, a descrição, o sistema ou os métodos de criação e de vida da campanha, o jogador recebe na consulta de 20 s (a mesma do nível e dos pedidos). Antes só atualizava ao entrar de novo. A campanha ativa do jogador não muda, nem o que é só do aparelho dele (arquivada).
- **Mesa já preenchida.** Na aba Mesa, para um personagem que está numa campanha em que o jogador entrou, o endereço e o código vêm da entrada na campanha (o código de convite da campanha é o da mesa). É só tocar em "Entrar na mesa".

## Rede
Resposta do `PULL` começa com a linha `CAMP|id|nome|descrição|sistema|idDoMestre|criação|vida` (a mesma que já existia na entrada). Versões antigas ignoram.

## Código
- `data/CampaignRules.kt`: `refreshFromMaster` (puro). `data/CampaignStore.kt`: `refreshRemote` (não ativa nem cria campanha).
- `engine/SheetApproval.kt`: `PullReply.campaign`, `pullReplyLines(..., campaign)` e `parsePullReply`. `data/ApprovalHub.kt`: `pullReply(prefs, userId, campaignId)`.
- `ui/combat/TableSession.kt` (passa o id da campanha), `ui/campaign/SheetSync.kt` (aplica), `ui/campaign/CampaignScreen.kt` (recarrega a lista), `ui/combat/TableLinkScreen.kt` (preenche endereço e código).
- Teste novo: `CampaignRefreshTest` (7). Teste corrigido: `TableTransportTest.reconnectingPlayerDoesNotCountTwice` (o jogador que reconecta agora usa a senha pessoal da primeira entrada, como o app faz).

## O que ficou de fora do plano original (decisão aberta)
- **Conectar na mesa sozinho ao entrar na campanha**: não foi feito. A mesa precisa de um personagem escolhido e de uma iniciativa, e o jogador pode entrar na campanha antes de ter personagem. Fica a um toque na aba Mesa.
- **Reconectar sozinho ao abrir o app**: não foi feito. Com a mesa fechada o app ficaria tentando para sempre (e com o aviso fixo na barra). Precisa de um limite de tentativas antes.
- **Uma senha só**: foram mantidas as duas (a da luta e a da campanha), guardadas à parte.
- Ao trocar o **sistema** da campanha, as fichas que o jogador já tem não mudam de sistema sozinhas.

## Verificação
Lógica compilada e executada na JVM: 390 testes, todos passam. As telas (Compose) **não** foram compiladas: rode o build no GitHub. Teste em dois celulares: o mestre renomeia a campanha e em até 20 s o jogador vê o nome novo; o jogador abre a aba Mesa e encontra endereço e código preenchidos.
