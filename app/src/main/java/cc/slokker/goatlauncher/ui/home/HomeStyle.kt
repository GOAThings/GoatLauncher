package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.ui.Screen
import cc.slokker.goatlauncher.ui.Strings

/**
 * Como é o ecrã inicial: a disposição (Android TV ou Apple TV) e, na Android, o estilo do "Continuar a ver"
 * (Definições → Aparência). Guarda-se como as duas strings de sempre ([layout], [continueStyle]); aqui fica o que
 * cada um quer dizer, num só sítio, para o ecrã inicial, a pré-visualização e as Definições.
 * Um estilo novo é uma entrada nova: os `when (style)` sem `else` não compilam até ele ter o seu ramo.
 */
enum class HomeStyle(val layout: String, val continueStyle: String?) {
    /** Uma fila de cartões por cima dos favoritos. */
    CardRow(AccountSettings.LAYOUT_ANDROID, AccountSettings.STYLE_ROW),

    /** O conteúdo mais recente em destaque, a encher o ecrã. */
    Shelf(AccountSettings.LAYOUT_ANDROID, AccountSettings.STYLE_SHELF),

    /** Como [Shelf], com o painel "A seguir" ao lado. */
    Spotlight(AccountSettings.LAYOUT_ANDROID, AccountSettings.STYLE_SPOTLIGHT),

    /** Um carrossel de cartões grandes por cima dos favoritos. */
    Carousel(AccountSettings.LAYOUT_ANDROID, AccountSettings.STYLE_CAROUSEL),

    /** Como [Spotlight], mas com uma só lista para todas as apps (não a do favorito com foco), a mais recente primeiro. */
    AllApps(AccountSettings.LAYOUT_ANDROID, AccountSettings.STYLE_ALL),

    /** Disposição Apple TV: cartões grandes, a doca dos favoritos e as outras apps por baixo; sem separador Apps. */
    AppleTv(AccountSettings.LAYOUT_APPLE_TV, null),

    /** O tema Apple TV: a mesma disposição, com o ecrã inteiro como o de uma Apple TV (ver AppleTvHome). */
    FullAppleTv(AccountSettings.LAYOUT_APPLE_TV, null),
    ;

    /** As duas da Apple TV: a doca e, a descer, as outras apps. */
    val isAppleTv: Boolean get() = this == AppleTv || this == FullAppleTv

    /** Há separador Apps (na Apple TV as outras apps estão no Início, por baixo da doca). */
    val hasAppsTab: Boolean get() = !isAppleTv

    /**
     * Para onde se sai das Definições, abertas em [from]: volta-se lá. Se entretanto se passou à Apple TV, as Apps já não
     * existem e é o Início (Voltar pedia as Apps, nada mudava, e não se saía das Definições).
     */
    fun afterSettings(from: Screen): Screen = if (from == Screen.Apps && hasAppsTab) Screen.Apps else Screen.Home

    /** O destaque em grande por cima dos favoritos (ShelfHero), com ‹ › a passar pelos conteúdos; a imagem dele enche o ecrã. */
    val shelfHero: Boolean get() = this == Shelf || this == Spotlight || this == AllApps

    /** O nome do estilo do "Continuar a ver" (só os da disposição Android). */
    fun styleLabel(s: Strings): String = when (this) {
        CardRow -> s.styleRow
        Shelf -> s.styleShelf
        Spotlight -> s.styleSpotlightNext
        Carousel -> s.styleCarousel
        AllApps -> s.styleAllApps
        AppleTv -> APPLE_TV_NAME
        FullAppleTv -> s.layoutAppleFull
    }

    /** "Apple TV" ou "Android TV · Destaque" (o resumo na página principal das Definições). */
    fun label(s: Strings): String = if (isAppleTv) styleLabel(s) else "$ANDROID_TV_NAME · ${styleLabel(s)}"

    companion object {
        /** Os nomes das disposições (nomes próprios: não se traduzem). */
        const val ANDROID_TV_NAME = "Android TV"
        const val APPLE_TV_NAME = "Apple TV"

        /** Os estilos da disposição Android, pela ordem das Definições ([AccountSettings.STYLES]). */
        val ANDROID: List<HomeStyle> = entries.filter { it.continueStyle != null }

        /** O estilo destas definições. Um estilo desconhecido é a fila de cartões (como lê o fromJson). */
        fun of(account: AccountSettings): HomeStyle =
            of(account.layout, account.continueStyle).let { if (it == AppleTv && account.fullAppleTv) FullAppleTv else it }

        fun of(layout: String, continueStyle: String): HomeStyle =
            if (layout == AccountSettings.LAYOUT_APPLE_TV) AppleTv else ANDROID.firstOrNull { it.continueStyle == continueStyle } ?: CardRow
    }
}
