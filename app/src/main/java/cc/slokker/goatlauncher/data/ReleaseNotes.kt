package cc.slokker.goatlauncher.data

/** Uma novidade de uma versão: o que mudou e, quando as notas o destacam ("**Assim**: …"), o título. */
data class ReleaseHighlight(val title: String?, val text: String)

/** As notas de uma versão (as do GitHub, em Markdown) como a página da versão nova as mostra. */
object ReleaseNotes {
    private val BULLET = Regex("""^[-*•]\s+(.*)$""")
    private val BOLD_START = Regex("""^\*\*(.+?)\*\*(.*)$""")
    private val LINK = Regex("""\[([^\]]+)]\([^)]*\)""")
    private val IMAGE = Regex("""!\[[^\]]*]\([^)]*\)|<img[^>]*>""")
    private const val SEPARATORS = ":–—-"

    /** Os pontos das listas; sem nenhuma lista, as linhas que não são títulos ("## Novo", "Android TV:"). */
    fun highlights(notes: String): List<ReleaseHighlight> {
        // Sem letras nem números não diz nada: linhas vazias, separadores ("---"), um ponto por escrever ("-").
        val lines = notes.lineSequence().map { it.replace(IMAGE, "").trim() }.filter { it.any(Char::isLetterOrDigit) }.toList()
        val bullets = lines.mapNotNull { BULLET.matchEntire(it)?.groupValues?.get(1) }
        return bullets.ifEmpty { lines.filterNot { it.startsWith("#") || it.endsWith(":") } }
            .map(::highlight)
            .filter { it.text.isNotEmpty() }
    }

    private fun highlight(line: String): ReleaseHighlight {
        val match = BOLD_START.matchEntire(line) ?: return ReleaseHighlight(null, plain(line))
        val bold = plain(match.groupValues[1])
        val rest = match.groupValues[2].trim()
        // "**Assim**: o resto" ou "**Assim:** o resto" é um título; "**Novo** botão" é só uma palavra a negrito.
        val titled = bold.endsWith(':') || (rest.isNotEmpty() && rest.first() in SEPARATORS)
        if (!titled) return ReleaseHighlight(null, plain(line))
        val text = plain(rest.trimStart { it in SEPARATORS || it.isWhitespace() }).replaceFirstChar { it.uppercase() }
        val title = bold.trimEnd(':', ' ')
        return if (text.isEmpty()) ReleaseHighlight(null, title) else ReleaseHighlight(title, text)
    }

    /** Sem o negrito, o código e os endereços das ligações. */
    private fun plain(text: String): String = text.replace(LINK, "$1").replace("**", "").replace("`", "").trim()
}
