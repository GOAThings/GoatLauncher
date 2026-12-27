package cc.slokker.goatlauncher.ui.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.slokker.goatlauncher.data.Film
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import kotlin.math.abs
import kotlin.math.roundToInt

/** O que pode estar por cima do Início, com o foco, enquanto está aberto. */
internal sealed interface Overlay {
    /** O menu de uma app (pressão longa), desenhado por cima do ecrã. */
    data class Menu(val app: LauncherApp) : Overlay

    /** O menu de um conteúdo do "Continuar a ver" (pressão longa), junto de [at]. */
    data class Title(val item: WatchNextItem, val at: MenuAnchor) : Overlay

    /** Em que app se vê um filme (na página dele, no tema Apple TV), a sair do botão que está em [at]. */
    data class MovieIn(val film: Film, val at: MenuAnchor) : Overlay

    /** Mudar o nome (uma janela à parte). */
    data class Rename(val app: LauncherApp) : Overlay

    /** Mudar o ícone (uma janela à parte). */
    data class Icon(val app: LauncherApp) : Overlay

    /** O pedido do código do controlo parental (aberto pelo ViewModel). */
    data object Pin : Overlay

    /** Ligar o "Manter como ecrã inicial" (uma janela à parte, só da primeira vez: ver o ViewModel). */
    data object HomeSetup : Overlay
}

/**
 * O estado do ecrã inicial que não é do ViewModel: a app com foco, para onde o foco tem de ir, o "mover" e o que está
 * por cima (menu, mudar o nome, mudar o ícone, o código). Uma só regra para o foco: quem abre algo por cima não mexe no
 * foco; ao fechar, o foco volta para onde estava (ver [close]). Enquanto o código está aberto, os pedidos de foco do
 * Início esperam ([holdsFocus]).
 * [pinShown] diz se o código está à vista agora (o ViewModel decide; lê-se já, sem esperar pela composição).
 */
@Stable
internal class HomeState(initialFocus: String?, private val pinShown: () -> Boolean = { false }) {
    /** A app que tem (ou teve por último) o foco. */
    var focusedPkg by mutableStateOf(initialFocus)

    /** A app para onde o foco vai no próximo pedido ([focusRequest] muda a cada [focusApp]). */
    var targetPkg by mutableStateOf(initialFocus)
    var focusRequest by mutableIntStateOf(0)
        private set

    /** O foco volta ao "Continuar a ver" (ao conteúdo cujo menu se fechou) quando isto muda. */
    var sectionRequest by mutableIntStateOf(0)
        private set

    /** O conteúdo que se tirou da lista no menu dele (o id), até o foco voltar: antes disso a lista ainda o pode ter. */
    var removedTitle: Long? = null
        private set

    /** O lugar que ele tinha: numa fila de cartões, o foco fica no que passa a estar aí. */
    var returnCard by mutableIntStateOf(0)
        private set

    /** A app a mudar de lugar (null fora do "mover"). */
    var moving by mutableStateOf<String?>(null)
        private set

    /** Quando acabou o último "mover" (uptime em ms). */
    private var moveEndedAt by mutableLongStateOf(0L)

    /** As Definições voltam a pôr o foco na primeira linha quando isto muda (o código fechou-se por cima delas). */
    var settingsRefocus by mutableIntStateOf(0)
        private set

    /** As Definições puxam o foco para dentro delas quando isto muda (ver [HomeAction.FocusSettings]). */
    var settingsRescue by mutableIntStateOf(0)
        private set

    fun rescueSettings() {
        settingsRescue++
    }

    private val overlays = mutableStateListOf<Overlay>()

    /** O que está por cima agora (o último aberto). */
    val overlay: Overlay? get() = overlays.lastOrNull()

    val menu: LauncherApp? get() = overlays.lastOrNull { it is Overlay.Menu }?.let { (it as Overlay.Menu).app }
    val titleMenu: Overlay.Title? get() = overlays.lastOrNull { it is Overlay.Title } as Overlay.Title?
    val movieMenu: Overlay.MovieIn? get() = overlays.lastOrNull { it is Overlay.MovieIn } as Overlay.MovieIn?

