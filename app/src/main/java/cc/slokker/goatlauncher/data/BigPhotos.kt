package cc.slokker.goatlauncher.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import coil3.Extras
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.getExtra
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import coil3.toBitmap
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/**
 * Uma foto de fundo muito maior do que o ecrã abre-se uma vez só: fica dela uma cópia do tamanho do ecrã ([dir]), e é dessa que
 * sai tudo o que o ecrã inicial precisa.
 *
 * Cada foto pede-se em vários tamanhos (o ecrã, os vidros, o tom, a moldura) e cada pedido abria o original outra vez. As da NASA
 * chegam aos 10 000 px em JPEG progressivo, que só se abre inteiro: 200 MB durante um segundo, de cada vez. Na SHIELD o launcher
 * passava dos 340 MB a arrancar, e as imagens dos cartões ficavam à espera atrás disso (medido em 2026-12-24).
 *
 * As que nem uma vez cabem à vontade na memória da TV ([tooHeavy]) não se abrem, se houver outras por onde escolher ([wallpaper]
 * com `skipGiants`): numa box com 1 GB fechavam o launcher.
 *
 * É um descodificador do Coil, antes dos dele (ver LauncherApp.newImageLoader), e só para os pedidos com [wallpaper].
 */
class BigPhotos(private val dir: File) : Decoder.Factory {
    /** O que se pede: uma imagem qualquer, a foto que a pessoa escolheu, ou uma das que vão rodando. */
    enum class Kind { NONE, THE_ONE, ONE_OF_MANY }

    /** Um de cada vez por foto: quem chega a seguir encontra a cópia feita. */
    private val locks = ConcurrentHashMap<String, Mutex>()

