package cc.slokker.goatlauncher.ui.theme

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import cc.slokker.goatlauncher.R

/** Cores da GoatTV, para as duas apps parecerem da mesma família. */
object GoatColors {
    val Sky = Color(0xFF38BDF8)
    val Indigo = Color(0xFF818CF8)
    val Background = Color(0xFF05070D)

    // Cores de texto ao estilo Apple (label / secondaryLabel / tertiaryLabel).
    val Text = Color(0xFFF5F5F7)
    val TextDim = Color(0xD9EBEBF5)
    val TextFaint = Color(0x99EBEBF5)

    /** Elemento com foco: vidro claro, texto branco e contorno no gradiente da marca. */
    val Focus = Color(0x33FFFFFF)
    val OnFocus = Text

    val Error = Color(0xFFFF6961)

    val Accent = Brush.linearGradient(listOf(Sky, Indigo))

    /** O símbolo de uma versão nova na roda das Definições: o gradiente da marca, mais fundo para a seta branca se ver. */
    val Badge = Brush.linearGradient(listOf(Color(0xFF26ADF2), Color(0xFF6B7BF5)))

    // Paleta GOAT (a do site e das outras apps): o separador aberto e o botão principal na cor da marca, e o foco
    // num anel azul-claro em vez de branco.
    val Brand = Color(0xFF2B3B79)
    val FocusRing = Color(0xFF7C92E0)

    /** O fundo dos botões e controlos sem foco (vidro claro): a barra dos separadores, os botões, as teclas do código. */
    val ControlFill = Color.White.copy(alpha = 0.14f)

    /** O fundo escuro dos cartões de conteúdo, por trás da imagem (vê-se nos logos e enquanto a imagem carrega). */
    val CardSurface = Color(0xFF1C2333)

    /** O vidro por defeito (ver glass()): os painéis por cima do ecrã inicial, como o "A seguir". */
    val GlassTint = Color(0x99111522)

    /** O vidro quase opaco das janelas pequenas por cima de tudo: menu da app, mudar o nome, o código. */
    val PanelTint = Color(0xF0111522)

    /** O vidro das folhas grandes por cima do ecrã: escolher o ícone, ligar a conta. */
    val SheetTint = Color(0xE6111522)
}

/** Margens de segurança de TV (overscan). */
val TvSafePadding = PaddingValues(horizontal = 48.dp, vertical = 27.dp)

/** Inter 4 (OFL): the free font closest to SF Pro, the font of every Goat app. */
private fun weight(w: Int) = Font(
    R.font.inter,
    weight = FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val GoatFont = FontFamily(weight(300), weight(400), weight(500), weight(600), weight(700), weight(800))

/** Algarismos todos da mesma largura ("tnum"), para horas que mudam: no Inter o "1" é mais estreito e o
 * texto à volta mexia-se. Não vai no relógio grande do modo ambiente, onde os buracos à volta do "1" se notam. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

private fun TextStyle.apple(size: Int? = null, w: Int? = null, tracking: Float? = null) = copy(
    fontFamily = GoatFont,
    fontSize = size?.sp ?: fontSize,
    fontWeight = w?.let { FontWeight(it) } ?: fontWeight,
    letterSpacing = tracking?.sp ?: letterSpacing,
)

private val GoatTypography = Typography().run {
    copy(
        displayLarge = displayLarge.apple(w = 700, tracking = -1f),
        displayMedium = displayMedium.apple(w = 700, tracking = -0.8f),
        displaySmall = displaySmall.apple(w = 700, tracking = -0.5f),
        headlineLarge = headlineLarge.apple(w = 700, tracking = -0.5f),
        headlineMedium = headlineMedium.apple(w = 700, tracking = -0.4f),
        headlineSmall = headlineSmall.apple(w = 600, tracking = -0.3f),
        titleLarge = titleLarge.apple(w = 600, tracking = -0.2f),
        titleMedium = titleMedium.apple(w = 600, tracking = 0f),
        titleSmall = titleSmall.apple(w = 600, tracking = 0f),
        bodyLarge = bodyLarge.apple(w = 400, tracking = 0f),
        bodyMedium = bodyMedium.apple(w = 400, tracking = 0f),
        bodySmall = bodySmall.apple(w = 400, tracking = 0f),
        labelLarge = labelLarge.apple(w = 600, tracking = 0f),
        labelMedium = labelMedium.apple(w = 600, tracking = 0.2f),
        labelSmall = labelSmall.apple(w = 600, tracking = 0.4f),
    )
}

/** Título do destaque do "Continuar a ver" (o episódio ou filme). */
val ShelfTitleStyle = TextStyle(fontFamily = GoatFont, fontWeight = FontWeight(700), fontSize = 54.sp, letterSpacing = (-1.2).sp, lineHeight = 60.sp)

@Composable
fun GoatTheme(content: @Composable () -> Unit) {
    // Em árabe, o espaçamento entre letras parte as ligações da escrita: tira-se de toda a tipografia.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val typography = if (rtl) GoatTypography.withoutTracking() else GoatTypography
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GoatColors.Sky,
            onPrimary = GoatColors.OnFocus,
            secondary = GoatColors.Indigo,
            onSecondary = GoatColors.OnFocus,
            background = GoatColors.Background,
            onBackground = GoatColors.Text,
            surface = Color.Transparent,
            onSurface = GoatColors.Text,
            surfaceVariant = Color(0x1FFFFFFF),
            onSurfaceVariant = GoatColors.TextDim,
            inverseSurface = GoatColors.Focus,
            inverseOnSurface = GoatColors.OnFocus,
            error = GoatColors.Error,
            border = Color(0x33FFFFFF),
        ),
        typography = typography,
    ) {
        // Sem isto, o Text do tv-material fora de um Surface fica preto.
        CompositionLocalProvider(
            LocalContentColor provides GoatColors.Text,
            LocalTextStyle provides typography.bodyLarge,
            content = content,
        )
    }
}

private fun Typography.withoutTracking() = copy(
    displayLarge = displayLarge.copy(letterSpacing = 0.sp), displayMedium = displayMedium.copy(letterSpacing = 0.sp),
    displaySmall = displaySmall.copy(letterSpacing = 0.sp), headlineLarge = headlineLarge.copy(letterSpacing = 0.sp),
    headlineMedium = headlineMedium.copy(letterSpacing = 0.sp), headlineSmall = headlineSmall.copy(letterSpacing = 0.sp),
    titleLarge = titleLarge.copy(letterSpacing = 0.sp), titleMedium = titleMedium.copy(letterSpacing = 0.sp),
    titleSmall = titleSmall.copy(letterSpacing = 0.sp), labelLarge = labelLarge.copy(letterSpacing = 0.sp),
    labelMedium = labelMedium.copy(letterSpacing = 0.sp), labelSmall = labelSmall.copy(letterSpacing = 0.sp),
)

/** Espaçamento entre letras, mas nenhum nas línguas da direita para a esquerda (árabe). */
@Composable
fun tracking(sp: Float): TextUnit = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0.sp else sp.sp