    /** Está um menu por cima do Início (o de uma app, o de um conteúdo ou o de um filme). */
    val menuOpen: Boolean get() = overlays.any { it.isMenu }
    private val Overlay.isMenu get() = this is Overlay.Menu || this is Overlay.Title || this is Overlay.MovieIn
    val renaming: LauncherApp? get() = overlays.lastOrNull { it is Overlay.Rename }?.let { (it as Overlay.Rename).app }
    val choosingIcon: LauncherApp? get() = overlays.lastOrNull { it is Overlay.Icon }?.let { (it as Overlay.Icon).app }

    /** Uma janela à parte (mudar o nome ou o ícone) está aberta: as teclas dela não passam pelo Início. */
    val dialogOpen: Boolean get() = overlays.any { it is Overlay.Rename || it is Overlay.Icon || it is Overlay.HomeSetup }

    val homeSetup: Boolean get() = Overlay.HomeSetup in overlays

    /** O código tem o foco: um pedido de foco do Início espera que feche (e é ele que o devolve). */
    val holdsFocus: Boolean get() = pinShown()

    /** Põe o foco na app [pkg] (no banner dela), assim que puder. */
    fun focusApp(pkg: String?) {
        targetPkg = pkg
        focusRequest++
    }

    /** Abre [overlay] por cima (o foco passa para ele; quem o abre não mexe no foco). */
    fun open(overlay: Overlay) {
        if (overlay !in overlays) overlays += overlay
    }

    /**
     * Fecha [overlay] e devolve o foco para onde estava: o menu ao banner da app, ou ao conteúdo; o código ao que estava
     * por baixo dele (as Definições, se estiverem abertas, ou a última app com foco). Mudar o nome e o ícone são janelas à parte: ao
     * fecharem, a janela do Início volta a ter o foco onde o tinha (no banner), por isso não se pede nada. Se outra
     * coisa ficou por cima (ex.: o código certo abriu o menu), é essa que tem o foco, e nada muda.
     */
    fun close(overlay: Overlay, onSettings: Boolean = false, lastFavorite: () -> String? = { null }) {
        if (!overlays.remove(overlay)) return
        if (overlays.isNotEmpty()) return
        when (overlay) {
            is Overlay.Menu -> focusApp(overlay.app.packageName)
            is Overlay.Title -> sectionRequest++
            // Volta à página do filme, que está aberta por baixo.
            is Overlay.MovieIn -> focusApp(focusedPkg)
            is Overlay.Rename, is Overlay.Icon, Overlay.HomeSetup -> Unit
            Overlay.Pin -> if (onSettings) settingsRefocus++ else focusApp(focusedPkg ?: lastFavorite())
        }
    }

    /** Fecha o menu (Voltar, ou uma das suas ações): o foco volta ao banner da app, ou ao conteúdo. */
    fun closeMenu() {
        overlays.lastOrNull { it.isMenu }?.let { close(it) }
    }

    /** "Tirar desta lista" no menu do conteúdo [id], que está no lugar [index] dela: fecha-o, e o foco fica nesse lugar. */
    fun closeRemoved(id: Long, index: Int) {
        removedTitle = id
        returnCard = index
        closeMenu()
    }

    /** O foco já voltou ao "Continuar a ver": a próxima vez que lá se entrar é outra vez pelo princípio. */
    fun returned() {
        removedTitle = null
        returnCard = 0
    }

    /** O botão Home: fecha o menu e o ícone sem devolver o foco (o Início põe-no no primeiro favorito). */
    fun dismissForHome() {
        overlays.removeAll { it.isMenu || it is Overlay.Icon }
    }

    fun startMove(pkg: String) {
        moving = pkg
    }

    /** Acaba o "mover" (se estava a mover). Devolve true se acabou agora (para o ViewModel guardar a ordem). */
    fun endMove(now: Long): Boolean {
        if (moving == null) return false
        moving = null
        moveEndedAt = now
        return true
    }

