# 0.10.14 · O jogador entra na mesa sozinho

Fecha o item difícil 3 da lista de pendências da 0.10.8 (`docs/roadmap/pendencias.md`). Na 0.10.12 vieram a campanha em dia e o endereço e código preenchidos; aqui vem a entrada na mesa sem tocar em nada.

## O que muda para quem usa
- **Entra sozinho.** Quem entrou numa campanha entra na mesa dela quando o mestre a abre. O app descobre que a mesa abriu pela consulta de 20 s (a mesma do nível, da vida e dos pedidos): se o mestre responde, a mesa está aberta, e o app conecta. Com a mesa fechada nada é tentado, então não há laço de tentativas gastando bateria.
- **Também ao abrir o app**: a primeira consulta acontece 5 s depois de abrir.
- **Qual personagem**: o último que o jogador levou à mesa; se não houve, o único personagem dele na campanha. Com vários personagens e nenhum levado antes, ele toca em "Entrar na mesa" uma vez (a escolha fica lembrada).
- **Iniciativa**: entra zerada ("INI ?"). O dado é físico e o mestre digita o resultado, como já era.
- **Sair de propósito** (botão "Sair da mesa" na tela ou no aviso da barra) desliga a entrada automática dessa campanha, até o jogador tocar em "Entrar na mesa". Ser recusado (código errado, personagem em uso) também desliga.
- **Não troca a campanha ativa**: a entrada automática só atualiza a campanha (nome, regras), sem ativá-la; quem tem mais de uma campanha continua na que escolheu.
- Entrar na campanha pelo diálogo já liga a entrada automática e, se há personagem nela, entra na mesa na hora.

## Código
- `engine/AutoJoin.kt` (novo, Kotlin puro): `planAutoJoin` decide se, para onde e com quem entrar.
- `ui/combat/TableSession.kt`: `autoJoin`, `leave`, `setAutoJoin`; `join(..., campaignId, auto)` lembra o personagem e religa a entrada automática; recusa desliga.
- `ui/campaign/SheetSync.kt`: depois de a consulta responder, tenta `autoJoin`. `ui/campaign/CampaignScreen.kt`: liga ao entrar na campanha. `ui/combat/TableLinkScreen.kt` e `TableService.kt`: "Sair da mesa" usa `leave`.
- Teste novo: `AutoJoinTest` (11 testes).

## Limites conhecidos
- Se o mestre fechar a mesa com o jogador conectado, o app continua tentando voltar sozinho (comportamento antigo da conexão), até o jogador sair da mesa.
- Pode levar até 20 s entre o mestre abrir a mesa e o jogador entrar (é o intervalo da consulta).
- Com dois aparelhos do mesmo jogador, o segundo a tentar é recusado (personagem em uso) e a entrada automática dele desliga.
- Continuam duas senhas (a da luta e a da campanha), guardadas à parte.
- **Verificação:** lógica compilada e executada na JVM (413 testes, todos passam). `TableSession`, `SheetSync`, `CampaignScreen` e `TableLinkScreen` **não** foram compilados: rode o build no GitHub. Teste em dois celulares: o jogador entra na campanha, o mestre abre a mesa, e em até 20 s o jogador aparece conectado e na ordem de iniciativa; o jogador toca em "Sair da mesa" e não volta sozinho; fecha e reabre o app e ainda não volta; toca em "Entrar na mesa" e passa a voltar sozinho de novo.
