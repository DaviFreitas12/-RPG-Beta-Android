# Changelog

## 0.10.19 — Visual dark fantasy
Veja `MUDANCAS-0.10.19.md`. versionCode 49. Só muda `ui/theme/Theme.kt` e as cores da janela; nenhuma tela foi alterada.
- **Paleta nova**: escuro = breu quente, ouro envelhecido e pergaminho; claro = pergaminho com bronze e carmesim. O vermelho segue reservado para dano e perigo.
- **Fonte serifada** (a do sistema) em todo o app, **cantos mais secos** (4 a 16 dp) e contornos com toque de ouro.
- **O app abre no escuro por padrão** (quem já escolheu Claro/Sistema em Configurações mantém a escolha).
- Não compilado nem visto no aparelho: rode o build no GitHub.

## 0.10.18 — Character Studio removido
Veja `MUDANCAS-0.10.18.md`. versionCode 48.
- **O Character Studio foi apagado**: tela, botão na Início, modelos, catálogo de artes PNG e testes (`StudioModelsTest`). Ele não estava ligado à ficha, à arena nem à mesa.
- **O avatar da ficha continua igual** (seção Aparência, `PixelAvatar.kt`, `Appearance.kt`).
- Projetos antigos do Studio ficam esquecidos no `SharedPreferences` `rpg_character_studio` (inofensivos; somem ao desinstalar). Nenhuma ficha é afetada.
- Não compilado: rode o build no GitHub.

## 0.10.17 — A foto da ficha chega ao mestre
Parte C (a última) do item difícil 5. Veja `MUDANCAS-0.10.17.md`. versionCode 47.
- **O mestre vê o retrato do jogador** na lista de membros da campanha e no combate (que já usava o retrato da ficha quando existe).
- **Mensagem própria** `IMG|...`, numa conexão à parte e só depois de a ficha ser entregue: uma foto grande nunca atrasa a ficha. Mestre de versão antiga fecha a conexão ao ler `IMG`; o jogador só não tem a confirmação (a ficha já tinha sido entregue) e tenta de novo após 10 minutos.
- **Reduzida antes de enviar**: no máximo 256 px no lado maior, JPEG qualidade 70 (casa de 10 a 25 KB; nunca acima de 64 KB).
- **Só quando muda**: o código da foto fica guardado por ficha e por mesa; a mesma foto não é reenviada (nem a cada 20 s). Mesa nova recebe de novo.
- **Sem aprovação e fora do relatório.** O mestre confere antes de gravar: base64 válido, até 64 KB, JPEG de verdade (começo, fim e medidas lidas do cabeçalho, até 512 px). Foto inválida, grande demais ou de ficha de outra pessoa é ignorada.
- A foto recebida sobrevive às atualizações da ficha (antes, cada aprovação zeraria a imagem), e uma foto que chega antes de a ficha ser aprovada entra junto com ela.
- Testes novos: `PhotoSyncTest` (19). Esta versão **não** foi compilada nem testada na JVM: rode o build no GitHub. A redução da imagem (Bitmap) só se confirma no celular.

## 0.10.16 — Características criadas pelo jogador chegam ao mestre
Parte B do item difícil 5. Veja `MUDANCAS-0.10.16.md`. versionCode 46. Mesmo caminho da 0.10.15 (campo novo dentro do JSON da ficha, que versões antigas ignoram); a conversa entre os celulares não muda.
- **O pedido mostra a característica pelo nome**: "Característica criada pelo jogador: Visão Aguçada (Vantagem, 5 pts, Sentidos)". Adicionar e remover já apareciam ("Característica nova/removida"); agora com o nome certo.
- **Editar também pede aprovação**, mesmo que mais nada na ficha tenha mudado: "Característica Visão Aguçada: custo 5 → 10", "... texto alterado", "... renomeada para ...".
- **Aprovar** grava as criadas na biblioteca do mestre (sem duplicar; nome igual com conteúdo diferente: as duas ficam, com aviso) e troca a versão do mestre pela editada. **Recusar** descarta tudo com o pedido.
- Nível e classe não concedem características neste app (todas vêm da biblioteca), então nada precisou ser separado do histórico de nível.
- Pedidos gravados na 0.10.14 e na 0.10.15 continuam abrindo. Mesmos limites de tamanho da 0.10.15 (agora divididos entre itens, magias e características).
- Testes novos: `CustomTraitsTest` (21). Esta versão **não** foi compilada nem testada na JVM: rode o build no GitHub.

## 0.10.15 — Itens e magias criados pelo jogador chegam ao mestre
Parte A do item difícil 5. Veja `MUDANCAS-0.10.15.md`. versionCode 45. Não muda a conversa entre os celulares: o que o jogador criou viaja dentro do JSON da ficha, em campos novos que versões antigas ignoram.
- **O pedido mostra o nome**: em vez de "item desconhecido", o mestre vê "Novo item: Espada de Prata (1d8 cortante)" e "Nova magia: Bola Sombria (Nível 2, Evocação)".
- **Aprovar grava na biblioteca do mestre**, sem duplicar (mesmo id = já está lá). Mesmo nome com conteúdo diferente: os dois ficam e o relatório avisa. **Recusar descarta** junto com o pedido.
- **Limites**: 8 KB por item ou magia, 20 de cada por ficha, 80 KB no total; o que não for JSON de objeto em uma linha é ignorado.
- Pedidos já guardados na 0.10.14 continuam abrindo.
- Testes novos: `CustomEntriesTest` (24). Esta versão **não** foi compilada nem testada na JVM: rode o build no GitHub.

## 0.10.14 — Entrada única de verdade: o jogador entra na mesa sozinho
Fecha o item difícil 3 da conferência da 0.10.8. Veja `MUDANCAS-0.10.14.md`. versionCode 44. Não muda a conversa entre os celulares.
- **Entra na mesa sozinho**: o jogador que entrou numa campanha entra na mesa dela quando o mestre a abre (a consulta de 20 s responde), com o personagem que levou da última vez ou o único da campanha. Vale também ao abrir o app. Iniciativa entra zerada ("INI ?"): o mestre digita o dado.
- **Sair de propósito** (botão da tela ou do aviso) desliga a entrada automática dessa campanha até o jogador tocar em "Entrar na mesa".
- Entrar na mesa sozinho não troca a campanha ativa do jogador.
- Testes novos: `AutoJoinTest` (11). Suíte da lógica (413) passa na JVM; as telas (Compose) **não** foram compiladas.

## 0.10.13 — A vida volta certa depois da luta
Quarto dos itens difíceis da conferência da 0.10.8. Veja `MUDANCAS-0.10.13.md`. versionCode 43. O mestre manda uma linha nova (`LS`) na consulta; versões antigas a ignoram (o jogador delas não recebe o estado da luta).
- **Na luta, a vida é do mestre**: uma ficha antiga do jogador que chega ao mestre durante a luta não devolve mais a vida cheia nem tira a condição que o mestre pôs. Vale para PV, PV temporários, salvaguardas contra a morte e condições.
- **Fora da luta vale o do jogador** (cura, descanso), como sempre.
- **O jogador recebe o estado da luta** na consulta de 20 s (e a vida final ao fim da luta), mas só o aplica se não tem alteração dele ainda não enviada.
- Testes novos: `LiveStateTest` (12), incluindo uma luta inteira entre mestre e jogador. Suíte da lógica (402) passa na JVM; as telas (Compose) **não** foram compiladas.

