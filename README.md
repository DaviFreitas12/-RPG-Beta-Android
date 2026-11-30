# RPG

Aplicativo Android de RPG de mesa **para qualquer sistema e qualquer estilo de jogo** (fantasia, terror, ficção científica, investigação...), feito em Kotlin e Jetpack Compose. Funciona 100% offline, com modo claro e escuro.

**Versão:** 0.10.14 (beta) · **Application ID:** `com.example.rpgsombrio` · **minSdk:** 26 · **targetSdk:** 35

## Funcionalidades

- **Início** — tela de abertura enxuta: campanha atual e atalhos para personagens e dados.
- **Campanhas com mestre** — várias campanhas; quem cria é o mestre e os personagens nascem dentro dela, herdando o sistema. Calculadora de pontos e trava de criação (D&D 5e), nível controlado pelo mestre com assistente de level up, edição livre e atributo extra para o mestre, e fichas dos jogadores com aprovação do mestre.
- **Configurações** — aparência (claro, escuro ou do celular) e informações do app.
- **Personagens, Bestiário e Grimório** — criação guiada (nome, classe e origem), escolha de quais atributos aparecem em cada ficha, fichas com cabeçalho (avatar, PV, CA, iniciativa) e abas Ficha, Combate, Itens e Perfil, guiadas pelo sistema da campanha. Retrato da galeria ou avatar em pixel art.
- **Itens e Traços** — biblioteca de itens (tipo, peso, bônus, dano) e de vantagens/desvantagens com custo em pontos; a ficha tem inventário e orçamento de pontos.
- **Sistemas** — construtor de sistemas próprios (atributos, recursos, perícias, dados, fórmulas). D&D 5e, D&D 2024 e Vampiro vêm como modelos editáveis.
- **Motor de regras** — rolagens (d4–d100), fórmulas com variáveis (`1d20 + DES + PROF`), testes contra CD, iniciativa, turnos, ataques, salvaguardas, condições com duração e salvaguardas contra a morte.
- **Modo mesa** — combate para jogo presencial: todo mundo rola o dado físico e o app só acompanha iniciativa, PV e condições (padrão). O jogador digita o d20 e vê o total já com o bônus.
- **Mesa em rede** — o mestre abre a mesa (endereço + código de 4 dígitos) e os jogadores entram pelos celulares na mesma rede Wi-Fi (ou na zona Wi-Fi do mestre). Eles veem a ordem de iniciativa, "É a sua vez!" e o PV do próprio personagem; das criaturas, só o estado (Ferido, Quase morto...). Cada jogador tem senha pessoal (o app cuida dela), a mesa segue conectada com o app em segundo plano (aviso "Mesa conectada") e o jogador entra na campanha com o mesmo código. Sem internet, sem conta.
- **Arena de combate** — versão animada, em que o app rola os dados (desligue o Modo mesa para usá-la).
- **Visual neutro e colorido** — modo claro e escuro; cada tipo de conteúdo tem a sua cor.
- **Criador de aparência legado** — avatar em pixel art gerado por código; a substituição pelo Character Studio ilustrado está em desenvolvimento.

Os dados ficam no aparelho (SharedPreferences/JSON).

## Estrutura do projeto

```
app/src/main/java/com/example/rpgsombrio/
├── MainActivity.kt        Ponto de entrada
├── engine/                Regras do jogo (Kotlin puro, sem Android) — testadas
│   ├── RpgEngine.kt         dados, fórmulas, ataques, iniciativa
│   ├── SheetEngine.kt       ficha → variáveis e rolagens
│   ├── Conditions.kt        condições e turnos
│   ├── Saves.kt             salvaguardas
│   └── Death.kt             morte e estabilização
├── data/                  Modelos e persistência local
│   └── studio/              modelos de projetos e assets do Studio
│   ├── RpgModels.kt · SheetModels.kt · SystemModels.kt
│   └── UserSystems.kt · CombatStore.kt
└── ui/                    Interface (Jetpack Compose)
    ├── RpgApp.kt            navegação principal
    ├── theme/               paleta clara/escura e tema
    ├── components/          componentes reutilizáveis
    ├── home/ · campaign/    tela de abertura e campanha
    ├── library/ · settings/ biblioteca e configurações
    ├── characters/ · bestiary/ · spellbook/ · items/ · traits/ · systems/
    ├── combat/              motor, arena de batalha e painel de salvaguardas
    └── avatar/              criador legado e Character Studio em evolução

app/src/test/              Testes unitários do motor e dos modelos
docs/                      Arquitetura, roadmap e exemplos
CHANGELOG.md               Histórico de versões
```

A pasta `engine/` não depende de Android, o que permite testar as regras sem emulador.

## Como compilar

Requisitos: Android Studio estável, Android SDK 35 e JDK 17 ou 21.

1. Abra a pasta que contém `settings.gradle.kts` e aguarde o sync do Gradle.
2. APK de teste: **Build > Build APK(s)** → `app/build/outputs/apk/debug/app-debug.apk`.
3. Testes: `gradle testDebugUnitTest`.

O workflow [`.github/workflows/android.yml`](.github/workflows/android.yml) roda os testes e gera o APK debug a cada push.

## Limitações conhecidas

- Sem contas, login ou nuvem. A mesa em rede só vale na mesma rede local, sem QR code. Em segundo plano ela depende do serviço "Mesa conectada"; se o Android matar o app (ou a economia de bateria for agressiva), a conexão cai.
- Sem banco Room; sem exportar/importar backup (reinstalar o app pode perder os dados).
- Itens equipados ainda não alteram atributos (a CA já é alterada).

Veja o [roadmap](docs/roadmap/pendencias.md) para o plano completo.

## Firebase

Não está configurado. Ao ativar, baixe um novo `google-services.json` para o pacote `com.example.rpgsombrio`, coloque-o em `app/` e aplique o plugin `com.google.gms.google-services`. O arquivo é ignorado pelo git de propósito.

## Documentação

- [Índice da documentação](docs/README.md)
- [Histórico de versões](CHANGELOG.md)
