package cc.slokker.goatlauncher.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/*
 * Formato das definições guardadas no disco e na conta (o backend guarda o JSON tal como o recebe, e o site edita-o):
 * "account" (igual em todas as TVs da conta) e "device" (só desta TV). Todas as chaves, cada uma com um valor de
 * exemplo, estão em app/src/test/resources/formats/ (account.json e device.json), e o SettingsFormatTest garante que
 * cada uma se lê e se escreve igual. Os valores possíveis de cada campo estão no companion da classe, junto das
 * constantes (as Definições percorrem as mesmas listas que o fromJson aceita).
 *
 * Um fundo "file" só existe na TV onde foi escolhido; as outras mostram o fundo por defeito.
 * Um fundo "reddit" (o antigo defeito, r/EarthPorn, ou outro subreddit) lê-se como o [Wallpaper.DEFAULT]: o Reddit
 * acabou com o RSS a 13/11/2026 e deixou de ser fonte. Fica gravado assim até à próxima mudança nesta TV.
 * "reddit_min_width" (nome antigo) é a resolução mínima de todas as fotos online.
 *
 * A leitura é tolerante (campos em falta ou com outro tipo ficam no valor por defeito) e a escrita parte
 * do JSON recebido ([raw]), para não apagar campos que uma versão mais nova da app tenha juntado.
 */

data class Wallpaper(val type: String, val value: String) {
    /** Fotos de uma fonte online, uma de cada vez (ver OnlineWallpapers). */
    val isOnlinePhotos: Boolean get() = type == TYPE_WIKIMEDIA || type == TYPE_NASA || type == TYPE_FREE || type == TYPE_TMDB

    /** Um vídeo (dos que vêm com a app, ou um ficheiro da box): ver VideoWallpapers. */
    val isVideo: Boolean get() = type == TYPE_VIDEO

    companion object {
        /**
         * Os fundos desenhados da app (lago, aurora, pôr do sol, grafite), até à 0.11.7. Já não existem: um destes,
         * guardado nesta TV ou vindo de outra da conta, lê-se como as fotos livres da app ([TYPE_FREE]).
         */
        const val LEGACY_TYPE_BUILTIN = "builtin"

        /** As fotos livres (domínio público ou CC0) escolhidas para a app, uma de cada vez (ver FreePhotos); [value] é sempre "all". */
        const val TYPE_FREE = "free"

        /**
         * Um vídeo sem som, em ciclo: [value] é o id de um dos que vêm com a app (ver VideoWallpapers) ou o caminho
         * de um ficheiro da box (começa por "/"; noutra TV da conta não existe e fica o fundo por defeito).
         */
        const val TYPE_VIDEO = "video"
        const val TYPE_URL = "url"

        /** Imagem da box copiada para a app (ver ImageImport). */
        const val TYPE_FILE = "file"

        /**
         * As imagens de uma pasta da box (ou de um disco USB/de rede), uma de cada vez, a mudar de tempos a tempos.
         * [value] é o caminho da pasta; noutra TV da conta não existe e fica o fundo por defeito.
         */
        const val TYPE_FOLDER = "folder"

        /**
         * Imagens de um subreddit, até à 0.9.11 (e o fundo por defeito, r/EarthPorn). O Reddit deixou de dar RSS: um
         * fundo destes, guardado nesta TV ou vindo de outra da conta, lê-se como o [DEFAULT] (ver AccountSettings.fromJson).
         */
        const val LEGACY_TYPE_REDDIT = "reddit"

        /** A imagem do dia do Wikimedia Commons (ver WikimediaFeed); [value] é sempre "potd". */
        const val TYPE_WIKIMEDIA = "wikimedia"

        /** A Astronomy Picture of the Day da NASA (ver ApodFeed); [value] é sempre "apod". */
        const val TYPE_NASA = "nasa"

        /** Os fundos dos 10 filmes mais vistos da semana no TMDB (ver TmdbFeed); [value] é sempre "trending_week". */
        const val TYPE_TMDB = "tmdb"

        /** A imagem do dia do Wikimedia Commons; sem rede (ou antes de chegar) vê-se o fundo escuro do ecrã. */
        val DEFAULT = Wallpaper(TYPE_WIKIMEDIA, WikimediaFeed.ID)

        /** As fotos livres da app (ver [TYPE_FREE]). */
        val FREE = Wallpaper(TYPE_FREE, FreePhotos.ID)
    }
}

/**
 * Um botão do comando que abre [app], ou que faz uma [action] (aí [app] fica vazio). Identifica-se pelo código
 * Android ([keyCode]) e pelo da tecla física ([scanCode]; 0 = qualquer): o botão Netflix da Shield, por exemplo, é o
 * BUTTON_12 com o scan 393, e assim o botão 12 de um comando de jogos fica de fora.
 */
data class ButtonMap(val keyCode: Int, val scanCode: Int, val app: String, val action: ButtonAction? = null) {
    fun matches(keyCode: Int, scanCode: Int) = this.keyCode == keyCode && (this.scanCode == 0 || this.scanCode == scanCode)