## 0.10.12 — A campanha acompanha o mestre e a mesa já vem preenchida
Terceiro dos itens difíceis da conferência da 0.10.8 (em parte; veja os limites em `MUDANCAS-0.10.12.md`). versionCode 42. O mestre manda uma linha nova (`CAMP`) na consulta; versões antigas a ignoram.
- **A campanha do jogador se atualiza sozinha**: nome, descrição, sistema e métodos de criação e de vida que o mestre mudar chegam na consulta de 20 s, sem o jogador entrar de novo. A campanha ativa não muda.
- **Mesa já preenchida**: quem tem personagem numa campanha em que entrou vê o endereço e o código já preenchidos na aba Mesa; é só tocar em "Entrar na mesa".
- Teste antigo corrigido: `reconnectingPlayerDoesNotCountTwice` esperava reconectar sem a senha pessoal (que existe desde a 0.10.8); o app sempre a guarda, então não era defeito do app.
- Testes novos: `CampaignRefreshTest` (7). Suíte da lógica inteira (390) passa na JVM; as telas (Compose) **não** foram compiladas.

## 0.10.11 — Conferência das regras no celular do mestre
Segundo dos itens difíceis da conferência da 0.10.8. Veja `MUDANCAS-0.10.11.md`. versionCode 41. Só o aparelho do mestre muda o comportamento; não há mudança na conversa entre celulares.
- **Avisos de regra no pedido de aprovação**: quando uma ficha chega, o mestre confere pontos de compra, valores de criação, teto 20, valor final contra a criação, nível, histórico de nível, proficiência e concessões de atributo. Os avisos aparecem em destaque ("⚠ Atenção: Gasta 29 pontos (limite 27)"). Não bloqueiam nada: o mestre continua decidindo.
- Uma ficha que passaria direto mas fere uma regra vira pedido, só com o aviso.
- Testes novos: `SheetRulesTest` (17), incluindo a jornada do nível 1 ao 20 sem nenhum alarme falso. A lógica foi compilada e executada na JVM; as telas (Compose) **não** foram compiladas.

## 0.10.10 — O nível do mestre chega ao jogador
Primeiro dos itens difíceis da conferência da 0.10.8. Veja `MUDANCAS-0.10.10.md`. versionCode 40. Todos os celulares devem estar nesta versão (o mestre manda a linha nova `LV`; versões antigas a ignoram e o jogador continua sem receber o nível).
- **Subir, remover e definir nível** pelo mestre agora chegam ao jogador na consulta (a cada 20 s): o nível, a proficiência e o histórico de nível mudam sozinhos e o assistente de level up abre.
- **Sem pedido "Nível 4 → 3"**: uma ficha que ficou para trás é alinhada ao nível do mestre antes de comparar, ao receber e ao aprovar. Aprovar um pedido antigo não desfaz mais o nível que o mestre deu depois.
- Rede: linha `LV|ficha|nível|proficiência|histórico` na resposta do `PULL`.
- Testes novos: `MasterLevelSyncTest` (14), incluindo nível 1 a 20 e de volta entre dois aparelhos. A suíte de lógica foi compilada e executada na JVM; as telas (Compose) **não** foram compiladas.

## 0.10.9 — Pendências pequenas da 0.10.8
Quatro acertos pequenos depois da conferência dos planos. Veja `MUDANCAS-0.10.9.md`. versionCode 39. **Todos os celulares precisam atualizar juntos** (o formato de entrada na campanha, de envio e de consulta de fichas mudou) e **quem entrou na campanha na 0.10.8 ou antes precisa entrar de novo** para receber a senha pessoal.
- **Senha pessoal na campanha**: a entrada na campanha cadastra uma senha por jogador; o envio e a consulta de fichas só valem com ela. Ninguém mais consegue se passar por outro jogador (nem pelo mestre, cujo id todos recebem).
- **Notificação para o mestre** com o número de pedidos de ficha esperando (some quando não sobra nenhum).
- **Histórico de nível** passa a precisar de aprovação ("Histórico de nível alterado").
- **Documentos**: README, `docs/roadmap/pendencias.md` e o plano do multijogador na pasta `docs/roadmap`.
- Rede: `JOINC`, `SHEET` e `PULL` ganharam o campo da senha; `JOINC` é respondido com `CAMP|...` e `TOKEN|senha`; recusa `DENIED|ocupado` (entrada) e `DENIED|senha` (envio/consulta).
- Testes novos: `UserTokensTest` e um caso em `SheetApprovalTest`. **Não foi compilado** nesta análise: rode `gradle testDebugUnitTest assembleDebug`.

## 0.10.8 — Mesa mais segura, em segundo plano, e fichas com aprovação do mestre
Três mudanças no multijogador. Veja `MUDANCAS-0.10.8.md`. versionCode 38. **Todos os celulares precisam atualizar juntos** (o formato de entrada na mesa mudou).
- **Senha pessoal**: cada jogador ganha uma senha na primeira entrada; sem ela ninguém assume o personagem de outro nem controla monstros. O mestre usa "Liberar de novo" quando alguém troca de celular.
- **Mesa em segundo plano**: serviço em primeiro plano com o aviso "Mesa conectada", travas de CPU e Wi-Fi, permissão de notificação (Android 13+) e atalho para os ajustes de bateria. A tela não fica mais ligada o tempo todo.
- **Aprovação de fichas**: a ficha vai ao mestre sozinha quando o jogador mexe; o mestre recebe um relatório do que mudou e aprova ou recusa em Campanha. Recusar devolve o jogador à última versão aprovada. Vida atual, condições e textos passam direto. As concessões de atributo do mestre não se perdem mais.
- Rede: `HELLO` com senha, `WELCOME|senha`, `DENIED|ocupado`, `PULL` com respostas `ST`/`GR`/`DONE`.
- Testes novos: `PlayerTokensTest`, `SheetApprovalTest`, `SheetPullTest` e casos de senha em `TableTransportTest`. **Não foi compilado** nesta análise: rode `gradle testDebugUnitTest assembleDebug`.

## 0.10.7 — Fichas dos jogadores chegam ao mestre
Corrige: o personagem criado pelo jogador não aparecia nas Fichas do mestre, porque cada aparelho guarda só as próprias fichas. Veja `MUDANCAS-0.10.7.md`. versionCode 37.
- **Jogador**: as fichas da campanha são enviadas ao mestre sozinhas ao sair da lista de fichas, e há o botão "Enviar minhas fichas ao mestre" na aba Campanha. Endereço e código ficam guardados ao entrar na campanha.
- **Mestre**: a ficha recebida entra na lista de Fichas, na campanha e com o jogador como dono; enviar de novo atualiza a mesma ficha. Ninguém sobrescreve a ficha de outro. A foto da ficha não vai (o arquivo está só no aparelho do jogador).
- Rede: mensagem `SHEET` (uma linha por ficha, até 600 mil caracteres) com resposta `OK`.
- Testes novos: `SheetPushTest`. **Não foi compilado** nesta análise: rode `gradle testDebugUnitTest assembleDebug`.

