package cc.slokker.goatlauncher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Um conteúdo tirado do "Continuar a ver": quando se tirou ([at]) e em que ponto ia ([positionMs]). */
data class RemovedTitle(val at: Long, val positionMs: Long) {
    /**
     * Voltou-se a ver depois de se tirar: o ponto é outro. Os que não têm ponto (um canal, um episódio por começar)
     * voltam quando a app diz que se viram depois disso. Nos outros não se olha para essa hora: há apps que a mudam ao
     * publicar tudo outra vez, sem ninguém ter visto nada.
     */
    fun playedAgain(item: WatchNextItem): Boolean = item.positionMs != positionMs || (positionMs == 0L && item.lastEngagement > at)
}

/** Esta lista sem os conteúdos que a pessoa tirou ([removed], por [WatchNextItem.contentId]) e não voltou a ver. */
internal fun List<WatchNextItem>.without(removed: Map<Long, RemovedTitle>): List<WatchNextItem> =
    if (removed.isEmpty()) this else filterNot { item -> removed[item.contentId]?.playedAgain(item) == false }

/**
 * O que a pessoa tirou do "Continuar a ver", um conteúdo de cada vez (manter OK nele). Uma app não pode apagar o que
 * outra publicou, por isso só não se mostra; quando se volta a ver, volta à lista (ver [check]). Fica só nesta TV, num
 * ficheiro à parte, sem títulos nem links: um número por conteúdo ([stableId]), só dos últimos [MAX].
 */
class RemovedTitles(private val prefs: SharedPreferences, private val now: () -> Long = System::currentTimeMillis) {
    constructor(context: Context) : this(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

    private val _titles = MutableStateFlow(read())

    /** Os que não se mostram, por [WatchNextItem.contentId]. */
    val titles: StateFlow<Map<Long, RemovedTitle>> = _titles.asStateFlow()

    fun remove(item: WatchNextItem) = save(_titles.value + (item.contentId to RemovedTitle(now(), item.positionMs)))

    /**
     * As entradas acabadas de ler: as que se voltaram a ver deixam de estar tiradas. Tem de ficar gravado: um canal do
     * GoatTV que deixa de ser o último já não diz quando se viu, e voltava a desaparecer.
     */
    fun check(items: Iterable<WatchNextItem>) {
        val removed = _titles.value
        if (removed.isEmpty()) return
        val again = items.mapNotNull { item -> item.contentId.takeIf { removed[it]?.playedAgain(item) == true } }
        if (again.isNotEmpty()) save(removed - again.toSet())
    }

    private fun read(): Map<Long, RemovedTitle> = prefs.all.entries.mapNotNull { (key, value) ->
        val id = key.toLongOrNull(RADIX) ?: return@mapNotNull null
        val (at, position) = (value as? String)?.split(' ')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 } ?: return@mapNotNull null
        id to RemovedTitle(at, position)
    }.toMap()

    private fun save(titles: Map<Long, RemovedTitle>) {
        val kept = if (titles.size <= MAX) titles else titles.entries.sortedByDescending { it.value.at }.take(MAX).associate { it.key to it.value }
        _titles.value = kept
        prefs.edit {
            clear()
            kept.forEach { (id, title) -> putString(id.toString(RADIX), "${title.at} ${title.positionMs}") }
        }
    }

    /** O nome no disco nunca muda (ver PersistedNamesTest); as chaves são os números, em base [RADIX]. */
    internal companion object {
        const val PREFS = "removed_titles"
        const val RADIX = 36
        const val MAX = 200
    }
}
