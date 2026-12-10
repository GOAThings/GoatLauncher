package cc.slokker.goatlauncher.data

/**
 * Os temas prontos (Definições → Aparência): cada um muda de uma vez o fundo, o efeito e a cor do foco, os cantos dos
 * cartões e a disposição. Não se guarda qual se escolheu: o tema em uso é o que bate com as definições, e mudar uma
 * delas depois passa a "Personalizado" ([current] null).
 */
object Themes {
    /** [apply] muda só o que o tema decide; o resto (apps, relógio, ambiente…) fica. */
    data class Theme(val id: String, val apply: (AccountSettings) -> AccountSettings)

    val CALM = Theme("calm") {
        it.copy(
            wallpaper = Wallpaper.DEFAULT,
            focusEffect = AccountSettings.FOCUS_BORDER,
            focusAnimation = AccountSettings.ANIM_NONE,
            focusColor = AccountSettings.COLOR_AUTO,
            cardCorners = AccountSettings.CORNERS_ROUNDED,
            layout = AccountSettings.LAYOUT_ANDROID,
            continueStyle = AccountSettings.STYLE_ROW,
            wallpaperDim = 0,
            wallpaperBlur = false,
            showAppName = true,
        )
    }

    val CINEMA = Theme("cinema") {
        it.copy(
            wallpaper = Wallpaper(Wallpaper.TYPE_NASA, ApodFeed.ID),
            focusEffect = AccountSettings.FOCUS_GLOW,
            focusAnimation = AccountSettings.ANIM_NONE,
            focusColor = AccountSettings.COLOR_AUTO,
            cardCorners = AccountSettings.CORNERS_ROUNDED,
            layout = AccountSettings.LAYOUT_ANDROID,
            continueStyle = AccountSettings.STYLE_SHELF,
            wallpaperDim = 2,
            wallpaperBlur = false,
            showAppName = false,
        )
    }

    val BRIGHT = Theme("bright") {
        it.copy(
            wallpaper = Wallpaper.FREE,
            focusEffect = AccountSettings.FOCUS_SHADOW,
            focusAnimation = AccountSettings.ANIM_NONE,
            focusColor = AccountSettings.COLOR_AUTO,
            cardCorners = AccountSettings.CORNERS_ROUND,
            layout = AccountSettings.LAYOUT_APPLE_TV,
            wallpaperDim = 0,
            wallpaperBlur = false,
            showAppName = true,
        )
    }

    val MINIMAL = Theme("minimal") {
        it.copy(
            wallpaper = Wallpaper.FREE,
            focusEffect = AccountSettings.FOCUS_UNDERLINE,
            focusAnimation = AccountSettings.ANIM_NONE,
            focusColor = "#FFFFFF",
            cardCorners = AccountSettings.CORNERS_SQUARE,
            layout = AccountSettings.LAYOUT_ANDROID,
            continueStyle = AccountSettings.STYLE_ROW,
            wallpaperDim = 3,
            wallpaperBlur = true,
            showAppName = false,
        )
    }

    val ALL = listOf(CALM, CINEMA, BRIGHT, MINIMAL)

    /** O tema que [account] tem agora, ou null ("Personalizado") se alguma das definições do tema foi mudada. */
    fun current(account: AccountSettings): Theme? = ALL.firstOrNull { theme ->
        val themed = theme.apply(account)
        // A disposição Apple TV não usa o estilo do "Continuar a ver": não conta.
        val same = if (themed.layout == AccountSettings.LAYOUT_APPLE_TV) themed.copy(continueStyle = account.continueStyle) else themed
        same == account
    }
}