## 0.10.6 — Entrar na campanha pelo código
O jogador agora entra na campanha do mestre: digita o endereço e o código na aba Campanha e a campanha aparece no aparelho dele. Veja `MUDANCAS-0.10.6.md`. versionCode 36.
- **Aba Campanha**: botão "Entrar em campanha (com código do mestre)": endereço, código de 4 dígitos e nome. A campanha vem do mestre com o mesmo id, e este aparelho vira Jogador nela.
- **Mesa e campanha com um código só**: ao abrir a mesa, o código dela passa a ser o de convite da campanha ativa. Quem entra na mesa também recebe a campanha.
- **Membros**: o mestre vê quem entrou na campanha (nome do jogador).
- Rede: mensagem `JOINC` (pedido de entrada) e linha `CAMP|...` (campanha), conversa curta que fecha logo. Mesas abertas sem campanha recusam o pedido.
- Testes novos: `CampaignJoinTest`. **Não foi compilado** nesta análise: rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso).

## 0.10.4 — Nível controlado pelo mestre (etapa 5 do plano)
Em campanha de D&D o jogador não edita o nível: o mestre sobe e remove, e o jogador conclui um assistente de level up. Veja `MUDANCAS-0.10.4.md`. versionCode 34.
- **Motor de nível** (`data/LevelRules.kt`, Kotlin puro): subir, concluir e remover nível, histórico por ficha (vida ganha e pontos de atributo), vida pelo método da campanha.
- **Mestre**: botões Subir e Remover nível por personagem e "Subir nível de todos" na aba Campanha; na ficha, em Perfil. Remover desfaz exatamente o que o nível concedeu, mesmo se o jogador já gastou os pontos.
- **Jogador**: aviso "Subiu de nível" na ficha e assistente com vida (média fixa ou valor digitado do dado), aumento de atributo (+2 pontos só nos níveis 4, 8, 12, 16 e 19, teto 20) e anotação de características e magias. Bônus de proficiência automático.
- **Campanha**: o mestre escolhe a vida no level up (média fixa, padrão, ou rolagem digitada).
- Campos novos: `CharacterSheet.levelHistory`/`hitDie`, `Campaign.hpMethod` (leitura tolerante).
- Testes novos: `LevelRulesTest` (subir/remover do nível 1 ao 20, teto 20). Motor compilado e testado na JVM; a interface **não foi compilada** nesta análise.

## 0.10.3 — Calculadora de pontos e trava de criação (etapa 4 do plano)
Personagem de D&D agora é criado por uma regra: compra de pontos (27, valores de 8 a 15), array padrão ou rolagem, com bônus de raça e antecedente à parte e teto final de 20. Veja `MUDANCAS-0.10.3.md`. versionCode 33.
- **Motor de regra de criação** (`data/CreationRules.kt`, Kotlin puro): métodos compra de pontos, array padrão, rolagem e livre; tabela de custos do D&D (8=0 … 15=9); conferência, finalização e reabertura.
- **Ficha em dois estados**: "em criação" (calculadora aberta na aba Editar > Atributos) e "finalizada" (atributos travados). Ficha nova de D&D já nasce em criação; fichas antigas e de outros sistemas continuam livres.
- **Bônus de raça e antecedente** em campo separado, somados depois da compra; o valor final para em 20 e os pontos gastos continuam exatos.
- **Mestre escolhe o método** em Campanha > Criação de personagem (padrão: compra de pontos no D&D; livre nos demais sistemas).
- Novos campos na ficha (`creation`, `baseAttributes`, `attributeBonuses`) e na campanha (`creationMethod`); leitura tolerante, fichas antigas abrem como antes.
- Testes novos: `CreationRulesTest` (36 casos). Os testes do motor foram compilados e executados na JVM; a interface **não foi compilada** nesta análise: rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso).

## 0.10.2 — Campanhas com mestre (etapas 1 a 3 do plano)
A campanha única virou uma lista de campanhas: quem cria é o mestre, e os personagens nascem dentro dela. Veja `MUDANCAS-0.10.2.md`. versionCode 32.
- **Etapa 1, dados e migração** (0.10.0): `CampaignStore` guarda várias campanhas; a ficha ganhou `campaignId`; a campanha antiga vira a primeira da lista, com este aparelho como mestre; as fichas existentes ficam em "Sem campanha".
- **Etapa 2, aba Campanhas** (0.10.1): lista, criar, abrir, editar, tornar ativa, arquivar/restaurar e excluir; papel (mestre/jogador) por campanha; sistema da campanha fixo enquanto ela tem personagens.
- **Etapa 3, personagens na campanha** (0.10.2): "Nova ficha" pergunta onde criar e herda o sistema da campanha; lista agrupada por campanha e "Sem campanha"; mover ficha para uma campanha (com aviso se o sistema muda) ou tirar dela.
- Testes novos: `CampaignRulesTest`. **Não foi compilado** nesta análise: rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso) e passe pelo fluxo antes de levar à mesa.

## 0.9.20 — Aba Jogar (ficha de consulta para a mesa)
A ficha do jogador agora abre num painel só de leitura, com os bônus já calculados e à vista. Cada item toca para rolar. Veja `MUDANCAS-0.9.20.md`. versionCode 29.

## 0.9.19 — Bestiário SRD
Importação automática (uma vez) e botão para importar 28 criaturas do SRD 5.1 (traduzidas, com ações roláveis) no Bestiário, sem duplicar ao repetir. Veja `MUDANCAS-0.9.19.md`. versionCode 28.

## 0.9.16 — Mesa em rede (celulares conectados pela rede local)
O Modo mesa (0.9.15) deixou cada celular com a própria lista. Agora o celular do mestre vira o servidor da mesa e os jogadores se conectam a ele.
- **Mestre**: no Motor → Combate, **Abrir mesa** mostra o endereço (IP) e um código de 4 dígitos. A tela fica ligada enquanto a mesa estiver aberta. Jogadores que entram aparecem na lista de iniciativa; dano e cura que eles pedem são aplicados lá.
- **Jogador**: **Entrar na mesa** com endereço, código e iniciativa. Vê a ordem de iniciativa, **"É A SUA VEZ!"**, o PV dos personagens e, das criaturas, **só o estado** (Ileso, Ferido, Muito ferido, Quase morto, Derrotado). Dano/cura e iniciativa do próprio personagem vão para o mestre. Se a rede cair, reconecta sozinho.
- O mestre é a fonte da verdade; PV, CA e PV temporários de criaturas nunca saem do celular dele (testado).
- Funciona sem internet. Em Wi-Fi que isola aparelhos (hotel, escola, lanchonete) use a zona Wi-Fi do celular do mestre.
- Sem bibliotecas novas: TCP puro, uma mensagem por linha (`engine/TableSync.kt` protocolo, `engine/TableTransport.kt` rede, `ui/combat/TableSession.kt` estado do aparelho). Permissão `INTERNET` adicionada ao manifesto.
- Mensagens de jogadores que chegam com o Motor fechado ficam numa fila e são aplicadas ao reabrir.
- Testes: `TableSyncTest` (protocolo) e `TableTransportTest` (sockets reais em localhost).
- Limites desta versão: sem QR code (digita-se o IP), condições são marcadas só pelo mestre, e o servidor não roda em segundo plano (se o Android suspender o app do mestre, a mesa cai e os jogadores reconectam quando ele voltar). Versão 0.9.16 (versionCode 25). A interface nova **não foi compilada** na análise.