    /** O OK que confirma a posição ao acabar de mover não pode também abrir a app ([MOVE_CLICK_GUARD_MS]). */
    fun clickOpensApp(now: Long): Boolean = now - moveEndedAt > MOVE_CLICK_GUARD_MS

    companion object {
        /** Depois de acabar de mover, um clique na app durante este tempo não a abre (é o OK que confirmou a posição). */
        const val MOVE_CLICK_GUARD_MS = 600L

        /** A app que fica com o foco quando [pkg] sai da fila dos [favorites]: a seguinte, ou a anterior. */
        fun neighbour(favorites: List<String>, pkg: String): String? {
            val i = favorites.indexOf(pkg)
            return favorites.getOrNull(i + 1) ?: favorites.getOrNull(i - 1)
        }
    }
}

/**
 * O conteúdo em destaque: o lugar dele ([index]) na lista que começa por [first] (WatchNextItem.contentKey). Quando o
 * primeiro dela passa a ser outro (viu-se outra coisa), o destaque volta ao princípio, onde ela está.
 */
internal data class ShelfPick(val first: String?, val index: Int) {
    fun indexIn(items: List<WatchNextItem>): Int =
        if (items.isEmpty() || items.first().contentKey != first) 0 else index.coerceIn(0, items.lastIndex)

    companion object {
        val Start = ShelfPick(null, 0)

        /** O conteúdo no lugar [index] de [items]. */
        fun of(items: List<WatchNextItem>, index: Int) = ShelfPick(items.firstOrNull()?.contentKey, index)

        /** O lugar a [by] (1 ou -1) de [index], numa lista de [count]. Nas pontas fica onde está, ou ([wrap]) dá a volta. */
        fun step(index: Int, count: Int, by: Int, wrap: Boolean): Int = when {
            count <= 0 -> 0
            wrap -> (index + by).mod(count)
            else -> (index + by).coerceIn(0, count - 1)
        }
    }
}

// ---- As teclas do ecrã inicial ----

/** As teclas que o Início trata (as outras seguem para quem tem o foco). */
enum class HomeKey {
    Left, Right, Up, Down,

    /** OK (também Enter e o A/Select do comando de jogos). */
    Ok,
    Back,
    Other,
}

/** O que fazer com uma tecla no Início. [consumed]: a tecla fica aqui (não segue para quem tem o foco). */
sealed class HomeAction(val consumed: Boolean) {
    /** Segue para quem tem o foco. */
    data object Pass : HomeAction(false)

    /** Fica aqui, sem fazer nada (ex.: a outra metade de uma tecla tratada). */
    data object Swallow : HomeAction(true)

    /** A mover: a app anda [delta] lugares (se [allowed]) e o foco vai com ela. */
    data class Move(val delta: Int, val allowed: Boolean) : HomeAction(true)
    data object EndMove : HomeAction(true)
    data object CancelPin : HomeAction(true)
    data object CloseMenu : HomeAction(true)

    /** Voltar nas Apps: volta ao Início, no último favorito. */
    data object BackToHome : HomeAction(true)

    /** Voltar na grelha de baixo da Apple TV: sobe para a doca. */
    data object BackToDock : HomeAction(true)

    /** Voltar na página do filme (o tema Apple TV): fecha-a, e o foco volta à doca. */
    data object CloseFilm : HomeAction(true)

    /** As Definições estão abertas e o foco ficou fora delas (na barra escondida, por baixo): entra nelas. */
    data object FocusSettings : HomeAction(true)
}

/** O que o Início está a mostrar, para decidir as teclas. */
data class HomeKeyContext(
    val moving: Boolean,
    val pinOpen: Boolean,
    val menuOpen: Boolean,
    val onApps: Boolean,
    val onSettings: Boolean,
    /** Com as Definições abertas: o foco está dentro delas. */
    val settingsFocused: Boolean = true,
    val appleTv: Boolean,
    /** Apple TV: o ecrã desceu para a grelha de baixo. */
    val scrolled: Boolean,
    /** Tema Apple TV: a página do filme está aberta. */
    val filmOpen: Boolean = false,
    /** A mover: a posição da app na lista das apps, e quantas há. */
    val movingIndex: Int = -1,
    val appCount: Int = 0,
    /** Quantos favoritos há no Início: a mover aí, a app não sai deles. */
    val favorites: Int = FavoriteCount,
    /** Apps por linha na grelha (Definições → Aparência): ↑ ↓ a mover andam uma linha destas. */
    val columns: Int = APPS_COLUMNS,
    /** Em árabe o ecrã está ao contrário: a app que vem a seguir está à esquerda. */
    val rtl: Boolean = false,
)

