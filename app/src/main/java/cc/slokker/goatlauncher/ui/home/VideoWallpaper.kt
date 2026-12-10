package cc.slokker.goatlauncher.ui.home

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cc.slokker.goatlauncher.data.VideoWallpapers
import java.io.File

/**
 * Um vídeo da box em ciclo, sem som, a encher o ecrã (cortado nas bordas se não tiver a forma do ecrã). Aparece com
 * um fade quando a primeira imagem chega (até lá vê-se a imagem por baixo). [playing] false deixa-o parado.
 *
 * Só a imagem é descodificada ([VideoLoop]): o som do ficheiro nem se abre (com um leitor normal, mesmo sem volume,
 * ficava uma saída de áudio aberta por baixo das apps). O descodificador é libertado logo que o launcher deixa de se
 * ver (uma app aberta por cima precisa dele: a GoatTV, por exemplo) e volta a abrir quando o launcher volta.
 */
@Composable
fun VideoWallpaper(file: File, playing: Boolean, blur: Boolean, modifier: Modifier = Modifier) {
    var rendering by remember(file) { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (rendering) 1f else 0f, tween(800), label = "videoIn")
    val loop = remember(file) { VideoLoop(file) { rendering = true } }
    val zoom = remember(file) { VideoWallpapers.zoomOf(file) }
    SideEffect { loop.playing = playing }

    // Pelo ciclo de vida e não pela composição: com o launcher por trás de outra app não há frames, por isso a
    // composição não muda até ele voltar (e o descodificador ficava preso até lá).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(loop, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> loop.visible = true
                Lifecycle.Event.ON_STOP -> loop.visible = false
                else -> Unit
            }
        }
        loop.visible = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            loop.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        loop.onSize = { w, h -> post { fill(this@apply, w, h, zoom) } }
                        loop.surface = Surface(texture)
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                        loop.videoSize?.let { (w, h) -> fill(this@apply, w, h, zoom) }
                    }

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        loop.surface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            if (blur) renderEffect = BlurEffect(VIDEO_BLUR_PX, VIDEO_BLUR_PX, TileMode.Clamp)
        },
    )
}

/**
 * Descodifica só a pista de vídeo de [file] para uma Surface, em ciclo e ao ritmo do vídeo, numa thread sua. Corre
 * enquanto houver [surface] e [visible]; [playing] false para na imagem em que está.
 * Só o pedaço [clip] (µs, ver VideoWallpapers.clipOf) entra no ciclo.
 */
private class VideoLoop(private val file: File, private val onFirstFrame: () -> Unit) {
    private val clip = VideoWallpapers.clipOf(file)
    @Volatile var playing = false

    var visible = false
        set(value) {
            field = value
            update()
        }

    var surface: Surface? = null
        set(value) {
            val old = field
            field = value
            update()
            if (value == null) old?.release()
        }

    @Volatile var onSize: ((Int, Int) -> Unit)? = null

    /** O tamanho do vídeo, quando já se sabe. */
    @Volatile var videoSize: Pair<Int, Int>? = null

    private var thread: Thread? = null
    @Volatile private var stop = false
    private var released = false

    @Synchronized
    private fun update() {
        val target = surface
        val run = visible && target != null && !released
        if (run && thread == null) {
            stop = false
            thread = Thread({ decode(target!!) }, "VideoWallpaper").apply { start() }
        } else if (!run && thread != null) {
            stop = true
            thread?.join(STOP_WAIT_MS)
            thread = null
        }
    }

    @Synchronized
    fun release() {
        released = true
        update()
    }