## 0.9.15 — Modo mesa (combate para jogo presencial)
Na primeira sessão real o combate atrasava a mesa: cada ataque travava ~3 s em animação, o app rolava os dados no lugar de quem tinha dado na mão e o mestre precisava de vários toques por ataque. O novo modo trata o dado físico como regra.
- **Modo mesa** (`TableModeScreen`), padrão na aba Combate do Motor; a chave "Modo mesa" volta para a arena animada.
- **Mestre**: lista de iniciativa com PV, CA e condições; botão grande **Próximo turno**; toque numa linha para dano/cura (−10 −5 −1 +1 +5 +10 ou outro valor), **Iniciativa** (valor digitado), **Condições** e remover. **Adicionar todos os personagens** de uma vez (iniciativa "?" até informar).
- **Jogador**: **Entrar na luta** com a iniciativa tirada no dado; PV e condições do próprio personagem; cartas de ação que mostram o bônus ("Acerto +5 • Dano 1d8 +3") e somam ao d20 digitado, avisando 20 natural (crítico) e 1 natural.
- O app não rola nada no Modo mesa. Sem animação e sem botão bloqueado.
- A animação da arena agora vem **desligada** por padrão (quem já escolheu mantém a escolha).
- Cada celular guarda a própria lista: sem sincronização entre aparelhos (continua nas pendências).
- Lógica pura em `engine/TableMode.kt` (`flatPart`, `tableAttack`, `tableAttackRoll`, `tableDamageTotal`); testes em `TableModeTest`.
- Versão 0.9.15 (versionCode 24). A interface nova **não foi compilada** na análise: rode `gradle assembleDebug` e passe pelo fluxo antes de levar à mesa.

## 0.9.14 — Cartas de combate e papéis Mestre/Jogador
- **Cartas de ação** (`CombatAction`, `CombatActionCard`): cada golpe, ataque ou habilidade vira uma carta com nome, tipo de dano, bônus de acerto e fórmula de dano.
- **Deck tático** (`CombatDeckScreen`): o jogador vê a "mão" do personagem em duas colunas; um toque numa carta rola ataque e dano no motor de regras.
- **Arena por papel** (`BattleArenaScreen`): a ficha ativa define a interface. *Mestre* mantém o painel completo (turnos, PV, condições, participantes, encerrar combate); *Jogador* abre o deck de cartas.
- **Papel na ficha**: `CharacterSheet.role` (padrão "jogador"), salvo junto da ficha. Fichas antigas abrem como jogador. Escolha em Ficha → Perfil → Papel na mesa e na aba Combate do Motor.
- Sem ficha de personagem escolhida (criatura ou valores manuais), o Motor abre como Mestre.
- Jogador sem ataques cadastrados continua com os controles manuais; jogador cujo personagem não está na batalha vê um aviso.
- **Avatar**: 4 novos acessórios de cabeça (boina, chapéu de aba larga, gorro de lã, testeira de couro). Topete, coques, mullet e cabelo longo já existiam desde a 0.9.8+.
- Testes novos: `CombatActionTest`.

## 0.9.12 — Character Studio (primeira prévia funcional)
- Integrada uma tela inicial do Character Studio acessível pela tela Início, sem alterar as cinco abas principais.
- Adicionada criação, seleção e exclusão de projetos de personagem.
- Adicionada personalização inicial de base corporal, tom de pele, cabelo e tipo de armadura.
- Projetos e escolhas são salvos localmente em SharedPreferences/JSON, com atualização automática após cada alteração.
- Mantida a separação entre aparência visual e atributos de jogo.
- A prévia visual ainda é um espaço provisório: catálogo de ilustrações em camadas, editor de assets, versões/backup e vínculo com ficha ainda não foram implementados.
- Versão atualizada para 0.9.12 (versionCode 22).

# Histórico de versões