/**
 * A tabela das teclas do ecrã inicial (antes de chegarem a quem tem o foco). [down]/[up]: a metade da tecla. As ações
 * correm numa das metades e a outra é engolida, para nada a seguir receber metade de uma tecla.
 */
fun homeKey(key: HomeKey, down: Boolean, up: Boolean, c: HomeKeyContext): HomeAction = when {
    // A mover: no Início só ‹ › (a app fica nos favoritos); nas Apps também ↑ ↓ (uma linha inteira).
    c.moving -> when (key) {
        HomeKey.Left, HomeKey.Right, HomeKey.Up, HomeKey.Down -> if (!down) HomeAction.Swallow else {
            val delta = when (key) {
                HomeKey.Left -> if (c.rtl) 1 else -1
                HomeKey.Right -> if (c.rtl) -1 else 1
                else -> rowMove(c.movingIndex, up = key == HomeKey.Up, c.favorites, c.columns)
            }
            // Na Apple TV a doca e a grelha de baixo são uma só lista: anda-se por todas.
            val allowed = c.onApps || c.appleTv || (abs(delta) == 1 && c.movingIndex + delta in 0 until minOf(c.favorites, c.appCount))
            HomeAction.Move(delta, allowed)
        }
        HomeKey.Ok, HomeKey.Back -> if (up) HomeAction.EndMove else HomeAction.Swallow
        HomeKey.Other -> HomeAction.Pass
    }
    c.pinOpen && key == HomeKey.Back -> if (up) HomeAction.CancelPin else HomeAction.Swallow
    c.menuOpen && key == HomeKey.Back -> if (up) HomeAction.CloseMenu else HomeAction.Swallow
    // As Definições tratam o seu Voltar (páginas); se o foco estiver nos separadores, o ecrã trata-o depois.
    key == HomeKey.Back && c.onSettings -> HomeAction.Pass
    // Ocupam o ecrã todo, também o sítio da barra: das coisas por baixo delas, nenhuma seta lá chegava.
    c.onSettings && !c.settingsFocused && !c.pinOpen && !c.menuOpen && key != HomeKey.Other ->
        if (down) HomeAction.FocusSettings else HomeAction.Swallow
    // É o ecrã inicial: Voltar não sai daqui. Nas Apps, volta ao Início; na grelha da Apple TV, à doca.
    key == HomeKey.Back -> when {
        up && c.onApps -> HomeAction.BackToHome
        up && c.filmOpen -> HomeAction.CloseFilm
        up && c.appleTv && c.scrolled -> HomeAction.BackToDock
        else -> HomeAction.Swallow
    }
    else -> HomeAction.Pass
}

/**
 * Quantos lugares anda a app no lugar [index] com ↑ ou ↓: uma linha. A primeira são os [favorites] e as outras têm [columns]
 * apps, todas da mesma largura: entre a primeira e a segunda vai para a que está por cima (ou por baixo) dela.
 */
internal fun rowMove(index: Int, up: Boolean, favorites: Int, columns: Int): Int {
    fun across(at: Int, from: Int, to: Int) = (at.toFloat() * (to - 1) / (from - 1)).roundToInt()
    return when {
        up -> if (index - favorites in 0 until columns) across(index - favorites, columns, favorites) - index else -columns
        index in 0 until favorites -> favorites + across(index, favorites, columns) - index
        else -> columns
    }
}

/** Colunas da grelha do separador Apps por defeito (a primeira linha são os favoritos, alinhada com o Início). */
const val APPS_COLUMNS = 5