    companion object {
        const val MAX = 5
        const val SHIELD_NETFLIX_KEY = 188 + 11 // KEYCODE_BUTTON_12
        const val SHIELD_NETFLIX_SCAN = 393 // KEY_VIDEO
    }
}

/**
 * O que um botão do comando pode fazer além de abrir uma app. O [id] é o que se grava (`"action"` no botão): nunca
 * muda. Uma versão antiga que não conheça a ação ignora o botão.
 */
enum class ButtonAction(val id: String) {
    /** O ecrã inicial (o GoatLauncher), mesmo que outro launcher esteja como ecrã inicial do sistema. */
    HOME("home"),
    /** A app que estava à frente antes da atual (carregar outra vez volta à atual). */
    PREVIOUS_APP("previous_app"),
    /** A pesquisa do sistema (Google TV, Assistente). */
    SEARCH("search"),
    ANDROID_SETTINGS("android_settings"),
    /** As Definições do launcher (as da roda), de qualquer app. */
    LAUNCHER_SETTINGS("launcher_settings"),
    /** Desligar o ecrã (standby), como o botão de energia. */
    SLEEP("sleep"),
    /** O temporizador para desligar: cada toque dá mais tempo (ver SleepTimer.press). */
    SLEEP_TIMER("sleep_timer"),
    ;

    companion object {
        fun of(id: String?): ButtonAction? = entries.firstOrNull { it.id == id }

        /** As que esta TV sabe fazer: desligar o ecrã pela acessibilidade só existe no Android 9 (API 28) ou mais novo. */
        fun available(sdk: Int): List<ButtonAction> = entries.filter { (it != SLEEP && it != SLEEP_TIMER) || sdk >= 28 }
    }
}

/**
 * O botão ([keyCode], [scanCode]) passa a ser o que faz [action], no lugar do que a fazia (que fica sem nada). Com os
 * botões todos ocupados e nenhum com ela, um botão novo não entra.
 */
fun List<ButtonMap>.withAction(action: ButtonAction, keyCode: Int, scanCode: Int): List<ButtonMap> {
    val button = ButtonMap(keyCode, scanCode, "", action)
    val same = indexOfFirst { it.keyCode == keyCode && it.scanCode == scanCode }
    val old = indexOfFirst { it.action == action }
    return when {
        same >= 0 -> mapIndexedNotNull { i, b -> if (i == same) button else b.takeIf { i != old } }
        old >= 0 -> mapIndexed { i, b -> if (i == old) button else b }
        size >= ButtonMap.MAX -> this
        else -> this + button
    }
}

