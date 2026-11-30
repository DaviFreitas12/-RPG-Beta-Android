# 0.10.19 · Visual dark fantasy

Troca de identidade visual feita só no tema (`ui/theme/Theme.kt`), já que todas as telas usam os mesmos tokens (Night, Panel, Brand, Accent, Ink, Muted...).

- Paletas escura e clara (pergaminho) novas; `Hairline` com toque de ouro.
- `RpgFont = FontFamily.Serif` aplicada à tipografia e ao texto sem estilo. Para voltar à fonte antiga, troque por `FontFamily.Default`.
- Formas (`Shapes`) menos arredondadas. Cartões com `RoundedCornerShape` fixo dentro das telas não mudam.
- Modo padrão: Escuro. Fundo da janela (`colors.xml`) escuro desde o primeiro frame.

Não mudou: cores semânticas de dano em `CombatActionCard.kt`, ícone do app.
