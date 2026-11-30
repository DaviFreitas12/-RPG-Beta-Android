# Pendências e roadmap

> Análise feita sobre a 0.9.2, atualizada na 0.9.3 e revisada na 0.9.7. Itens riscados já foram resolvidos. **A seção 0 (no fim do arquivo, "Estado na 0.10.9") é a mais recente; as seções 1 a 7 são históricas e algumas já foram feitas.**

Feita lendo o código e os documentos do projeto e rodando a lógica pura (126 testes passando na análise da 0.9.3; não foram reexecutados na revisão da 0.9.7). Cada item abaixo foi conferido no código, não deduzido dos changelogs.

## 1. Antes de tudo: compilar a interface
A lógica pura é testada, mas **a interface não foi compilada nesta análise**: a revisão da 0.9.7 só conferiu arquivos, imports, versão e ligação da navegação. Vale compilar principalmente as telas mais mexidas desde a 0.9.2 (`CharacterSheetScreen.kt` com as abas, `EngineScreen.kt`, `BattleArena.kt`, `SheetExtras.kt`, `SavePanel.kt`, `HomeScreen.kt`, `SettingsScreen.kt`). Primeiro passo: `gradle assembleDebug`, abrir o Motor e passar por: adicionar combatentes → atacar → salvaguarda com condição → "Próximo turno" até a condição expirar.
- O projeto **não tem Gradle Wrapper** (`gradlew` e a pasta `gradle/` não existem). O CI usa o Gradle instalado na máquina; gere o wrapper (`gradle wrapper --gradle-version 8.9`) para a build ser reproduzível.
- ~~`build.gradle.kts` com versão desatualizada~~ — resolvido: versão 0.9.7 (código 17), igual ao README.

## 2. Higiene do repositório
~~Resolvido na 0.9.3~~: `google-services.json` e os arquivos `.backup` foram removidos e o `.gitignore` agora cobre `google-services.json` em qualquer pasta. **Ainda vale** restringir/rotacionar a chave de API no console do Firebase (o arquivo está no histórico do git).

## 3. Combate — o que ainda não funciona
Em ordem do que mais aparece numa mesa:
1. ~~Salvaguardas contra a morte~~ e 2. ~~PV temporários~~: feitos (ver changelog). Faltam falha dupla em crítico e morte instantânea por dano massivo.
3. **Magia com CD**: a magia não guarda atributo de salvaguarda, CD nem condição, e não existe a variável de CD de magia (8 + PROF + modificador). Hoje o mestre preenche o painel de salvaguarda à mão. O passo natural é a magia/ação da criatura trazer "salvaguarda de DES CD 14, metade do dano" e a tela abrir o painel já preenchido.
4. **Salvaguarda de efeito**: falta "repetir a salvaguarda no fim do turno para acabar com o efeito" e "metade do dano se passar" (sopros, bolas de fogo). Também falta atingir vários alvos de uma vez.
5. **Concentração**: a magia tem o marcador, mas não há controle de concentração nem a salvaguarda de CON ao tomar dano.
6. **Condições só marcadoras**: Agarrado, Enfeitiçado, Exausto e Surdo não mudam nada. Exausto precisa de níveis (varia por sistema).
7. **Duração das condições**: só contam rodadas as aplicadas no Motor; condições marcadas na ficha são indefinidas. A contagem é por turno do afetado (ver changelog), sem opção de "até o início do turno de quem lançou".
8. **Economia de ação**: sem reações, ataque de oportunidade, ações lendárias, rodada de surpresa ou "esperar". Corpo a corpo e à distância ainda são escolhidos à mão.
9. **Resistência "não mágico"/prata** não distingue ataque mágico; criaturas antigas só com o texto livre de resistências não entram no cálculo de dano.
10. As regras de condição seguem o D&D 5e. Em outros sistemas (Vampiro e sistemas próprios) a tabela de condições não é editável.

## 4. Ficha e dados
- Atributos novos por ficha: hoje a ficha só **esconde/mostra** os atributos do sistema (Escolher atributos). Criar um atributo só para um personagem exige um modelo novo (atributos próprios na ficha, ligados às fórmulas) e ainda não existe.
- A criação de ficha ainda não tem teste de interface, nem de gravação/leitura do visual (o `org.json` não roda em teste de unidade comum) nem da chave do avatar (fica em arquivo Compose).
- O app não tem papéis (mestre e jogador): qualquer pessoa que abre o app edita tudo. É o ponto mais distante do objetivo de mesa compartilhada.
- Inspiração existe como marcador e não é usada.
- Não existe **exportar/importar** (backup em arquivo). Tudo mora em `SharedPreferences` como JSON; reinstalar sem o backup automático do Android perde as campanhas. É a proteção mais barata que falta antes de qualquer beta com jogadores.
- `SharedPreferences` com todas as fichas em uma única string não escala bem; o plano já prevê Room.
- Textos fixos em português no código (sem `strings.xml`).