/** Igual em todas as TVs da conta. */
data class AccountSettings(
    val wallpaper: Wallpaper = Wallpaper.DEFAULT,
    val clock24h: Boolean = true,
    val showGreeting: Boolean = true,
    val showContinueWatching: Boolean = true,
    /** O nome de cada app por baixo do banner. */
    val showAppName: Boolean = true,
    /**
     * Disposição do ecrã inicial. "android": separadores Início/Apps e o "Continuar a ver" em [continueStyle];
     * "appletv": sem separador Apps (as apps ficam por baixo da doca dos favoritos) e cartões grandes, como no tvOS.
     */
    val layout: String = LAYOUT_ANDROID,
    /**
     * Só na disposição Apple TV: o ecrã inicial inteiro como o de uma Apple TV (a doca de um lado ao outro e só as horas em
     * cima). Aqui o fundo nunca é um vídeo (ver [fromJson]).
     */
    val fullAppleTv: Boolean = false,
    /**
     * Só na disposição Android. "row": fila de cartões (do favorito com foco) por cima dos favoritos;
     * "shelf": destaque em ecrã inteiro (como o top shelf do tvOS); "spotlight": o destaque com os seguintes ao lado;
     * "carousel": cartões grandes ao centro; "all": como o "spotlight", com uma só lista para todas as apps (não a do
     * favorito com foco). Até à 0.17.1 havia "column", as apps ao lado: lê-se como "row".
     */
    val continueStyle: String = STYLE_ROW,
    /** O tempo (ícone e temperatura) ao lado da saudação, em cima à direita. */
    val showWeather: Boolean = true,
    /** Fundos de fotos online (Wikimedia, NASA): fotos mais estreitas do que isto (px) ficam de fora; 0 = todas (ver [PHOTO_MIN_WIDTHS]). */
    val photoMinWidth: Int = 1920,
    /** De quantos em quantos minutos muda a foto dos fundos que rodam (fotos online e pasta): um dos [WALLPAPER_MINUTES]. */
    val wallpaperMinutes: Int = 30,
    /** Modo ambiente: minutos sem tocar no comando até o ecrã inicial ficar só com o fundo e as horas; 0 = desligado (ver [IDLE_MINUTES]). */
    val idleMinutes: Int = 0,
    /** Com o modo ambiente, o ecrã inicial não deixa a TV adormecer nem começar a proteção de ecrã do sistema. */
    val idleKeepAwake: Boolean = false,
    /** O que mostram o modo ambiente e o protetor de ecrã: um dos [AMBIENT_STYLES] (o fundo e as horas, ou o relógio a ressaltar). */
    val ambientStyle: String = AMBIENT_PHOTOS,
    /** Um tique ao mover com as setas e um clique no OK (ver NavSounds). */
    val navSounds: Boolean = false,
    /** O que a app do YouTube mostra no "Continuar a ver" (com a conta ligada): um dos [YOUTUBE_FEEDS]. */
    val youtubeFeed: String = YT_BOTH,
    /** Língua da app: "auto" (a do sistema) ou um código BCP 47 das 21 do site (ver Strings.LANGUAGES). */
    val language: String = "auto",
    /** Modo noite (botão ao lado da rede): fundo escurecido e, nas fotos online e na pasta, fotos escuras; de dia, claras. */
    val nightMode: Boolean = false,
    /** Dia/noite pela hora da TV (noite das [NIGHT_FROM] às [NIGHT_TO]); carregar no botão desliga-o. */
    val nightAuto: Boolean = false,
    /** Cartão de uma app com foco: um dos FOCUS_EFFECTS (contorno, brilho, vidro, reflexo, aurora, visor, sublinhado, anel, escurecer os outros, só sombra). */
    val focusEffect: String = FOCUS_BORDER,
    /**
     * Animação do efeito de foco: uma das [FOCUS_ANIMATIONS] (ANIM_SHINE: luz a dar a volta ao cartão). Cada efeito só
     * mostra as suas ([focusAnimations]); as outras ficam guardadas mas desenham-se como ANIM_NONE.
     */
    val focusAnimation: String = ANIM_NONE,
    /** Cor do efeito de foco: COLOR_AUTO (contorno branco, brilho da cor da app) ou "#RRGGBB". */
    val focusColor: String = COLOR_AUTO,
    /** Fundo dos ícones escolhidos com fundo transparente: BG_GRAPHITE, BG_NONE (vê-se o fundo do ecrã) ou "#RRGGBB". */
    val iconBackground: String = BG_GRAPHITE,
    /** Escurecer o fundo por trás de tudo, para o texto se ler em qualquer foto: um dos [DIM_LEVELS] (0 = nada, 3 = muito). */
    val wallpaperDim: Int = 0,
    /** Desfocar o fundo (as fotos; os vídeos só no Android 12 ou mais novo). */
    val wallpaperBlur: Boolean = false,
    /** Fundo em vídeo: para enquanto se anda com as setas e continua uns segundos depois da última tecla. */
    val videoPauseBrowse: Boolean = true,
    /** Fundo em vídeo: só anda no Início e nas Apps (nas Definições fica parado). */
    val videoHomeOnly: Boolean = true,
    /** Apps por linha na grelha (separador Apps e a grelha da Apple TV): um dos [APPS_COLUMNS_OPTIONS]. */
    val appsColumns: Int = 5,
    /** Quantos favoritos tem o Início (a doca, a fila ou a coluna): um dos [DOCK_APPS_OPTIONS]. */
    val dockApps: Int = AppGrid.FAVORITES,
    /** Os cantos das apps, um dos [CORNERS]; com os redondos (os da Apple TV), os de todo o ecrã inicial (ver HomeShapes). */
    val cardCorners: String = CORNERS_ROUND,
    /** O tamanho do texto em toda a app: um dos [TEXT_SIZES]. */
    val textSize: String = TEXT_NORMAL,
    /** O relógio da barra de cima: um dos [CLOCK_STYLES] (pequeno à direita, grande à esquerda, com segundos). */
    val clockStyle: String = CLOCK_SMALL,
    /** Os botões da barra de cima: o do dia/noite e o da rede (o das Definições está sempre). */
    val showNightButton: Boolean = true,
    val showNetworkButton: Boolean = true,
    /**
     * A chave da API do TMDB do utilizador (fundo "Filmes da semana", ver TmdbFeed). Na conta vai cifrada (ver SecretBox,
     * "tmdb_key"); uma que não se decifre conta como nenhuma.
     */
    val tmdbKey: SecretText? = null,
    val raw: JsonObject = JsonObject(),
) {
    /** O fundo são os filmes da semana (TMDB). */
    val showsMovies: Boolean get() = wallpaper.type == Wallpaper.TYPE_TMDB

    /**
     * O "Continuar a ver" está no ecrã inicial. Nunca com os filmes da semana, em nenhuma disposição: escolhê-los tapa-o, e
     * volta com qualquer outro fundo (o que a pessoa tinha fica em [showContinueWatching]).
     */
    val continueShown: Boolean get() = showContinueWatching && !showsMovies

    /** Liga ou desliga o "Continuar a ver" (com [style], na disposição Android); ligá-lo com os filmes da semana troca-os pelas fotos livres. */
    fun withContinueWatching(on: Boolean, style: String = continueStyle) =
        copy(showContinueWatching = on, continueStyle = style, wallpaper = if (on && showsMovies) Wallpaper.FREE else wallpaper)

    /** Com o ecrã inteiro como o de uma Apple TV ([fullAppleTv]): um fundo em vídeo passa às fotos livres. */
    fun withFullAppleTv() =
        copy(layout = LAYOUT_APPLE_TV, fullAppleTv = true, wallpaper = if (wallpaper.isVideo) Wallpaper.FREE else wallpaper)

    fun toJson(): JsonObject = raw.deepCopy().apply {
        add("wallpaper", JsonObject().apply {
            addProperty("type", wallpaper.type)
            addProperty("value", wallpaper.value)
        })
        addProperty("clock_24h", clock24h)
        addProperty("show_greeting", showGreeting)
        addProperty("show_continue_watching", showContinueWatching)
        addProperty("show_app_name", showAppName)
        addProperty("layout", layout)
        addProperty("appletv_full", fullAppleTv)
        addProperty("continue_style", continueStyle)
        addProperty("show_weather", showWeather)
        addProperty("reddit_min_width", photoMinWidth)
        addProperty("wallpaper_minutes", wallpaperMinutes)
        addProperty("idle_minutes", idleMinutes)
        addProperty("idle_keep_awake", idleKeepAwake)
        addProperty("ambient_style", ambientStyle)
        addProperty("nav_sounds", navSounds)
        addProperty("youtube_feed", youtubeFeed)
        addProperty("language", language)
        addProperty("night_mode", nightMode)
        addProperty("night_auto", nightAuto)
        addProperty("focus_effect", focusEffect)
        addProperty("focus_animation", focusAnimation)
        addProperty("focus_color", focusColor)
        addProperty("icon_background", iconBackground)
        addProperty("wallpaper_dim", wallpaperDim)
        addProperty("wallpaper_blur", wallpaperBlur)
        addProperty("video_pause_browse", videoPauseBrowse)
        addProperty("video_home_only", videoHomeOnly)
        addProperty("apps_columns", appsColumns)
        addProperty("dock_apps", dockApps)
        addProperty("card_corners", cardCorners)
        addProperty("text_size", textSize)
        addProperty("clock_style", clockStyle)
        addProperty("show_night_button", showNightButton)
        addProperty("show_network_button", showNetworkButton)
        // Cifrada só quando muda: o IV é ao acaso e cifrar de novo a mesma chave mudava a conta a cada gravação.
        val sealed = raw.get("tmdb_key")?.takeIf { it.isJsonPrimitive }?.asString
        when {
            // Uma que esta versão não decifra (de uma app mais nova) fica como está.
            tmdbKey == null -> if (sealed == null || SecretBox.open(sealed) != null) remove("tmdb_key")
            sealed != null && SecretBox.open(sealed) == tmdbKey.value -> Unit
            else -> addProperty("tmdb_key", SecretBox.seal(tmdbKey.value))
        }
    }

    companion object {
        const val STYLE_ROW = "row"
        const val STYLE_SHELF = "shelf"
        const val STYLE_SPOTLIGHT = "spotlight"
        const val STYLE_CAROUSEL = "carousel"
        /** Uma só lista para todas as apps. */
        const val STYLE_ALL = "all"
        /** Pela ordem das Definições. */
        val STYLES = listOf(STYLE_ROW, STYLE_SHELF, STYLE_SPOTLIGHT, STYLE_CAROUSEL, STYLE_ALL)

        const val LAYOUT_ANDROID = "android"
        const val LAYOUT_APPLE_TV = "appletv"
        val LAYOUTS = listOf(LAYOUT_ANDROID, LAYOUT_APPLE_TV)

        /** O fundo e as horas. */
        const val AMBIENT_PHOTOS = "photos"
        /** Ecrã preto com o relógio a ressaltar nas bordas. */
        const val AMBIENT_BOUNCE = "bounce"
        /** Ecrã preto com um relógio grande e esbatido, que muda um pouco de sítio a cada minuto. */
        const val AMBIENT_CLOCK = "clock"
        /** O fundo com as horas, o tempo de hoje em grande e os próximos cinco dias. */
        const val AMBIENT_WEATHER = "weather"
        /** Vídeos filmados do ar a rodar, com as horas, o sítio e o autor (ver AerialVideos). */
        const val AMBIENT_AERIAL = "aerial"
        /** Pela ordem em que o OK os percorre nas Definições. */
        val AMBIENT_STYLES = listOf(AMBIENT_PHOTOS, AMBIENT_AERIAL, AMBIENT_CLOCK, AMBIENT_WEATHER, AMBIENT_BOUNCE)

        /** Escurecer o fundo: nada, pouco, médio, muito (ver [dimAlpha]). */
        val DIM_LEVELS = listOf(0, 1, 2, 3)

        /** O preto por cima do fundo em cada nível de [DIM_LEVELS]. */
        fun dimAlpha(level: Int): Float = when (level) {
            1 -> 0.2f
            2 -> 0.4f
            3 -> 0.6f
            else -> 0f
        }

        val APPS_COLUMNS_OPTIONS = listOf(4, 5, 6)
        val DOCK_APPS_OPTIONS = listOf(4, 5, 6)

        const val CORNERS_SQUARE = "square"
        /**
         * Os pequenos. Gravam-se como "soft": até à 0.16.0 eram os do defeito, como "rounded", e estão assim em todas as
         * instalações, escolhidos ou não; por isso "rounded" lê-se agora como os redondos (o defeito, e os dos temas). Uma
         * TV com a versão antiga não conhece "soft" e mostra os do defeito dela, que são estes.
         */
        const val CORNERS_ROUNDED = "soft"
        const val CORNERS_ROUND = "round"
        val CORNERS = listOf(CORNERS_SQUARE, CORNERS_ROUNDED, CORNERS_ROUND)

        const val TEXT_NORMAL = "normal"
        const val TEXT_LARGE = "large"
        const val TEXT_LARGER = "larger"
        val TEXT_SIZES = listOf(TEXT_NORMAL, TEXT_LARGE, TEXT_LARGER)

        /** Quanto cresce o texto em cada um dos [TEXT_SIZES]. */
        fun textScale(size: String): Float = when (size) {
            TEXT_LARGE -> 1.15f
            TEXT_LARGER -> 1.3f
            else -> 1f
        }

        const val CLOCK_SMALL = "small"
        const val CLOCK_LARGE = "large"
        const val CLOCK_SECONDS = "seconds"
        val CLOCK_STYLES = listOf(CLOCK_SMALL, CLOCK_LARGE, CLOCK_SECONDS)

        /** Modo noite automático sem saber onde a TV está: das 20h às 7h. */
        const val NIGHT_FROM = 20
        const val NIGHT_TO = 7

        const val FOCUS_BORDER = "border"
        const val FOCUS_GLOW = "glow"
        const val FOCUS_SHADOW = "shadow"
        const val FOCUS_GLASS = "glass"
        const val FOCUS_REFLECTION = "reflection"
        const val FOCUS_AURORA = "aurora"
        const val FOCUS_VIEWFINDER = "viewfinder"
        const val FOCUS_UNDERLINE = "underline"
        const val FOCUS_RING = "ring"
        const val FOCUS_DIM = "dim"
        /** Pela ordem em que o OK os percorre nas Definições. */
        val FOCUS_EFFECTS = listOf(
            FOCUS_BORDER, FOCUS_GLOW, FOCUS_GLASS, FOCUS_REFLECTION, FOCUS_AURORA, FOCUS_VIEWFINDER, FOCUS_UNDERLINE, FOCUS_RING,
            FOCUS_DIM, FOCUS_SHADOW,
        )
        const val ANIM_NONE = "none"
        const val ANIM_PULSE = "pulse"
        const val ANIM_BREATH = "breath"
        const val ANIM_SHINE = "shine"
        /** Todas as que se guardam; cada efeito aceita só algumas ([focusAnimations]), por esta ordem. */
        val FOCUS_ANIMATIONS = listOf(ANIM_NONE, ANIM_PULSE, ANIM_BREATH, ANIM_SHINE)

        /** As animações que cada efeito aceita: o vidro e o "escurecer" não têm (o vidro tem o seu brilho a passar). */
        fun focusAnimations(effect: String): List<String> = when (effect) {
            FOCUS_GLASS, FOCUS_DIM, FOCUS_SHADOW -> emptyList()
            FOCUS_VIEWFINDER, FOCUS_UNDERLINE -> listOf(ANIM_NONE, ANIM_PULSE, ANIM_BREATH)
            else -> FOCUS_ANIMATIONS
        }

        const val COLOR_AUTO = "auto"
        const val BG_GRAPHITE = "graphite"
        const val BG_NONE = "none"

        /** Os intervalos das Definições, pela ordem em que o OK os percorre: 5, 15 e 30 min, 1 h, 3 h e um dia. */
        val WALLPAPER_MINUTES = listOf(5, 15, 30, 60, 180, 24 * 60)

        /**
         * A resolução mínima nas Definições (qualquer, Full HD, 2K, 4K), pela ordem do OK. O site pode gravar outro
         * valor (≥ 0): vale na mesma, e o OK passa daí à primeira.
         */
        val PHOTO_MIN_WIDTHS = listOf(0, 1920, 2560, 3840)

        /**
         * O modo ambiente nas Definições (desligado, 1, 2, 5, 10 e 30 min), pela ordem do OK. O site pode gravar outro
         * valor (≥ 0): vale na mesma, e o OK passa daí à primeira.
         */
        val IDLE_MINUTES = listOf(0, 1, 2, 5, 10, 30)

        const val YT_BOTH = "both"
        const val YT_CONTINUE = "continue"
        const val YT_RECOMMENDED = "recommended"
        /** Pela ordem em que o OK os percorre nas Definições: os dois → só a meio → só recomendações. */
        val YOUTUBE_FEEDS = listOf(YT_BOTH, YT_CONTINUE, YT_RECOMMENDED)

        fun fromJson(json: JsonObject?): AccountSettings {
            if (json == null) return AccountSettings()
            val wp = json.obj("wallpaper")
            val type = wp?.str("type")
            val value = wp?.str("value")
            val full = json.bool("appletv_full") ?: false
            return AccountSettings(
                wallpaper = when {
                    // O tema Apple TV só tem imagens paradas (um vídeo pode vir do site, ou de uma TV com uma versão antiga).
                    full && json.str("layout") == LAYOUT_APPLE_TV && type == Wallpaper.TYPE_VIDEO -> Wallpaper.FREE
                    type == null || type == Wallpaper.LEGACY_TYPE_REDDIT || value.isNullOrBlank() -> Wallpaper.DEFAULT
                    // Os desenhos da app já não existem: quem tinha um fica com as fotos livres (também sem rede).
                    type == Wallpaper.LEGACY_TYPE_BUILTIN -> Wallpaper.FREE
                    else -> Wallpaper(type, value)
                },
                clock24h = json.bool("clock_24h") ?: true,
                showGreeting = json.bool("show_greeting") ?: true,
                showContinueWatching = json.bool("show_continue_watching") ?: true,
                showAppName = json.bool("show_app_name") ?: true,
                layout = json.str("layout")?.takeIf { it in LAYOUTS } ?: LAYOUT_ANDROID,
                fullAppleTv = full,
                // O antigo "downunder" (já não existe) passa a fila de cartões. Os estilos novos foram disposições
                // durante uns dias (só em versões de teste): uma dessas disposições guardada passa a ser o estilo.
                continueStyle = (json.str("continue_style")?.takeIf { it in STYLES } ?: STYLE_ROW).let { style ->
                    json.str("layout")?.takeIf { it in STYLES } ?: style
                },
                showWeather = json.bool("show_weather") ?: true,
                photoMinWidth = json.int("reddit_min_width")?.coerceAtLeast(0) ?: 1920,
                wallpaperMinutes = json.int("wallpaper_minutes")?.takeIf { it in WALLPAPER_MINUTES } ?: 30,
                idleMinutes = json.int("idle_minutes")?.coerceAtLeast(0) ?: 0,
                idleKeepAwake = json.bool("idle_keep_awake") ?: false,
                ambientStyle = json.str("ambient_style")?.takeIf { it in AMBIENT_STYLES } ?: AMBIENT_PHOTOS,
                navSounds = json.bool("nav_sounds") ?: false,
                youtubeFeed = json.str("youtube_feed")?.takeIf { it in YOUTUBE_FEEDS } ?: YT_BOTH,
                language = json.str("language") ?: "auto",
                nightMode = json.bool("night_mode") ?: false,
                nightAuto = json.bool("night_auto") ?: false,
                focusEffect = json.str("focus_effect")?.takeIf { it in FOCUS_EFFECTS } ?: FOCUS_BORDER,
                focusAnimation = json.str("focus_animation")?.takeIf { it in FOCUS_ANIMATIONS } ?: ANIM_NONE,
                focusColor = json.str("focus_color")?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: COLOR_AUTO,
                iconBackground = json.str("icon_background")
                    ?.takeIf { it == BG_NONE || it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: BG_GRAPHITE,
                wallpaperDim = json.int("wallpaper_dim")?.coerceIn(DIM_LEVELS.first(), DIM_LEVELS.last()) ?: 0,
                wallpaperBlur = json.bool("wallpaper_blur") ?: false,
                videoPauseBrowse = json.bool("video_pause_browse") ?: true,
                videoHomeOnly = json.bool("video_home_only") ?: true,
                appsColumns = json.int("apps_columns")?.takeIf { it in APPS_COLUMNS_OPTIONS } ?: 5,
                dockApps = json.int("dock_apps")?.takeIf { it in DOCK_APPS_OPTIONS } ?: AppGrid.FAVORITES,
                cardCorners = json.str("card_corners")?.takeIf { it in CORNERS } ?: CORNERS_ROUND,
                textSize = json.str("text_size")?.takeIf { it in TEXT_SIZES } ?: TEXT_NORMAL,
                clockStyle = json.str("clock_style")?.takeIf { it in CLOCK_STYLES } ?: CLOCK_SMALL,
                showNightButton = json.bool("show_night_button") ?: true,
                showNetworkButton = json.bool("show_network_button") ?: true,
                tmdbKey = json.str("tmdb_key")?.let(SecretBox::open)?.takeIf { it.isNotBlank() }?.let(::SecretText),
                raw = json,
            )
        }
    }
}

/** Um sítio escolhido à mão para o tempo e o dia/noite (em vez do que o IP diz). [name] é para mostrar. */
data class Place(val name: String, val lat: Double, val lon: Double)

/** Só desta TV. [apps] é a ordem da fila; as apps instaladas que lá não estão vão para o fim. */
data class DeviceSettings(
    val apps: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** Ícones escolhidos pela pessoa, por pacote (ver CustomIcons para o formato). */
    val icons: Map<String, String> = emptyMap(),
    /** Nomes escolhidos pela pessoa, por pacote (em vez do nome da app). */
    val names: Map<String, String> = emptyMap(),
    /** Apps cujo "Continuar a ver" (ou recomendações do YouTube) não aparece no Início. */
    val noContinue: Set<String> = emptySet(),
    /** Mostrar também as apps sem entrada de TV (só a de telemóvel, ex.: instaladas de um APK), com o ícone. */
    val otherApps: Boolean = false,
    /**
     * App que abre ao ligar a TV (e, com [autostartWake], ao acordar), [autostartDelay] segundos depois (um dos
     * [AUTOSTART_DELAYS] nas Definições; o site pode gravar outro entre 0 e [AUTOSTART_DELAY_MAX]).
     */
    val autostart: String? = null,
    val autostartWake: Boolean = false,
    val autostartDelay: Int = 5,
    /** A app onde a página de um filme o abre (o tema Apple TV, ver MovieApp); null = pergunta-se lá. */
    val movieApp: String? = null,
    /** Botões do comando que abrem uma app ou fazem uma ação (pelo HomeGuardService), no máximo [ButtonMap.MAX]. */
    val buttons: List<ButtonMap> = emptyList(),
    /** Controlo parental (ver ParentalLock): o código guardado com sal e hash; null = desligado. */
    val pin: String? = null,
    /** Apps que pedem o código para abrir. */
    val locked: Set<String> = emptySet(),
    /** As Definições e as mudanças na organização (menu das apps) pedem o código. */
    val lockSettings: Boolean = false,
    /** As apps só ficam bloqueadas entre estas horas (ex.: 20 → 8); null = sempre. */
    val lockFrom: Int? = null,
    val lockTo: Int? = null,
    /**
     * O tempo de ecrã por dia (minutos) nas apps: acabado, todas pedem o código até ao dia seguinte (ver
     * ScreenTime). null = sem limite. As Definições oferecem [DAILY_LIMITS]; o site pode gravar outro até um dia.
     */
    val dailyLimit: Int? = null,
    /** Onde a TV está, para o tempo e o dia/noite; null = pelo IP (pode falhar com VPN). Cada TV tem a sua. */
    val location: Place? = null,
    val raw: JsonObject = JsonObject(),
) {
    /**
     * Estas definições com o controlo parental de [local]: o código, as apps bloqueadas, a proteção, as horas e o
     * tempo por dia (as chaves [PARENTAL_KEYS]; o SettingsRepositoryTest confirma que são só essas).
     */
    fun withParentalOf(local: DeviceSettings) = copy(
        pin = local.pin,
        locked = local.locked,
        lockSettings = local.lockSettings,
        lockFrom = local.lockFrom,
        lockTo = local.lockTo,
        dailyLimit = local.dailyLimit,
    )

    fun toJson(): JsonObject = raw.deepCopy().apply {
        add("apps", JsonArray().apply { apps.forEach(::add) })
        add("hidden", JsonArray().apply { hidden.sorted().forEach(::add) })
        add("icons", JsonObject().apply { icons.toSortedMap().forEach { (pkg, spec) -> addProperty(pkg, spec) } })
        add("names", JsonObject().apply { names.toSortedMap().forEach { (pkg, name) -> addProperty(pkg, name) } })
        add("no_continue", JsonArray().apply { noContinue.sorted().forEach(::add) })
        addProperty("other_apps", otherApps)
        if (autostart != null) addProperty("autostart", autostart) else remove("autostart")
        addProperty("autostart_wake", autostartWake)
        addProperty("autostart_delay", autostartDelay)
        if (movieApp != null) addProperty("movie_app", movieApp) else remove("movie_app")
        remove("netflix_button")
        add("buttons", JsonArray().apply {
            buttons.forEach { b ->
                add(JsonObject().apply {
                    addProperty("key", b.keyCode)
                    addProperty("scan", b.scanCode)
                    if (b.action != null) addProperty("action", b.action.id) else addProperty("app", b.app)
                })
            }
        })
        if (pin != null) addProperty("pin", pin) else remove("pin")
        add("locked", JsonArray().apply { locked.sorted().forEach(::add) })
        addProperty("lock_settings", lockSettings)
        if (lockFrom != null && lockTo != null) add("lock_hours", JsonArray().apply { add(lockFrom); add(lockTo) }) else remove("lock_hours")
        if (dailyLimit != null) addProperty("time_limit", dailyLimit) else remove("time_limit")
        if (location != null) {
            add("location", JsonObject().apply {
                addProperty("name", location.name)
                addProperty("lat", location.lat)
                addProperty("lon", location.lon)
            })
        } else {
            remove("location")
        }
    }

    companion object {
        /**
         * O controlo parental no JSON: ao ligar a TV com um código, estas ficam as desta TV e o resto vem da conta (ver
         * SettingsRepository.link e [withParentalOf]).
         */
        val PARENTAL_KEYS = setOf("pin", "locked", "lock_settings", "lock_hours", "time_limit")

        /** O tempo de ecrã por dia nas Definições (minutos; 0 = sem limite), pela ordem do OK. */
        val DAILY_LIMITS = listOf(0, 30, 60, 90, 120, 180, 240)

        /** A espera do arranque automático nas Definições (segundos), pela ordem do OK. */
        val AUTOSTART_DELAYS = listOf(0, 3, 5, 10, 20)

        /** A maior espera aceite (de outro sítio, ex.: o site); acima disto lê-se este valor. */
        const val AUTOSTART_DELAY_MAX = 120

        fun fromJson(json: JsonObject?): DeviceSettings {
            if (json == null) return DeviceSettings()
            return DeviceSettings(
                apps = json.strings("apps").distinct(),
                hidden = json.strings("hidden").toSet(),
                icons = json.stringMap("icons"),
                names = json.stringMap("names"),
                noContinue = json.strings("no_continue").toSet(),
                otherApps = json.bool("other_apps") ?: false,
                autostart = json.str("autostart")?.takeIf { it.isNotBlank() },
                autostartWake = json.bool("autostart_wake") ?: false,
                autostartDelay = json.int("autostart_delay")?.coerceIn(0, AUTOSTART_DELAY_MAX) ?: 5,
                movieApp = json.str("movie_app")?.takeIf { it.isNotBlank() },
                buttons = json.buttons(),
                pin = json.str("pin")?.takeIf { it.contains(':') },
                locked = json.strings("locked").toSet(),
                lockSettings = json.bool("lock_settings") ?: false,
                lockFrom = json.ints("lock_hours").takeIf { it.size == 2 }?.get(0)?.coerceIn(0, 23),
                lockTo = json.ints("lock_hours").takeIf { it.size == 2 }?.get(1)?.coerceIn(0, 23),
                dailyLimit = json.int("time_limit")?.takeIf { it in 1..24 * 60 },
                location = json.obj("location")?.let { o ->
                    val lat = o.get("lat")?.takeIf { it.isJsonPrimitive }?.asDouble
                    val lon = o.get("lon")?.takeIf { it.isJsonPrimitive }?.asDouble
                    if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) null
                    else Place(o.get("name")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(), lat, lon)
                },
                raw = json,
            )
        }
    }
}

