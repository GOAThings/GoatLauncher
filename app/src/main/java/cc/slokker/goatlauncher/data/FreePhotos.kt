package cc.slokker.goatlauncher.data

import java.security.MessageDigest

/**
 * As fotos livres que vêm com a app: fotos em destaque do Wikimedia Commons em domínio público ou CC0 (sem
 * atribuição obrigatória; o autor vai na legenda na mesma). A lista está aqui, por isso não depende da API do
 * Commons: só as imagens vêm da rede, e cada uma fica na cache do Coil depois da primeira vez (sem rede, roda
 * entre as que já vieram).
 */
object FreePhotos {
    /** O [Wallpaper.value] deste fundo (só há uma lista). */
    const val ID = "all"

    /** Uma foto: o nome do ficheiro no Commons, a largura original, o título, o autor e a licença. */
    data class Entry(val file: String, val width: Int, val title: String, val author: String, val license: String)

    val ALL = listOf(
        Entry("Alone in the unspoilt wilderness (Unsplash).jpg", 3506, "Alone in the unspoilt wilderness", "David Marcu", CC0),
        Entry("San Juan Valley.jpg", 4288, "San Juan Valley", "Wilfredo Rodríguez", CC0),
        Entry("Mount Ida chain Messara plain from Phaistos Crete Greece.jpg", 4479, "Mount Ida from Phaistos, Crete", "Jebulon", CC0),
        Entry("Sunset over Trommekilen from Norrkila 6.jpg", 4803, "Sunset over Trommekilen", "W.carter", CC0),
        Entry("Komargorod pond 2013 G3.jpg", 5180, "Komargorod pond", "George Chernilevsky", PD),
        Entry("Murlough bay (48770060832).jpg", 5823, "Murlough Bay", "Salvatore Gerace", CC0),
        Entry("Spruce forest at Holma.jpg", 4864, "Spruce forest at Holma", "W.carter", CC0),
        Entry("Beech and ferns in Gullmarsskogen.jpg", 5472, "Beech and ferns in Gullmarsskogen", "W.carter", CC0),
        Entry("Quill-shaped cirrus cloud.jpg", 4864, "Cirrus cloud", "W.carter", CC0),
        Entry("Utah Dunes Landscape - West Desert District.jpg", 4000, "Dunes in Utah's West Desert", "Bureau of Land Management", PD),
        Entry("Snowy road Sosonka 2013 G1.jpg", 5184, "Snowy road in Sosonka", "George Chernilevsky", PD),
        Entry("Bourtzi castle harbour Karystos Euboea Greece.jpg", 6000, "Bourtzi castle, Karystos", "Jebulon", CC0),
    )

    /** As fotos como as fontes online as dão (ver [PhotoPool]). */
    fun photos(): List<OnlinePhoto> = ALL.map { OnlinePhoto(url(it), it.title, "${it.author} · ${it.license}") }

    /**
     * O endereço da foto no Commons, com no máximo [WikimediaFeed.WIDTH] px: a miniatura nessa largura, ou a
     * original se for mais pequena (o Commons não faz miniaturas maiores do que a original).
     */
    fun url(entry: Entry): String {
        val name = entry.file.replace(' ', '_')
        val hash = md5(name)
        val path = "${hash.take(1)}/${hash.take(2)}/${encode(name)}"
        return if (entry.width > WikimediaFeed.WIDTH) "$UPLOAD/thumb/$path/${WikimediaFeed.WIDTH}px-${encode(name)}" else "$UPLOAD/$path"
    }

    /** Uma miniatura pequena (para a lista das Definições). */
    fun thumbUrl(entry: Entry, width: Int = 330): String {
        val name = entry.file.replace(' ', '_')
        val hash = md5(name)
        return "$UPLOAD/thumb/${hash.take(1)}/${hash.take(2)}/${encode(name)}/${width}px-${encode(name)}"
    }

    /** O caminho do Commons: o MD5 do nome do ficheiro (com "_" em vez de espaços), em hexadecimal. */
    internal fun md5(name: String): String =
        MessageDigest.getInstance("MD5").digest(name.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    /** O nome no endereço, com % em tudo o que não é letra, número ou _-.~ (como os endereços que o Commons dá). */
    internal fun encode(name: String): String = buildString {
        for (b in name.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            if (c < 0x80 && (c.toChar().isLetterOrDigit() || c.toChar() in SAFE)) append(c.toChar()) else append("%%%02X".format(c))
        }
    }

    private const val UPLOAD = "https://upload.wikimedia.org/wikipedia/commons"
    private const val SAFE = "_-.~"
    private const val CC0 = "CC0"
    private const val PD = "Public domain"
}

/** As [FreePhotos] como fonte de um [PhotoPool]: a lista não muda, por isso não vai à rede. */
class FreePhotosFeed : PhotoFeed {
    override val name = "FreePhotos"
    override val refreshMs = 60 * 60_000L
    override val local = true
    override fun fetch(id: String): List<OnlinePhoto> = FreePhotos.photos()
}
