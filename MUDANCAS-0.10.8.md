# 0.10.8 · Mesa mais segura, mesa em segundo plano e aprovação de fichas

Três mudanças no multijogador. **Todos os celulares da mesa precisam estar nesta versão**: o formato de entrada na mesa mudou, e um app antigo não consegue mais entrar.

## 1. Senha pessoal de cada jogador
- Na primeira entrada na mesa, o mestre gera uma senha para o jogador, e o app dele a guarda (ninguém digita nada). Sem a senha certa, ninguém assume aquele jogador.
- Um jogador só controla o personagem cujo id é o da própria ficha. Monstros, e personagens que o mestre colocou na luta e ninguém assumiu, não podem ser controlados por jogadores, mesmo que conheçam o id (que vai no retrato da luta).
- Quem perder a senha (celular novo, dados do app apagados) fica barrado com a mensagem "Este personagem já está em uso por outro aparelho". O mestre toca em **Liberar de novo** ao lado do nome do jogador (na tela da mesa) e o jogador entra de novo.
- Em campanha as senhas valem de uma sessão para a outra (o código da mesa é o mesmo). Numa mesa avulsa o código muda a cada abertura, então as senhas recomeçam.
- Rede: `HELLO` ganhou o campo da senha; `WELCOME|senha`; recusa `DENIED|ocupado`.

## 2. Mesa conectada com o app em segundo plano
- Enquanto a mesa está aberta (mestre) ou conectada (jogador), roda um **serviço em primeiro plano** com o aviso fixo "Mesa conectada" na barra de notificações (exigência do Android). O botão do aviso fecha a mesa ou sai dela.
- O serviço segura a CPU e o Wi-Fi acordados (a trava de CPU se solta sozinha depois de 12 h). A tela **não** fica mais ligada o tempo todo.
- Android 13 ou mais novo: o app pede permissão para mostrar o aviso. Se negar, a mesa funciona do mesmo jeito.
- A tela da mesa tem o botão **Abrir ajustes de bateria**: alguns celulares (Xiaomi, Samsung etc.) matam apps em segundo plano mesmo assim, e é preciso tirar o app da economia de bateria.
- Limites: se o app for fechado à força, ou o Android matar o processo, a mesa cai. A conexão vive dentro do app, então o serviço não reinicia sozinho.

## 3. Ficha com aprovação do mestre
**Jogador (campanha em que ele não é o mestre)**
- Quando a ficha é gravada, o app a manda ao mestre sozinho (depois de ~2,5 s parado), se mudou desde o último envio. Também pergunta a cada 20 s como estão os pedidos. O botão "Enviar minhas fichas ao mestre" continua, e força o envio de todas.
- A ficha e a aba Campanha mostram o estado: **Alterações ainda não enviadas**, **Aguardando aprovação**, **Aprovada** ou **Recusada** (a ficha voltou à última versão aprovada).

**Mestre**
- O mestre compara a ficha recebida com a cópia dele. O relatório é sempre calculado no aparelho do mestre: o jogador não consegue esconder uma mudança.
- **Precisa de aprovação:** nome, conceito, origem, sistema, papel, nível, classe de armadura, bônus de proficiência, dado de vida, deslocamento, imunidades a condições, estado da criação, atributos, **máximo** dos recursos (PV máximo etc.), salvaguardas, perícias, ataques, magias, características, inventário e defesas.
- **Passa direto (sem aviso):** vida atual e outros valores atuais, vida temporária, condições, inspiração, testes de morte, experiência, dinheiro, equipamento, notas, aparência e textos de história.
- Se algo precisa de aprovação, vira um pedido em **Campanha > Pedidos de alteração de ficha**, com o relatório ("Força: 14 → 16", "Magia aprendida: Bola de Fogo") e os botões **Aprovar** e **Recusar**. O celular do mestre vibra quando chega um pedido, e a tela da mesa avisa quantos esperam.
- A cópia do mestre só muda quando ele aprova. Um pedido novo da mesma ficha substitui o antigo. Ficha nova também passa por aprovação ("Ficha nova: nome, nível").
- **Concessões de atributo do mestre** (0.10.5) não se perdem mais: a lista é do mestre, o jogador só manda o progresso (aplicado/feito), e não consegue inventar concessões. As concessões do mestre chegam ao jogador na próxima consulta.
- Rede: `PULL` (o jogador pergunta como estão as fichas dele); o mestre responde com linhas `ST` e `GR` e termina com `DONE`.

## Limites conhecidos
- **O mestre não manda o nível de volta ao jogador.** Se o mestre sobe o nível na cópia dele e o jogador depois mexe na ficha (ainda no nível antigo), o pedido aparece como "Nível: 4 → 3". Recuse esse pedido. Só as concessões de atributo voltam ao jogador por enquanto.
- Recusar devolve a ficha do jogador à cópia do mestre **só se ele não mexeu nela depois de enviar**; se mexeu, o novo envio cria um novo pedido. Uma **ficha nova recusada** continua no aparelho do jogador, marcada como recusada (o mestre simplesmente não a tem).
- No relatório, itens, magias e características que o jogador criou e que o mestre não tem na biblioteca aparecem como "item desconhecido", "magia desconhecida" etc.
- A vida atual passa direto, mas o PV da luta não volta para a ficha do jogador. Um envio com a vida antiga pode sobrescrever a vida da cópia do mestre.
- O mestre precisa estar com a mesa aberta (campanha ativa) e os dois na mesma rede Wi-Fi; senão o envio espera e tenta de novo depois. O aviso ao mestre é a vibração e o texto dentro do app, não uma notificação do sistema.
- **Nada foi compilado nem rodado** nesta análise. Rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso).

## Testes novos
`PlayerTokensTest`, mais 5 casos em `TableTransportTest` (senha), `SheetApprovalTest` (relatório, concessões, fila de pedidos, resposta ao `PULL`) e `SheetPullTest` (conversa em localhost).
