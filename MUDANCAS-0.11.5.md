# Mudanças na série 0.11.x (v0.11.0 a v0.11.5)

Todas as etapas do **Plano: criador de fichas para qualquer sistema** foram aplicadas:

- **Etapa 0 e 1 (v0.11.0) — Especificação declarativa de criação (`CreationSpec`)**:
  - Regras de criação declaradas diretamente em `SystemProfile` e `UserSystem` (métodos permitidos, método padrão, orçamento único ou por grupo/categoria de atributos, faixa mínima/máxima, custo por passo ou tabela D&D, array editável, fórmula de rolagem, teto final, limite de perícias, orçamento bloqueante de vantagens/desvantagens, fórmula de PV inicial e passos ativos do assistente).
  - Limpeza de dados legados sem migração de fichas antigas (`SheetStore.clearCharacters`), mantendo o bestiário SRD.
- **Etapa 2 (v0.11.1) — Aba "Criação" no Editor de Sistemas**:
  - Configuração visual completa em `SystemsScreen.kt` (categorias/grupos de atributos, orçamento por grupo, modo bloqueante de traços, fórmulas editáveis de teste/iniciativa/ataque/dano, mini-simulador de pontos e exportação/importação em JSON).
- **Etapa 3 (v0.11.2) — Catálogo de Classes, Origens e Antecedentes**:
  - Nova entidade `CreationOption` (`CreationOptions.kt`) e tela no **Acervo** (`Classes e origens`), com pacote inicial SRD de D&D (Guerreiro, Mago, Ladino, Clérigo, Humano, Elfo, Anão, Acólito, Soldado) aplicando bônus, perícias, salvaguardas, dado de vida e PV inicial.
- **Etapa 4 (v0.11.3) — Assistente de Criação em Passos (`CreationWizard.kt`)**:
  - Fluxo guiado adaptado ao sistema (Conceito, Atributos, Perícias, Traços, Vida, Equipamento, Aparência e Revisão) com salvamento contínuo de rascunho e bloqueio de finalização até cumprir todos os requisitos.
- **Etapa 5 (v0.11.4) — Campanha, Mestre e Revalidação**:
  - Ajustes de orçamento por campanha (`creationBudgetOverride` e `traitBudgetOverride` em `CampaignScreen.kt`) e revalidação completa no celular do mestre (`SheetRules.kt` e `ApprovalHub.kt`).
- **Etapa 6 (v0.11.5) — Exemplos Prontos, Testes e Documentação**:
  - Três sistemas de exemplo prontos para importar no editor de sistemas, novos testes unitários (`CreationOptionsTest.kt`, `CreationRulesTest.kt`) e documentação atualizada.
