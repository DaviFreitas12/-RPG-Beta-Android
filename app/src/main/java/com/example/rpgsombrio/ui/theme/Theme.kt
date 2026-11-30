package com.example.rpgsombrio.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.view.WindowCompat

/** Como o app escolhe entre as paletas clara e escura. */
enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Escuro") }

/**
 * Estado global da paleta. As cores abaixo (Night, Panel, Brand...) consultam este objeto,
 * então qualquer tela que as use se atualiza sozinha ao trocar o modo.
 */
object RpgPalette {
    private const val PREFS = "rpg_local"
    private const val KEY = "theme_mode"

    var mode by mutableStateOf(ThemeMode.DARK)
        private set
    private var systemDark by mutableStateOf(false)

    val dark: Boolean
        get() = when (mode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    /** Lê a preferência salva e o modo atual do sistema. Chamado uma vez ao abrir o app. */
    fun init(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode = ThemeMode.values().firstOrNull { it.name == saved } ?: ThemeMode.DARK
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        systemDark = night == Configuration.UI_MODE_NIGHT_YES
    }

    fun setMode(context: Context, newMode: ThemeMode) {
        mode = newMode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, newMode.name).apply()
    }
}

private fun pick(light: Long, dark: Long): Color = Color(if (RpgPalette.dark) dark else light)

// Dark fantasy. Escuro: breu quente, ouro envelhecido e pergaminho. Claro: pergaminho, bronze e carmesim.
// O vermelho continua reservado para dano e perigo (Danger); os botões e destaques usam ouro/bronze.
internal val Night: Color get() = pick(0xFFE9DEC6, 0xFF0B0908)        // fundo
internal val Panel: Color get() = pick(0xFFF4ECDA, 0xFF15110F)        // cartões
internal val Panel2: Color get() = pick(0xFFDFD2B4, 0xFF211B16)       // superfícies elevadas, campos, pílulas
internal val Brand: Color get() = pick(0xFF6B4A12, 0xFFB8892E)        // botões principais (bronze / ouro velho)
internal val Accent: Color get() = pick(0xFF7A1D22, 0xFFE0BB6A)       // títulos de seção, ícones e destaques (carmesim / ouro)
internal val OnBrand: Color get() = pick(0xFFF6EBD2, 0xFF1A1208)      // texto sobre Brand/Accent
internal val Ink: Color get() = pick(0xFF2A1F14, 0xFFE8DCC4)          // texto principal (tinta / pergaminho)
internal val Muted: Color get() = pick(0xFF665641, 0xFFA39580)        // texto secundário
internal val Danger: Color get() = pick(0xFFB3261E, 0xFFE0545C)       // dano e alertas
internal val Hairline: Color get() = pick(0x336B4A12, 0x33C9A24B)     // contornos discretos (com um toque de ouro)
internal val OutlineColor: Color get() = pick(0xFFB9A783, 0xFF4A3F33) // bordas de campos

// Cores de apoio. Estados: Good (ok), Warn (atenção), Danger (dano). Categorias do Acervo: Coral, Violet, Amber, Sky.
// O vermelho fica reservado para dano e perigo; nenhuma categoria usa tons próximos dele.
internal val Good: Color get() = pick(0xFF2F6B2F, 0xFF86B36B)
internal val Warn: Color get() = pick(0xFF9A5B00, 0xFFE0A33A)
internal val Sky: Color get() = pick(0xFF1F4E8C, 0xFF84A9CC)
internal val Violet: Color get() = pick(0xFF5B3A9B, 0xFFA98FCE)
internal val Coral: Color get() = pick(0xFFB4501F, 0xFFDB7C4E)
internal val Amber: Color get() = pick(0xFF8A5A00, 0xFFD6A23E)

/** Fonte de toda a interface. Serifada (a do sistema) para o clima de grimório; troque por FontFamily.Default para voltar. */
private val RpgFont: FontFamily = FontFamily.Serif

/**
 * O Material usa alturas de linha fixas (24sp no corpo), que ficam enormes quando o texto
 * tem fonte menor (12-13sp). Com altura proporcional (em) o espaçamento acompanha o tamanho.
 */
private fun TextStyle.tight(factor: Float = 1.4f) = copy(lineHeight = factor.em)

private val RpgTypography: Typography = Typography().let { t0 ->
    val t = Typography(
        displayLarge = t0.displayLarge.copy(fontFamily = RpgFont), displayMedium = t0.displayMedium.copy(fontFamily = RpgFont), displaySmall = t0.displaySmall.copy(fontFamily = RpgFont),
        headlineLarge = t0.headlineLarge.copy(fontFamily = RpgFont), headlineMedium = t0.headlineMedium.copy(fontFamily = RpgFont), headlineSmall = t0.headlineSmall.copy(fontFamily = RpgFont),
        titleLarge = t0.titleLarge.copy(fontFamily = RpgFont), titleMedium = t0.titleMedium.copy(fontFamily = RpgFont), titleSmall = t0.titleSmall.copy(fontFamily = RpgFont),
        bodyLarge = t0.bodyLarge.copy(fontFamily = RpgFont), bodyMedium = t0.bodyMedium.copy(fontFamily = RpgFont), bodySmall = t0.bodySmall.copy(fontFamily = RpgFont),
        labelLarge = t0.labelLarge.copy(fontFamily = RpgFont), labelMedium = t0.labelMedium.copy(fontFamily = RpgFont), labelSmall = t0.labelSmall.copy(fontFamily = RpgFont)
    )
    t.copy(
        headlineLarge = t.headlineLarge.tight(1.2f), headlineMedium = t.headlineMedium.tight(1.2f), headlineSmall = t.headlineSmall.tight(1.25f),
        titleLarge = t.titleLarge.tight(1.25f), titleMedium = t.titleMedium.tight(1.3f), titleSmall = t.titleSmall.tight(1.3f),
        bodyLarge = t.bodyLarge.tight(), bodyMedium = t.bodyMedium.tight(), bodySmall = t.bodySmall.tight(),
        labelLarge = t.labelLarge.tight(1.3f), labelMedium = t.labelMedium.tight(1.3f), labelSmall = t.labelSmall.tight(1.3f)
    )
}

@Composable
internal fun RpgTheme(content: @Composable () -> Unit) {
    val dark = RpgPalette.dark
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = Accent, onPrimary = OnBrand,
        secondary = Brand, onSecondary = OnBrand,
        tertiary = Accent,
        background = Night, onBackground = Ink,
        surface = Panel, onSurface = Ink,
        surfaceVariant = Panel2, onSurfaceVariant = Muted,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = Night, surfaceContainerLow = Panel, surfaceContainer = Panel,
        surfaceContainerHigh = Panel2, surfaceContainerHighest = Panel2,
        primaryContainer = Panel2, onPrimaryContainer = Ink,
        secondaryContainer = Brand.copy(alpha = .22f), onSecondaryContainer = Ink,
        outline = OutlineColor, outlineVariant = Hairline,
        error = Danger
    )
    // Ícones da barra de status e de navegação seguem o modo escolhido.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = RpgTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(8.dp),
            large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp)
        )
    ) {
        ProvideTextStyle(TextStyle(fontFamily = RpgFont)) { content() }
    }
}