    override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
        val kind = options.getExtra(WALLPAPER)
        if (kind == Kind.NONE) return null
        val original = result.source.fileOrNull()?.toFile() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(original.path, bounds)
        val screen = options.context.resources.displayMetrics
        if (!isBig(bounds.outWidth, bounds.outHeight, screen.widthPixels, screen.heightPixels)) return null
        if (kind == Kind.ONE_OF_MANY) {
            val needs = runCatching { original.inputStream().buffered().use(::bytesToOpen) }.getOrDefault(0L)
            if (tooHeavy(needs, ram(options.context))) return Decoder { error("${bounds.outWidth}×${bounds.outHeight} precisa de ${needs shr 20} MB") }
        }
        val after = imageLoader.components.decoderFactories.indexOf(this) + 1
        suspend fun decode(file: File, type: String?, with: Options): DecodeResult? {
            val source = ImageSource(file.toOkioPath(), FileSystem.SYSTEM)
            return source.use { imageLoader.components.newDecoder(SourceFetchResult(it, type, DataSource.DISK), with, imageLoader, after)?.first?.decode() }
        }
        return Decoder {
            val copy = copy(original, screen.widthPixels, screen.heightPixels) { decode(original, result.mimeType, options.wholeScreen(screen.widthPixels, screen.heightPixels)) }
            // Sem espaço para a cópia, a foto abre-se como dantes.
            val shown = if (copy != null) decode(copy, "image/png", options) else decode(original, result.mimeType, options)
            shown?.let { DecodeResult(it.image, isSampled = true) }
        }
    }

    /** A cópia de [original] para um ecrã de [w]×[h]; se ainda não houver, faz-se do que [open] der. */
    private suspend fun copy(original: File, w: Int, h: Int, open: suspend () -> DecodeResult?): File? {
        val name = copyName(original.path, original.length(), original.lastModified(), w, h)
        return locks.getOrPut(name) { Mutex() }.withLock {
            val copy = File(dir, name)
            if (copy.exists()) {
                copy.setLastModified(System.currentTimeMillis())
                return@withLock copy
            }
            val bitmap = open()?.image?.toBitmap() ?: return@withLock null
            runCatching {
                dir.mkdirs()
                val part = File(dir, "$name.part")
                // Sem perdas: a foto no ecrã é a mesma.
                part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                check(part.renameTo(copy))
                tooMany(dir.listFiles().orEmpty().map { it.name to it.lastModified() }).forEach { File(dir, it).delete() }
                copy
            }.onFailure { Log.w("BigPhotos", "Sem cópia: ${it.message}") }.getOrNull().also { bitmap.recycle() }
        }
    }

    internal companion object {
        /** Quantas cópias se guardam (umas 3 MB cada). */
        const val KEEP = 8

        /** Marca o pedido de um fundo: só esses se repetem em vários tamanhos. */
        val WALLPAPER = Extras.Key(default = Kind.NONE)

        /** Mais do que um oitavo da memória da TV, só para abrir uma foto. */
        fun tooHeavy(needs: Long, ram: Long): Boolean = needs > ram / 8

        private fun ram(context: Context): Long =
            ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }.totalMem

        /**
         * A memória que o libjpeg precisa para abrir este ficheiro, por mais pequena que se peça a imagem. Só conta nos JPEG
         * progressivos (0 nos outros): guardam-se todos os coeficientes, dois bytes cada um, até ao fim da leitura.
         */
        fun bytesToOpen(file: InputStream): Long {
            val data = DataInputStream(file)
            if (data.readUnsignedShort() != 0xFFD8) return 0
            while (true) {
                if (data.readUnsignedByte() != 0xFF) return 0
                var marker = data.readUnsignedByte()
                while (marker == 0xFF) marker = data.readUnsignedByte()
                val length = data.readUnsignedShort()
                when (marker) {
                    // SOF2: precisão, altura, largura e, por componente, quantas amostras tem em cada bloco.
                    0xC2 -> {
                        data.readUnsignedByte()
                        val h = data.readUnsignedShort().toLong()
                        val w = data.readUnsignedShort().toLong()
                        val samples = List(data.readUnsignedByte()) {
                            data.readUnsignedByte()
                            val factors = data.readUnsignedByte()
                            data.readUnsignedByte()
                            (factors shr 4) * (factors and 0xF)
                        }
                        return 2 * w * h * samples.sum() / (samples.maxOrNull()?.coerceAtLeast(1) ?: 1)
                    }
                    // Outro SOF, ou já os dados da imagem: não é progressivo.
                    0xC0, 0xC1, 0xC3, 0xDA -> return 0
                    else -> data.skipFully(length - 2)
                }
            }
        }

        private fun DataInputStream.skipFully(count: Int) {
            var left = count
            while (left > 0) left -= skipBytes(left).takeIf { it > 0 } ?: throw EOFException()
        }

        /**
         * Vale a pena a cópia? Se, a encher o ecrã, a foto ficar com menos de metade dos píxeis (menos de [HALF] de cada lado).
         * Uma panorâmica muito larga e baixa não: a encher a altura, a cópia ficava quase do tamanho dela.
         */
        fun isBig(w: Int, h: Int, screenW: Int, screenH: Int): Boolean =
            w > 0 && h > 0 && maxOf(screenW.toDouble() / w, screenH.toDouble() / h) < HALF

        private const val HALF = 0.71

        fun copyName(path: String, bytes: Long, modified: Long, w: Int, h: Int): String =
            "%08x-%x-%x-%dx%d.png".format(path.hashCode(), bytes, modified, w, h)

        /** As que já são de mais ([files]: nome e data), as mais antigas primeiro. */
        fun tooMany(files: List<Pair<String, Long>>): List<String> = files.sortedByDescending { it.second }.drop(KEEP).map { it.first }

        private fun Options.wholeScreen(w: Int, h: Int) = copy(
            size = Size(w, h), scale = Scale.FILL, precision = Precision.INEXACT,
            extras = extras.newBuilder().set(Extras.Key.allowHardware, false).set(Extras.Key.bitmapConfig, Bitmap.Config.ARGB_8888).build(),
        )
    }
}

/** Este pedido é o do fundo do ecrã inicial (ver [BigPhotos]). [skipGiants]: se não couber na memória, há outras fotos. */
fun ImageRequest.Builder.wallpaper(skipGiants: Boolean = false): ImageRequest.Builder =
    apply { extras[BigPhotos.WALLPAPER] = if (skipGiants) BigPhotos.Kind.ONE_OF_MANY else BigPhotos.Kind.THE_ONE }
