package cc.slokker.goatlauncher.data

/**
 * A grelha das apps, tal como se vê no separador Apps e na Apple TV: os primeiros visíveis (os favoritos do Início, tantos
 * como [FAVORITES] ou os que se escolheram: ver AccountSettings.dockApps) e depois todas as outras, também as escondidas. É a
 * regra única: o ecrã só diz que app mexe e para onde; as posições contam-se aqui, sobre a ordem guardada.
 */
object AppGrid {
    /** Quantos favoritos tem a fila do Início. */
    const val FAVORITES = 5

    /** A grelha a partir de [order] (todas as apps, pela ordem guardada) e das [hidden]. */
    fun of(order: List<String>, hidden: Set<String>, favorites: Int = FAVORITES): List<String> {
        val fav = order.filterNot { it in hidden }.take(favorites)
        return fav + order.filterNot { it in fav }
    }

    /**
     * Põe [pkg] no lugar [to] da grelha (limitado às pontas): as do meio chegam-se (descer um favorito traz para os
     * favoritos a primeira app de baixo). Uma app escondida que entre nos favoritos volta a aparecer no Início.
     * Devolve a ordem nova e as escondidas, ou null se [pkg] não está na grelha.
     */
    fun moveTo(order: List<String>, hidden: Set<String>, pkg: String, to: Int, favorites: Int = FAVORITES): Pair<List<String>, Set<String>>? {
        val grid = of(order, hidden, favorites).toMutableList()
        val from = grid.indexOf(pkg)
        if (from < 0) return null
        val target = to.coerceIn(grid.indices)
        if (target != from) {
            grid.removeAt(from)
            grid.add(target, pkg)
        }
        return grid to hidden - grid.take(favorites).toSet()
    }

    /** Move [pkg] [delta] lugares na grelha. */
    fun move(order: List<String>, hidden: Set<String>, pkg: String, delta: Int, favorites: Int = FAVORITES): Pair<List<String>, Set<String>>? {
        val from = of(order, hidden, favorites).indexOf(pkg)
        if (from < 0) return null
        return moveTo(order, hidden, pkg, from + delta, favorites)
    }

    /** Tirar dos favoritos: desce para o início da lista de baixo e a primeira de lá sobe para o lugar vago. */
    fun unfavorite(order: List<String>, hidden: Set<String>, pkg: String, favorites: Int = FAVORITES) =
        moveTo(order, hidden, pkg, favorites, favorites)

    /** Pôr nos favoritos: entra no último lugar (a que lá estava desce para o início da lista de baixo). */
    fun favorite(order: List<String>, hidden: Set<String>, pkg: String, favorites: Int = FAVORITES): Pair<List<String>, Set<String>>? {
        val favCount = order.count { it !in hidden }.coerceAtMost(favorites)
        return moveTo(order, hidden, pkg, minOf(favCount, favorites - 1), favorites)
    }

    /** Só se pode tirar um favorito se houver quem entre no lugar (a primeira app de baixo). */
    fun canUnfavorite(gridSize: Int, favorites: Int = FAVORITES) = gridSize > favorites
}
