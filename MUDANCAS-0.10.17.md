# 0.10.17 · A foto da ficha chega ao mestre

Parte C do item difícil 5 (passo a passo: `RPG-Sombrio-Item-5-Passo-a-Passo.pdf`). Fecha o item: 0.10.15 itens e magias, 0.10.16 características, 0.10.17 foto.

## O que muda para quem usa
- O retrato que o jogador escolheu na ficha aparece no celular do mestre: na lista de membros da campanha (ao lado do nome) e no combate. Não precisa de aprovação e não aparece no relatório de mudanças.
- Trocar a foto no celular do jogador reenvia só a foto nova. A mesma foto não é reenviada.
- Mestre de versão antiga: a ficha continua chegando normalmente; só não mostra a foto.

## Como viaja (diferenças em relação ao PDF)
- A linha é `IMG|código|usuário|nome|ficha|dados|senha` (o PDF previa `IMG|ficha|base64`; o código e a senha entram porque o mestre confere os dois, como no envio da ficha). Os dados são o JPEG em base64 **seguro para URL** (sem `+` nem `/`), que não incha ao ir na linha.
- Vai numa conexão própria, depois de a ficha ser confirmada. O mestre antigo fecha a conexão ao ler uma linha que não conhece; por isso a foto não pode ir junto da ficha. Sem confirmação, o jogador tenta de novo só após 10 minutos (e a cada reinício do app).
- O PDF pedia um código (hash) da foto enviada. Como cada retrato escolhido vira um arquivo novo no aparelho, o código é calculado sobre o endereço do arquivo (barato; não relê nem reduz a imagem a cada 20 s) e guardado por ficha e por mesa. Escolher outra foto muda o endereço e portanto reenvia.

## No mestre
1. Confere o código da mesa e a senha (igual ao envio de ficha). Linha acima de ~89 KB: a conexão é fechada, nada é gravado.
2. `decodePhoto`: base64 válido, até 64 KB, começa e termina como JPEG, e as medidas lidas do cabeçalho ficam entre 1 e 512 px. Senão, ignora.
3. A ficha tem que ser de quem mandou (se já existe aqui). O arquivo vai para a pasta de retratos como `recv-<usuário>-<ficha>-<código>.jpg` (o nome muda a cada foto, então a tela recarrega; as antigas da mesma ficha são apagadas). Ids com caracteres estranhos são recusados (nome de arquivo).
4. Ficha já aqui: a foto passa a ser o `imageUri` dela. Ficha ainda esperando aprovação: a foto fica anotada (`recv_photo_<usuário>_<ficha>`) e entra junto quando a ficha for aprovada.
5. **Correção junto:** `mergeReceivedSheet` zerava a imagem a cada ficha recebida ou aprovada; agora mantém a que o mestre já tem (a imagem do aparelho do jogador continua sem valer aqui).

## Código
- `engine/PhotoSync.kt` (novo, Kotlin puro): limites, `photoHash`, `photoFingerprint`, `encodePhoto`, `decodePhoto`, `jpegSize`, nomes de arquivo seguros.
- `engine/TableSync.kt`: `ClientMsg.PushPhoto` e a linha `IMG`. `engine/TableTransport.kt`: o mestre atende `IMG` (`onPushPhoto`); `pushPhotos` envia pelo jogador.
- `ui/components/Portraits.kt`: `portraitBytesForSync` (256 px, JPEG 70, baixa a qualidade se passar de 64 KB) e `saveReceivedPortrait`. **Só isto usa Bitmap**, e só se confirma no celular.
- `ui/campaign/SheetSync.kt`: `syncPhotos`, depois do envio da ficha e a cada rodada. `ui/combat/TableSession.kt`: `onPhotoPushed`. `data/CampaignRules.kt` e `data/ApprovalHub.kt`: a foto sobrevive à ficha. `ui/campaign/CampaignScreen.kt`: foto na lista de membros.
- Teste novo: `PhotoSyncTest`.

## Limites conhecidos
- **Remover** a foto no celular do jogador não a remove no mestre (fica a última enviada).
- Foto escolhida da galeria antes da 0.9.x pode apontar para um endereço que o app não consegue mais ler; nesse caso não é enviada (tenta de novo a cada 10 minutos, sem erro na tela).
- A foto do mestre para os jogadores (o inverso) não existe.
- **Verificação:** esta versão **não** foi compilada nem executada (o ambiente não tem o compilador). Rode o build e os testes no GitHub. Teste no aparelho: escolher o retrato na ficha, entrar na campanha, ver a foto no celular do mestre (lista de membros e combate); trocar a foto e ver a nova; sem trocar, conferir que não reenvia; foto enorme da galeria (12 MP) sai reduzida e rápida; com o mestre na 0.10.14, a ficha segue chegando.