Todas as mudanças relevantes do RPG Sombrio, da mais recente para a mais antiga. Formato inspirado em [Keep a Changelog](https://keepachangelog.com/pt-BR/).

## 0.9.8 — Mais opções no criador de personagens

### Adicionado
- 8 novos estilos de cabelo: franja lateral, ondulado, afro, dreadlocks, tranças duplas, undercut, longo repartido e desgrenhado.
- 3 estilos de barba, 3 detalhes faciais, 6 modelos de roupa, 3 capas, 3 acessórios de cabeça e 3 armas adicionais.
- 5 novas cores para roupas e 4 novas cores para cabelo.
- Novos detalhes visuais em pixel art para diferenciar mantos, cota de malha, armadura real, roupas de patrulheiro, traje arcano e roupa de viajante.

### Compatibilidade
- As opções existentes mantêm seus índices; personagens já salvos continuam compatíveis.
- Versão do app atualizada para 0.9.8 (versionCode 18).

## Não lançado — Criação de personagem mais guiada

### Corrigido
- A ficha nova abria sempre na aba *Ficha*: o código previa abrir no *Perfil* quando o nome está vazio, mas toda ficha nascia chamada "Novo personagem". Agora a ficha recém-criada abre no *Perfil*, onde ficam o retrato e a aparência.
- **Gerar descrição** (Aparência → História) apagava o texto existente sem avisar; agora pede confirmação quando já há um texto diferente do gerado.
- PV temporários passam a aparecer em qualquer sistema com pontos de vida (exceto reservas de dados). Inspiração e salvaguardas contra a morte continuam só nos sistemas no estilo D&D.

### Adicionado
- **Criação guiada**: depois de escolher o sistema, um diálogo pede o nome (obrigatório) e, se quiser, classe e origem.
- **Escolher atributos** por ficha (aba *Ficha* → Atributos): cada ficha pode esconder atributos do sistema. Os valores continuam guardados e valendo nas fórmulas. Criar atributos novos continua sendo em Campanha → Sistemas.
- Testes da criação de ficha, dos atributos escondidos e da aba inicial (`NewCharacterTest`).

### Alterado
- A lista de fichas é gravada no aparelho ~0,3 s depois da última edição (antes, a cada letra digitada), e sempre ao sair da tela.

## 0.9.5 a 0.9.7 — Ficha em abas, Motor em abas e telas vazias

> Estas três versões estão registradas juntas: o conteúdo foi levantado comparando o código da 0.9.3 com o da 0.9.7, sem os pacotes intermediários. O build subiu de 14 para 17 (`versionCode`) e a versão para 0.9.7.

### Adicionado
- **Ficha de personagem em abas**: *Ficha* (recursos, atributos, salvaguardas, perícias, traços), *Combate* (painel de rolagem, ataques, magias, resistências e vulnerabilidades), *Itens* (aparece só se o sistema usa inventário) e *Perfil* (identidade, aparência, proficiências, história e anotações).
- **Cabeçalho da ficha** com avatar, PV, CA e iniciativa, com rolagem de iniciativa direto dele. Ao rolar a página, uma **barra compacta** (nome, PV e CA) fica fixa junto das abas.
- A aba aberta é lembrada na ficha. Ao trocar de aba, o conteúdo volta ao topo sem reabrir o cabeçalho.
- Seções *Proficiências* e *História* no Perfil da ficha.
- **Motor em abas** (*Rolar* e *Combate*, com a contagem de combatentes). Abre em *Combate* quando já há combatentes, e lembra a ficha ou criatura escolhida para rolar.
- **Estados vazios** com ícone, título e uma frase de orientação nas listas de fichas, criaturas, magias, itens e traços (diferente de "busca sem resultado").

### Alterado
- Arena de combate: barra de PV mais fina, destaque em âmbar para crítico, cinza para erro e fundo em degradê.
- Dados de exemplo renomeados para o visual neutro: "Lobo sombrio" virou "Lobo selvagem" e "Chama sombria" virou "Chama viva".
- Pequenos ajustes de layout nas telas de Campanha, Biblioteca, Sistemas, Itens, Traços, Bestiário e Grimório, e no criador de aparência.

## 0.9.4 — Novo visual neutro, com modo claro e escuro

### Adicionado
- Tela **Início**, enxuta: campanha atual, atalho para personagens e para o motor, e acesso às configurações.
- Tela **Configurações** (aparência e versão do app). A escolha do modo claro/escuro saiu da tela Campanha.

### Alterado
- A tela Campanha ficou só com nome, descrição e sistema; os atalhos foram para o Início e a Biblioteca.
- Identidade visual redesenhada para servir a qualquer tipo de RPG: base neutra (fundo quente no claro, grafite no escuro) e destaque verde-água, no lugar do índigo sombrio.
- **Modo claro, escuro ou do sistema**, escolhido em Configurações e lembrado entre aberturas. Ícones da barra de status acompanham o modo.
- Cartões de acesso rápido com ícone colorido por categoria (personagens, criaturas, magias, itens, motor, traços).
- Cabeçalho da Campanha sem brasão medieval; textos e nomes padrão neutros ("Minha campanha", "Sua mesa, suas regras").
- Textos pequenos (9–11sp) aumentados para 11–12sp.
- Cores fixas da arena de combate e do criador de aparência passaram a seguir o tema.

### Removido
- Imagem `rpg_crest.png` (2,6 MB), que deixava o APK maior sem necessidade.

## 0.9.3 — Aparência e organização do projeto

### Adicionado
- **Criador de aparência em pixel art**, corpo inteiro, desenhado por código (sem imagens): raça (humano, elfo, anão, orc, tiefling, halfling), corpo, pele, rosto, cabelo, olhos, boca, barba, detalhes, roupa, capa, elmo/chapéu e arma, com luz, sombra e contorno automáticos.
- Campos de descrição do personagem. O avatar aparece na lista de personagens e na arena de combate quando não há retrato da galeria.

### Alterado
- Código reorganizado em pacotes por responsabilidade (`engine`, `data`, `ui/*`); `MainActivity.kt` dividido em tema, navegação, tela de campanha, biblioteca e componentes. Nenhuma regra de negócio foi alterada.
- Documentação reorganizada em `docs/` e changelogs unificados neste arquivo.

### Removido
- `google-services.json` (apontava para outro pacote e não era usado) e cópias `.backup` antigas.

## 0.9.2 — Fichas mais completas

### Resistências, vulnerabilidades e imunidades
- Personagens e criaturas ganharam a seção **Resistências e vulnerabilidades**: tipos de dano por categoria (resistência, vulnerabilidade, imunidade a dano), com sugestões (Fogo, Frio, Perfurante…) e campo para tipos próprios.
- **Imunidades a condições** (texto) em personagens e criaturas.
- Criaturas antigas: o texto livre de "Resistências / imunidades / vulnerabilidades" continua salvo e aparece como **Outras defesas**; nada foi apagado.
- `damageMultiplierFor` (SheetModels.kt) calcula o multiplicador por tipo de dano: imunidade 0, resistência 0,5, vulnerabilidade 2; resistência + vulnerabilidade se anulam.

### Ficha do personagem mais completa (tudo em seções recolhidas)
- **Identidade**: deslocamento e XP.
- **Recursos**: PV temporários, inspiração, salvaguardas contra a morte (aparecem só com PV em 0) e **condições ativas** (toque para marcar). Esses extras aparecem só em sistemas no estilo D&D; as condições valem para todos.
- **Salvaguardas** (sistemas com modificador): proficiência por atributo, bônus final e botão de rolar.
- **Inventário**: campo de dinheiro separado dos itens avulsos.
- **Proficiências e idiomas**: idiomas, proficiências (armas, armaduras, ferramentas) e sentidos.
- **História e personalidade**: antecedente, alinhamento, aparência, traços, ideais, vínculos e defeitos.

### Ficha da criatura
- Alinhamento, salvaguardas e perícias (texto), e tesouro/saque nas anotações.

### Ligado ao combate (Motor)
- **Resistências e vulnerabilidades valem no ataque**: ao resolver um ataque, o dano é ajustado pelo tipo (imune 0, resistência metade arredondando para baixo, vulnerabilidade dobro) e o registro mostra "alvo resiste a fogo: dano 7 → 3". Funciona quando a ação tem tipo de dano ("2d4+2 perfurante").
- As defesas do alvo são copiadas da ficha ao entrar no combate. Personagens releem a ficha ao abrir o Motor.
- **Condições no combate**: botão de informação em cada combatente abre a lista de condições. As ativas aparecem no cartão. Condições citadas em "Imunidades a condições" ficam bloqueadas. Nos personagens, as condições são as mesmas da ficha (mudar em um lugar muda no outro).

### Condições com efeito de verdade (Motor)
Regras no estilo D&D 5e, em `Conditions.kt` (lógica pura, com testes em `ConditionsTest`):
- **Perdem o turno** (e não conseguem atacar): Atordoado, Paralisado, Inconsciente, Incapacitado, Petrificado. "Próximo turno" pula quem está assim e registra no histórico ("💫 Goblin 1 está Atordoado e perde o turno."). Se for a vez de alguém incapacitado, aparece um aviso com o botão **Pular turno**.
- **Desvantagem nos próprios ataques**: Caído, Amedrontado, Cego, Envenenado, Imobilizado.
- **Vantagem contra o alvo**: Atordoado, Cego, Imobilizado, Paralisado, Inconsciente, Petrificado. Caído dá vantagem corpo a corpo e desvantagem à distância (novo seletor **Corpo a corpo / À distância** na tela de ataque).
- **Invisível**: vantagem ao atacar e desvantagem para quem o ataca.
- Vantagem e desvantagem **se anulam**; várias fontes do mesmo tipo não acumulam. O d20 é rolado duas vezes de verdade (fica o maior ou o menor) e o histórico mostra os dois valores.
- **Paralisado e Inconsciente**: todo acerto corpo a corpo é crítico (dados de dano dobrados). 1 natural continua errando.
- **Petrificado**: resiste a todo dano (resistência não acumula; junto com vulnerabilidade, se anulam).
- Agarrado, Enfeitiçado, Exausto e Surdo continuam só marcadores (o efeito depende de contexto ou do sistema). A lista de condições agora mostra o efeito de cada uma.
- Condições livres (texto fora da lista) não têm efeito automático.

### Batalha com visual novo (Motor)
- **Arena** (`BattleArena.kt`): faixa de ordem de turnos com retratos, palco com atacante e alvo lado a lado, barras de PV coloridas e emojis das condições. Sem retrato, o combatente ganha um avatar colorido com a inicial.
- **Animação do ataque**: o dado (d20, ou o dado do dano nas ações sem teste) gira com números passando e para com um "quique"; o atacante recua e avança; no acerto o alvo treme, pisca em vermelho, a barra de PV desce e o dano sobe flutuando (crítico em dourado, mais forte); no erro o alvo se esquiva e aparece "ERROU". Vantagem/desvantagem aparecem no resultado ("vantagem: 17 (descartou 9)").
- O **atacante padrão é quem está na vez** e o alvo padrão é o primeiro inimigo em pé; toque no retrato (ou na faixa de turnos) para trocar.
- O histórico só recebe o resultado quando o golpe acerta, para não estragar a animação. Há um interruptor **Animações da batalha** (guardado no aparelho) que mostra tudo instantaneamente.
- A lista de participantes ganhou retrato, barra de PV animada e condições com emoji; "(caído)" no nome virou "(derrotado)" para não confundir com a condição Caído.

### Salvaguardas no combate e condições com duração (Motor)
Lógica em `Saves.kt` e `Conditions.kt` (pura, com testes em `SavesAndDurationTest`).

**Salvaguarda**
- Novo cartão **SALVAGUARDA** na batalha. Quem rola é o **alvo** escolhido na arena: atributo, CD, bônus extra e Normal / Vantagem / Desvantagem manual.
- Bônus: personagem usa a proficiência da ficha; criatura lê o texto "Salvaguardas" ("DES +3, Sab: +2") e, se o atributo não está na lista, usa o modificador; combatente avulso usa só o bônus extra. Sistemas de reserva de dados (Vampiro) não têm salvaguarda.
- **As condições mexem na rolagem**: Atordoado, Paralisado, Inconsciente e Petrificado **falham sozinhos** em Força e Destreza (nem rola); Imobilizado tem **desvantagem** em Destreza. Vantagem e desvantagem se anulam; o d20 é rolado duas vezes de verdade e o histórico mostra os dois. 20 e 1 naturais não decidem a salvaguarda (como no D&D 5e).
- **Se falhar, aplica uma condição**: escolha a condição e a duração no próprio cartão. Alvo imune (campo "Imunidades a condições") não recebe e o histórico avisa. Passou ou deu erro de fórmula: nada muda.

**Duração em rodadas**
- Toda condição pode ter duração: no cartão de salvaguarda ou no diálogo de condições (novo campo "Duração ao marcar", 0 = até remover).
- A contagem **desce ao fim de cada turno de quem está afetado**, inclusive quando o turno dele é pulado (Atordoado 1 rodada = perde um turno e acaba). Quando chega a zero a condição sai sozinha e o histórico mostra "⏳ … acabou". Em personagens a remoção também vai para a ficha.
- A lista de participantes e o diálogo mostram o que falta ("Atordoado (2 rodadas)").
- Novo **contador de rodadas** ("Rodada N • Turno x de y"): sobe quando a vez dá a volta na ordem e volta a 1 em "Encerrar combate". A rodada e as durações ficam guardadas no aparelho junto com o combate.
- Aplicar uma condição no turno do próprio afetado gasta uma rodada logo no fim desse turno (ex.: buff em si mesmo com 1 rodada dura só até o fim do turno atual). Use uma rodada a mais se quiser o contrário.
- Dados antigos continuam válidos: combates salvos sem duração carregam normalmente (todas as condições ficam "até remover").

### PV temporários e salvaguardas contra a morte (Motor)
Lógica em `Death.kt` e `withDamage` (testes em `DeathAndTempHpTest`).
- **PV temporários** da ficha entram no combate: o dano gasta primeiro os temporários, a cura não os restaura. Aparecem na lista ("PV 8/10 (+3 temp.)") e voltam para a ficha.
- **Personagem a 0 PV** fica "morrendo" (criaturas a 0 PV continuam só "derrotadas"). Quando a vez dele passa, a **salvaguarda contra a morte é rolada sozinha**: 10+ sucesso, 9 ou menos falha, 1 natural = 2 falhas, 20 natural = volta com 1 PV. 3 sucessos estabilizam, 3 falhas matam. O cartão SALVAGUARDA tem um botão para rolar na hora.
- **Dano a 0 PV** (acima dos PV temporários) é uma falha. Curar acima de 0 zera os marcadores. Os marcadores são os mesmos da ficha (mudar em um lugar muda no outro).
- Não implementado: falhas dobradas em acerto crítico e morte instantânea por dano massivo.

### Outros ajustes
- `splitFormula`: "1d6 + fogo" deixava um "+" sobrando no tipo de dano; corrigido (o teste antigo já apontava isso).
- Nova dependência explícita `androidx.compose.animation:animation` (versão vem do BOM).

### Ainda não faz
- Criaturas antigas só com o texto livre de resistências não são lidas pelo combate (precisam das defesas estruturadas).
- Salvaguardas no combate não têm "repetir a cada turno" nem "metade do dano se passar"; as magias ainda não trazem CD/atributo/condição próprios (o painel é manual).
- Condições marcadas na ficha do personagem (fora do combate) não têm duração: só as aplicadas no Motor contam rodadas.
- Não há "alcance" nas ações: corpo a corpo ou à distância é escolhido à mão na hora de atacar.
- Resistência a dano "não mágico" ou "prata" não distingue se o ataque é mágico.

### Validação
- A lógica pura (motor, fichas, condições, turnos) foi compilada e testada fora do Android: 126 testes passando (72 anteriores + 36 em `SavesAndDurationTest` + 18 em `DeathAndTempHpTest`).
- **A interface (`BattleArena.kt`, `EngineScreen.kt`, `SheetExtras.kt`, `SavePanel.kt`) NÃO foi compilada nem rodada**: faltava o Android SDK. Compile com `gradle assembleDebug` e confira na tela, principalmente as animações (tempos, tamanhos e o quique do dado).

## 0.9.1 — Ficha ↔ motor, bestiário e grimório por sistema

### Ficha ligada ao motor
- Os valores da ficha viram variáveis do motor: `SIGLA` (modificador; o valor, se o atributo não tem modificador), `NOME`, `SIGLA_VAL` (valor bruto), `PROF`, `NIVEL`, `CA`, cada recurso (`PV`, `PV_MAX`, …) e cada perícia pelo nome (`ATLETISMO`).
- Seção **Rolagens** na ficha: iniciativa, teste por fórmula (ou reserva de dados), CA do alvo e **Ao combate**. Botões de rolar em cada atributo, perícia e ataque. Resultado fixo no rodapé (últimas rolagens).
- Itens equipados com dano aparecem como ataques.
- **Itens equipados alteram a CA**: o item tem o campo "CA". Em itens do tipo Armadura é o valor base (a maior armadura equipada substitui a CA base da ficha); nos demais tipos (escudo, anel…) é um bônus somado. A ficha mostra a CA efetiva e como ela foi composta, e ela vale em `CA`, nos ataques sofridos no Motor e ao entrar no combate. A CA base continua editável.
- **Conjurar** magias: rola o efeito com os valores da ficha e debita o custo quando ele aponta para um recurso do sistema ("3 Mana"). Sem recurso suficiente ou com fórmula inválida, nada é gasto.
- Tela **Motor** reescrita: escolhe uma ficha/criatura (ou valores manuais `FOR=3, DES=2`), usa fórmulas e dados do sistema, adiciona personagens e criaturas ao combate e resolve ataques com os ataques da ficha do atacante.
- Os PV dos personagens ficam sincronizados entre o combate e a ficha.

### Sistemas
- Novo estilo de rolagem **reserva de dados** (conta sucessos): lados do dado e valor de sucesso configuráveis. Vampiro vem como reserva de d10 (sucesso em 6+).
- Fórmulas de teste e de iniciativa do sistema agora são usadas (dado-base das rolagens, sugestão do Motor, iniciativa). Dados dos atalhos vêm do sistema.

### Bestiário
- Rola ações a partir do texto ("+4 para acertar. Dano: 2d4+2 perfurante"); ações só com dano rolam só o dano.
- Rolar PV pela fórmula, iniciativa, rolar atributo, **Ao combate** com quantidade (cada cópia rola PV e iniciativa próprios).
- Rótulos de PV/CA seguem o sistema; filtro por sistema; **Trocar sistema** da criatura.

### Grimório
- Magias têm sistema (vazio = todos). Filtro por sistema, seletor na magia, nova magia nasce no sistema da campanha; a ficha só oferece magias do seu sistema.
- **Rolar efeito** no Grimório escolhendo um conjurador.

### Tudo por sistema (itens, magias, traços e perícias)
- **Itens** ganharam sistema (vazio = todos). Cada sistema usa o item de um jeito, então o item de um sistema tem os seus próprios dano, bônus e CA. O editor tem **Duplicar para outro sistema** (cria a cópia e abre para ajustar). Novos itens nascem no sistema da campanha.
- **Itens, Grimório e Vantagens/desvantagens** abrem filtrados pelo sistema da campanha, com chips para trocar ou ver todos. Registros sem sistema aparecem em qualquer filtro. Magias e traços também têm **Duplicar para outro sistema**.
- **Perícias** pertencem ao sistema: cada ficha guarda as perícias por sistema. Ao trocar o sistema da ficha, as perícias do sistema antigo saem da vista (e voltam se ela for ligada de novo) e as do novo entram. O Vampiro agora traz a lista de perícias (sem atributo fixo; a reserva é montada por você).
- Na ficha, inventário, magias, traços e perícias de outros sistemas ficam ocultos e não contam: peso, CA, ataques, variáveis de fórmula e pontos de vantagens só consideram o sistema da ficha. Nada é apagado.
- Fichas antigas: perícias sem sistema continuam aparecendo em qualquer sistema até a primeira troca de sistema.

### Novo visual
- Paleta "Meia-noite": fundo azul-ardósia, cartões suaves com contorno discreto, um único destaque índigo (botões) e lilás claro (títulos e ícones), vermelho suave para dano. Substitui o marrom/dourado medieval.
- Cantos mais arredondados, textos pequenos um pouco maiores e cartão da campanha com gradiente.
- Todas as cores ficam em `MainActivity.kt` (Night, Panel, Panel2, Brand, Accent, Ink, Muted, Danger, Hairline) e em `res/values/colors.xml`.

### Compatibilidade
- Dados antigos continuam válidos (campos novos são opcionais). Magias antigas ficam "para todos os sistemas".

### Limites conhecidos
- Reserva de dados: sem dados de fome, pares de 10 ou ataque em combate por reserva (ataques usam fórmula).
- Itens equipados alteram a CA, mas ainda não alteram atributos. O limite de DES de armaduras médias/pesadas não é aplicado (digite o valor final da armadura no item).
- Dano em texto livre só é lido no começo ("1d8 + FOR cortante").

### Não validado
Escrito sem Android SDK/Gradle. Compile e rode `gradle testDebugUnitTest` (testes novos em `SheetEngineTest`) antes de usar.

## 0.9.0 — Sistemas livres e vantagens/desvantagens

### Sistemas
- Vários sistemas próprios, em vez de um único "Sistema próprio". Aba Sistemas: lista, novo em branco, duplicar e editar.
- D&D 5e, D&D 2024 e Vampiro viram modelos de fábrica: duplique para criar a sua variante.
- Atributos com sigla, valor padrão, mínimo/máximo e modificador configurável (piso((valor − base) ÷ divisor)); o modificador deixou de ser sempre o do D&D.
- Recursos, perícias ligadas a atributo, rótulos de conceito/origem, dados e fórmulas por sistema.
- Blocos da ficha ligáveis: nível, CA, perícias, ataques, magias, inventário, vantagens e desvantagens.
- Um sistema em uso por fichas não pode ser excluído.
- O "Sistema próprio" antigo (chaves `custom_*`) é migrado automaticamente para um sistema com id `custom`, mantendo as mesmas chaves; as fichas existentes não mudam.

### Vínculo
- A campanha guarda o id do sistema (`active_campaign_system_id`); o nome antigo continua sendo aceito.
- "Nova ficha" pergunta o sistema (o da campanha vem primeiro). Na ficha, "Trocar sistema" vincula a outro sem apagar valores.
- A ficha oferece "Adicionar perícias do sistema" para trazer perícias criadas depois.

### Vantagens e desvantagens
- Nova biblioteca (Biblioteca > Vantagens e desvantagens): nome, tipo, custo, categoria, sistema (ou todos) e descrição.
- Vantagens gastam pontos, desvantagens devolvem. Seção na ficha com gastos, devolvidos e livres; aviso quando passa do orçamento.

### Não validado
Escrito sem Android SDK/Gradle. Compile e rode `gradle testDebugUnitTest` (há testes novos em `SystemsTest`) antes de usar.

## 0.8.0 — Itens estruturados e inventário da ficha

### Itens
- Item com identidade (nome, tipo com atalhos, raridade), detalhes (peso numérico, valor, bônus, dano/efeito, propriedades, sintonização) e descrição.
- Lista com busca, filtro por tipo e etiquetas de bônus, dano, peso e valor.
- Registros simples antigos (`records_items`) são migrados; o peso é extraído de textos como "Peso: 0,5".

### Inventário na ficha
- A seção "Equipamento" virou **Inventário**: itens vinculados à biblioteca, com quantidade (−/+) e marcação de equipado.
- Peso total calculado (peso × quantidade) e resumo "N itens • X kg • Y equipados".
- Itens apagados da biblioteca aparecem como "Item removido da biblioteca" até você remover a linha.
- O campo livre de antes continua disponível como "Itens avulsos, moedas e anotações" (dados antigos preservados).

### Limpeza
- Removido o antigo CRUD genérico de registros (`LocalRecordsScreen`/`SimpleLibraryScreen`): todas as abas da Biblioteca e Personagens agora usam telas estruturadas.

### Não validado
Escrito sem Android SDK/Gradle. Compile e teste pelo Android Studio ou GitHub Actions antes de usar.

## 0.7.0 — Fichas, bestiário e grimório estruturados

### Fichas de personagem
- Ficha guiada pelo sistema da campanha: atributos, recursos, perícias e rótulos mudam conforme o sistema (D&D 5e/2024, Vampiro, Sistema próprio/Outro, que usa o Construtor de sistemas).
- Tela única com seções recolhíveis: Identidade, Recursos, Atributos, Perícias, Ataques, Magias, Equipamento e Anotações.
- Recursos com barra e botões -/+ (PV, dados de vida, mana…); modificadores de atributo calculados; perícias com proficiência.
- Magias da ficha são vinculadas ao Grimório (escolha por checklist).
- Edição ao vivo: tudo é salvo a cada alteração.

### Bestiário
- Criatura com identidade, combate (CA, PV, fórmula de PV, deslocamento), atributos, defesas/sentidos/idiomas.
- Traços, Ações, Reações e Ações lendárias como listas de entradas nome + descrição.
- Filtro por tipo e busca.

### Grimório
- Magias agrupadas por nível, com filtro por nível e busca.
- Card expansível com execução, alcance, componentes, duração, custo, classes e descrição; marcadores de concentração e ritual.
- Editor em seções: Básico, Conjuração e Efeito.

### Dados
- Novos formatos JSON em SharedPreferences (`sheets_characters`, `sheets_bestiary`, `sheets_spells`).
- Registros simples antigos (`records_*`) são migrados na primeira abertura; as chaves antigas não são apagadas.
- Itens continuam no formato simples (próxima etapa).

### Não validado
Escrito sem Android SDK/Gradle. Compile e teste pelo Android Studio ou GitHub Actions antes de usar.

## 0.6.1 — Refinamento, fase 1

### Correções no motor
- Variáveis que começam com "D" (como `DES`) eram lidas como dado e quebravam a fórmula. Agora "d" só inicia um dado quando seguido de dígitos.
- Divisão arredonda para baixo (`-3 / 2 = -2`, `(8 - 10) / 2 = -1`), como no modificador de atributo.
- Ataque: 20 natural sempre acerta e dobra os dados do dano; 1 natural sempre erra. O resultado agora é um `AttackResult`.
- Nomes de variáveis ignoram acentos e maiúsculas; aceitam dígitos (`ATR1`).
- O motor recebe um `DiceRoller` injetável, o que permite testes determinísticos.
- Novo: `app/src/test/.../RpgEngineTest.kt` (aritmética, dados, variáveis, divisão, erros, ataques, críticos, `dndModifier`).

### Combate
- O turno ativo é guardado por id e persistido: adicionar/remover combatentes não troca a vez.
- Desempate de iniciativa por nome; "Próximo turno" pula combatentes caídos (0 PV).
- Mensagens de crítico e falha crítica.

### Interface e sistema
- Tema escuro no Manifest (sem flash branco), edge-to-edge, ícone adaptativo com o brasão.
- Brasão convertido de PNG (2,6 MB) para WebP (~40 KB).
- Retratos: copiados e reduzidos (512 px, JPEG) para o armazenamento do app, carregados fora da thread principal; arquivos órfãos são apagados. Retratos antigos (URIs da galeria) continuam funcionando.
- Navegação preservada ao girar a tela; botão Voltar retorna à Biblioteca.
- `google-services.json` removido (não usado; package inconsistente).
- CI agora roda `testDebugUnitTest` antes de `assembleDebug`.

### Não validado
Esta fase foi escrita sem acesso a Android SDK/Gradle. A primeira compilação e os testes devem ser confirmados pelo GitHub Actions ou pelo Android Studio.

## 0.6.0

### Fundação e navegação
- Navegação principal reduzida a cinco destinos para evitar abas cortadas em telas estreitas.
- Motor de RPG promovido a destino principal e sempre visível.
- Nova central Biblioteca com atalhos para Bestiário, Grimório e Itens.
- A navegação antiga e as chaves de armazenamento local foram preservadas.

### Combate executável
- Novo painel de resolução de ataque no Motor de RPG.
- Seleção de atacante e alvo entre os combatentes da iniciativa.
- Fórmulas configuráveis de ataque e dano.
- Comparação do resultado de ataque com a defesa/CA do alvo.
- Dano aplicado automaticamente aos PV do alvo e salvo no armazenamento local.
- Mensagens distintas para acerto, erro e falha de validação.

### Limitações conhecidas desta etapa
- Os valores FOR, DES e PROF do teste ainda são informados manualmente no Motor.
- Fichas, itens, magias e criaturas ainda não estão conectados entre si.
- A persistência continua usando SharedPreferences/JSON; migração Room exige migrações e testes próprios e será feita em etapa separada para preservar dados.
- Não há sincronização em nuvem ou multijogador nesta versão.

### Validação
- O workflow GitHub Actions executa `gradle assembleDebug` e publica o APK como artefato.
- A compilação final precisa ser confirmada pelo workflow após o push.

## 0.5.0

### Motor de RPG inicial
- Novo núcleo Kotlin `RpgEngine` para executar expressões de dados e aritmética com variáveis.
- Notação suportada: `d20`, `2d6 + 3`, `1d20 + FOR + PROF` e expressões com parênteses.
- Testes contra Classe de Dificuldade (CD), com sucesso/falha e margem.
- Atalhos de rolagem d4, d6, d8, d10, d12, d20 e d100.
- Primeira tela de iniciativa, ordenação automática e controle básico de PV.
- Lista de combate e fórmula preferida persistidas localmente via SharedPreferences.

### Limites conhecidos desta versão
- O motor ainda não implementa todas as regras oficiais de D&D, Vampiro ou outros sistemas.
- Ataques, ações, condições, magias, progressão, fichas dinâmicas e regras específicas precisam de adaptadores por sistema.
- A persistência ainda usa SharedPreferences; Room e sincronização Firebase não estão implementados nesta versão.
- A compilação Android final precisa ser validada pelo GitHub Actions e instalada para testes no aparelho.

## 0.4.0

### Implementado nesta revisão
- Cartões de acesso rápido da tela Campanha agora navegam para as respectivas abas.
- A tela da campanha permite editar e salvar nome e descrição.
- O sistema selecionado na campanha é persistido no aparelho.
- Personagens, criaturas, magias e itens possuem cadastro, listagem, busca, edição e exclusão local.
- Os registros são persistidos em SharedPreferences como JSON e permanecem disponíveis sem internet.
- Registros iniciais demonstrativos podem ser editados ou excluídos.

### Limitações conhecidas
- Esta versão é offline-first, mas ainda não é híbrida com sincronização em nuvem.
- Firebase Authentication/Firestore e regras de segurança ainda precisam ser configurados.
- Os registros usam SharedPreferences/JSON; Room é recomendado antes de crescer o volume de dados.
- O construtor de sistemas ainda armazena fórmulas como texto; não há interpretador seguro de fórmulas.
- Não foi possível compilar nesta sessão porque o ambiente não possui Android SDK/Gradle.
- É necessário compilar e testar no GitHub Actions e em aparelho Android antes de considerar a versão validada.

## 0.9.9 — Expansão de vestimentas do criador pixel art
- Categoria de roupas ampliada de 10 para 20 opções, preservando os índices anteriores dos personagens salvos.
- Adicionados modelos com desenho próprio: armadura de placas, armadura de escamas, brigandina, cavaleiro negro, guarda real, guerreiro tribal, manto de necromante, vestes de clérigo, traje de assassino e traje de nobre.
- Incluídos detalhes de pixel art como ombreiras, rebites, placas, faixas, golas, símbolos e bordados.
- Atualizados `versionCode` para 19 e `versionName` para 0.9.9.
- Validação estática dos índices e alterações realizada; compilação Android não executada neste ambiente.


## 0.9.10
- Adicionados 4 estilos de cabelo pixel art: raspado lateral, trança lateral, topete e coques duplos.
- Adicionadas 6 vestimentas pixel art: armadura rúnica, couraça de gladiador, manto de viajante, vestes druídicas, armadura de sentinela e traje de alquimista.
- Adicionados 3 acessórios de cabeça: máscara de couro, elmo com chifres e capuz aberto.
- Mantida a correção do import `signed` em EngineScreen.


## 0.9.11
- Adicionadas 10 variações masculinas de cabelo: corte militar, pompadour, penteado para trás, mullet, shag médio, cortina repartida, franja bagunçada, risco lateral, cachos curtos e cabelo longo preso.
- Mantidos os índices das opções anteriores para preservar personagens já salvos.


## 0.9.14 — Character Studio: bases corporais iniciais

- Adicionada prévia vetorial de base corporal masculina e feminina na tela do Character Studio.
- Incluídos seis tons de pele selecionáveis.
- Padronizado o enquadramento para futura composição de cabelos, roupas e armaduras em camadas.
- Novos projetos passam a iniciar com base masculina; projetos antigos com base neutra são migrados visualmente para masculina sem apagar os dados salvos.
- Mantido o catálogo PNG vazio até existirem artes finais reais, evitando referências a arquivos inexistentes.