/**
 * O valor depois de [current] nesta lista, como o OK das Definições os percorre: volta ao primeiro depois do último, e
 * também quando [current] não está na lista (um valor gravado pelo site, por exemplo).
 */
fun <T> List<T>.after(current: T): T = getOrElse(indexOf(current) + 1) { first() }

/** null se não for um objeto JSON com pelo menos um campo (o que a conta devolve antes da primeira gravação). */
fun JsonElement?.nonEmptyObject(): JsonObject? =
    this?.takeIf { it.isJsonObject }?.asJsonObject?.takeIf { it.size() > 0 }

private fun JsonObject.obj(name: String): JsonObject? = get(name)?.takeIf { it.isJsonObject }?.asJsonObject

private fun JsonObject.str(name: String): String? =
    get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

private fun JsonObject.bool(name: String): Boolean? =
    get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean

/** Os botões; o antigo "netflix_button" (só o botão Netflix da Shield) passa a ser o primeiro. */
private fun JsonObject.buttons(): List<ButtonMap> {
    val list = get("buttons")?.takeIf { it.isJsonArray }?.asJsonArray
        ?.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val key = o.int("key") ?: return@mapNotNull null
            // Uma ação que esta versão não conheça (de uma mais nova) é ignorada, como um botão sem app.
            ButtonAction.of(o.str("action"))?.let { return@mapNotNull ButtonMap(key, o.int("scan") ?: 0, "", it) }
            val app = o.str("app")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ButtonMap(key, o.int("scan") ?: 0, app)
        }
        .orEmpty()
    if (list.isNotEmpty() || has("buttons")) return list.take(ButtonMap.MAX)
    val netflix = str("netflix_button")?.takeIf { it.isNotBlank() } ?: return emptyList()
    return listOf(ButtonMap(ButtonMap.SHIELD_NETFLIX_KEY, ButtonMap.SHIELD_NETFLIX_SCAN, netflix))
}

private fun JsonObject.int(name: String): Int? =
    get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt

private fun JsonObject.ints(name: String): List<Int> =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray
        ?.mapNotNull { e -> e.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt }
        .orEmpty()

private fun JsonObject.stringMap(name: String): Map<String, String> =
    obj(name)?.entrySet()
        ?.mapNotNull { (k, v) -> v.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.let { k to it.asString } }
        ?.toMap()
        .orEmpty()

private fun JsonObject.strings(name: String): List<String> =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray
        ?.mapNotNull { e -> e.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString }
        .orEmpty()