## 5. Produto (já listado em [`../arquitetura/visao-geral.md`](../arquitetura/visao-geral.md), continua tudo pendente)
Autenticação, campanhas multiusuário com convite, regras de autorização no servidor, sincronização offline-first (Room + Firestore), importação do JSON antigo, política de privacidade. Decisões em aberto: jogador edita a ficha livremente ou com aprovação do mestre; monstros e magias globais ou por campanha; o que o convidado enxerga; quais sistemas ganham adaptador completo primeiro.

## 6. Testes
- Cobertos: rolagens, fórmulas, fichas, condições, turnos, salvaguardas, durações.
- Não cobertos: `CombatStore` (grava e lê o combate, inclusive as durações), telas Compose e fluxo de ponta a ponta. Vale adicionar testes de `CombatStore` com Robolectric ou instrumentados, e um teste de interface do fluxo "falha → condição → expira".

## Sugestão de ordem
1. Compilar, corrigir o que a interface acusar, gerar o wrapper e limpar o repositório (itens 1 e 2).
2. Exportar/importar backup (item 4).
3. Magias e ações com CD próprio, metade do dano e repetição de salvaguarda (3.3 e 3.4).


## 7. Mesa em rede — próximos passos (0.9.16)
- **QR code** com endereço e código (hoje o jogador digita o IP). Exige uma biblioteca de QR (ex.: ZXing) ou o ML Kit.
- **Serviço em primeiro plano** no mestre para o servidor sobreviver com a tela apagada ou o app em segundo plano.
- **Condições vindas do jogador** (hoje só o mestre marca) e salvaguardas contra a morte no celular do jogador.
- **Descoberta automática** (NSD/mDNS) como atalho opcional ao IP digitado; em Android costuma ser instável.
- **Teste real em dois ou mais aparelhos**: a camada de rede foi testada em localhost, mas nunca em Wi-Fi nem em zona Wi-Fi.

## Plano das campanhas (0.10.x)
Plano completo em `PLANO-CAMPANHAS.pdf`. Feitas: etapas 1 a 3 (dados e migração, aba Campanhas, personagens na campanha), 4 (calculadora de pontos e trava de criação), 5 (nível controlado pelo mestre) e 6 (poderes do mestre, 0.10.5). A etapa 7 (conexão com a mesa) foi entregue em partes: entrada pelo código (0.10.6), fichas até o mestre (0.10.7) e aprovação (0.10.8); o que sobrou está abaixo.

## Estado na 0.10.9
Plano do multijogador (`PLANO-MULTIJOGADOR-0.10.8.pdf`): **entregue por inteiro** (senha pessoal, mesa em segundo plano, aprovação de fichas). A conferência de 26/11/2026 achou as pendências abaixo. Nada foi compilado nessas análises: rode `gradle testDebugUnitTest assembleDebug` (o CI do GitHub faz isso) antes de levar à mesa.

**Pequenas (feitas na 0.10.9, ver `MUDANCAS-0.10.9.md`)**
- ~~Documentos desatualizados~~ (README, este arquivo, plano do multijogador na pasta).
- ~~Histórico de nível fora do relatório de mudanças~~.
- ~~Senha pessoal só valia na luta~~: agora vale também na entrada na campanha, no envio e na consulta de fichas.
- ~~Aviso ao mestre só vibrava~~: agora há notificação com o número de pedidos.
- Compilar e testar: **continua pendente** (precisa do GitHub ou do Android Studio).

**Difíceis (ainda faltam, nesta ordem)**
1. ~~O nível que o mestre dá não chega ao jogador~~: feito na 0.10.10 (linha `LV` no `PULL` e alinhamento nos dois lados; ver `MUDANCAS-0.10.10.md`). Falta testar em dois celulares.
2. ~~Revalidação no celular do mestre~~: feita na 0.10.11 (`engine/SheetRules.kt`; ver `MUDANCAS-0.10.11.md`). Falta ver os avisos num pedido real.
3. ~~Entrada única~~: feita na 0.10.12 (campanha do jogador acompanha o mestre; endereço e código preenchidos) e na 0.10.14 (entra na mesa sozinho quando o mestre a abre, também ao abrir o app; sair de propósito desliga; ver `MUDANCAS-0.10.14.md`). Falta testar em dois celulares.
4. ~~A vida da luta não volta para a ficha do jogador~~: feito na 0.10.13 (na luta vale o mestre, fora dela o jogador; linha `LS` no `PULL`; ver `MUDANCAS-0.10.13.md`). Falta testar em dois celulares.
5. Itens, magias e características criados pelo jogador aparecem como "desconhecido" para o mestre; a foto da ficha não é enviada.

