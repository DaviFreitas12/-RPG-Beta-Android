# 0.10.9 · Pendências pequenas da 0.10.8

Primeira rodada de correções depois da conferência dos dois planos (campanhas e multijogador). Só mudanças pequenas; as mecânicas difíceis (nível do mestre chegando ao jogador, revalidação de regras, entrada única, vida, itens do jogador) ficam para as próximas versões. **Todos os celulares precisam estar nesta versão**, e **quem já tinha entrado na campanha precisa entrar de novo** (ver 1).

## 1. Senha pessoal também na campanha
- Na 0.10.8 a senha protegia só a luta. O envio de fichas e a consulta do estado dos pedidos conferiam apenas o código da mesa e o id do aparelho, e o id do mestre vai a todos os jogadores na linha da campanha: um jogador mal-intencionado poderia mandar ficha "como o mestre".
- Agora, ao **entrar na campanha**, o mestre cadastra o jogador e devolve uma senha (`TOKEN|senha`), que o app guarda. O **envio** e a **consulta** de fichas só valem com ela. Ninguém digita nada.
- Quem já entrou na 0.10.8 (ou antes) ainda não tem senha: **Campanha > Entrar em campanha** de novo, com o mesmo endereço e código. O envio manual avisa "o código ou a senha mudou. Entre de novo na campanha".
- Quem tenta entrar de novo com o mesmo id mas sem a senha recebe "este jogador já entrou na campanha por outro aparelho". Celular novo ou app reinstalado gera um id novo, então entra como jogador novo (as fichas antigas ficam com o id antigo).
- As senhas ficam no aparelho do mestre por código de campanha e valem de uma sessão para a outra; numa mesa avulsa recomeçam.
- Rede: `JOINC` ganhou o campo da senha, e a resposta tem uma linha `TOKEN|senha` depois de `CAMP|...`; `SHEET` e `PULL` também ganharam o campo. Recusas: `DENIED|ocupado` (entrada) e `DENIED|senha` (envio e consulta).

## 2. Notificação de pedidos para o mestre
- Quando chega um pedido de ficha, além da vibração, o mestre recebe uma notificação comum "N pedidos de ficha esperando" (canal próprio "Pedidos de ficha"). Ela se atualiza a cada decisão e some quando não sobra nenhum pedido.
- Ao abrir a mesa, os pedidos que ficaram esperando de uma sessão anterior voltam a aparecer na notificação.
- Sem a permissão de notificações (Android 13+) a notificação simplesmente não aparece; o resto funciona igual.

## 3. Histórico de nível no relatório
- O histórico de nível (o registro do que cada nível concedeu, que torna o "remover nível" exato) agora entra nas mudanças que precisam de aprovação: o relatório mostra "Histórico de nível alterado".

## 4. Documentos
- `README.md` (versão e funcionalidades), `docs/roadmap/pendencias.md` (estado na 0.10.9 e o que falta) e `docs/roadmap/PLANO-MULTIJOGADOR-0.10.8.pdf` (novo).

## Código
- `engine/TableSync.kt`: campo `token` em `JoinCampaign`, `PushSheet` e `Pull`.
- `engine/PlayerTokens.kt`: `verify` (confere sem cadastrar).
- `engine/TableTransport.kt`: `TableHost(userTokens = ...)`; `requestCampaign` lê a linha `TOKEN`; `pushSheets` e `pullSheetStatus` aceitam `token`.
- `ui/combat/TableSession.kt`, `TableService.kt`, `ui/campaign/CampaignScreen.kt`, `ui/campaign/SheetSync.kt`: ligação da senha e da notificação.
- `engine/SheetApproval.kt`: histórico de nível.

## Testes novos
`UserTokensTest` (linhas na rede, `verify`, entrada com e sem senha, envio e consulta com senha certa, errada, ausente e com o id do mestre) e `levelHistoryChangeNeedsApproval` em `SheetApprovalTest`.

## Limites conhecidos
- **Nada foi compilado nem rodado** nesta análise (sem Gradle nem Android SDK). Rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso) e passe pelo fluxo em dois celulares: entrar na campanha, mandar uma ficha, aprovar, vibrar e notificar.
- Não existe "Liberar de novo" para a senha da campanha: se um id ficar preso, é preciso apagar a entrada pelo aparelho do mestre (ainda não há botão para isso).
- Os itens difíceis da lista de pendências continuam como estavam.