    private fun decode(target: Surface) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val w = format.getInteger(MediaFormat.KEY_WIDTH)
            val h = format.getInteger(MediaFormat.KEY_HEIGHT)
            videoSize = w to h
            onSize?.invoke(w, h)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, target, null, 0)
            codec.start()
            if (clip.first > 0) extractor.seekTo(clip.first, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val info = MediaCodec.BufferInfo()
            // O relógio do vídeo: [clockStart] é a hora (µs) do instante 0 do vídeo; numa pausa anda para a frente o
            // tempo que ela durou. [loopOffset] junta-se ao tempo do ficheiro para os tempos nunca voltarem atrás nas voltas.
            var clockStart = -1L
            var loopOffset = 0L
            var lastPts = 0L
            var pausedAt = -1L
            val hidden = HashSet<Long>()
            var first = true
            while (!stop) {
                if (!playing) {
                    if (pausedAt < 0) pausedAt = nowUs()
                    Thread.sleep(POLL_MS)
                    continue
                }
                if (pausedAt >= 0) {
                    if (clockStart >= 0) clockStart += nowUs() - pausedAt
                    pausedAt = -1
                }
                val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                if (inIndex >= 0) {
                    val buffer = codec.getInputBuffer(inIndex)!!
                    var size = extractor.readSampleData(buffer, 0)
                    if (size < 0 || (clip.second > 0 && extractor.sampleTime >= clip.second)) {
                        // Fim do ficheiro (ou do pedaço): volta ao início dele, com o tempo a continuar a contar.
                        extractor.seekTo(clip.first, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        size = extractor.readSampleData(buffer, 0)
                        // O início do pedaço fica logo a seguir à última imagem (as de antes dele não se mostram).
                        loopOffset = lastPts + FRAME_US - maxOf(extractor.sampleTime, clip.first)
                    }
                    if (size < 0) return
                    val pts = extractor.sampleTime + loopOffset
                    // A procura cai na imagem-chave antes do início do pedaço: as de antes descodificam-se sem se mostrar.
                    if (extractor.sampleTime < clip.first) hidden.add(pts)
                    lastPts = maxOf(lastPts, pts)
                    codec.queueInputBuffer(inIndex, 0, size, pts, 0)
                    extractor.advance()
                }
                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (outIndex >= 0 && hidden.remove(info.presentationTimeUs)) {
                    codec.releaseOutputBuffer(outIndex, false)
                } else if (outIndex >= 0) {
                    if (clockStart < 0) clockStart = nowUs() - info.presentationTimeUs
                    // Espera pela hora desta imagem (atento a um pedido de paragem).
                    var wait = (clockStart + info.presentationTimeUs - nowUs()) / 1000
                    while (wait > 0 && !stop) {
                        Thread.sleep(minOf(wait, POLL_MS))
                        wait = (clockStart + info.presentationTimeUs - nowUs()) / 1000
                    }
                    codec.releaseOutputBuffer(outIndex, !stop)
                    if (first) {
                        first = false
                        onFirstFrame()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vídeo do fundo: ${e.message}")
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun nowUs() = SystemClock.elapsedRealtimeNanos() / 1000

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val POLL_MS = 50L
        const val STOP_WAIT_MS = 1_000L

        /** Uma imagem a 30 fps, entre a última de uma volta e a primeira da seguinte. */
        const val FRAME_US = 33_333L
    }
}

/**
 * Escala o vídeo ([videoW]×[videoH]) para encher [view] sem deformar, cortando o que sobra (como o Crop das fotos), e
 * aumenta mais [zoom] (barras pretas no próprio vídeo).
 */
private fun fill(view: TextureView, videoW: Int, videoH: Int, zoom: Float) {
    val vw = view.width.toFloat()
    val vh = view.height.toFloat()
    if (videoW <= 0 || videoH <= 0 || vw <= 0f || vh <= 0f) return
    // O TextureView estica o vídeo para o seu tamanho; isto desfaz o esticar e aumenta até cobrir.
    val scale = maxOf(vw / videoW, vh / videoH) * zoom
    val sx = videoW * scale / vw
    val sy = videoH * scale / vh
    view.setTransform(Matrix().apply { setScale(sx, sy, vw / 2, vh / 2) })
}

private const val TAG = "VideoWallpaper"
private const val VIDEO_BLUR_PX = 40f
