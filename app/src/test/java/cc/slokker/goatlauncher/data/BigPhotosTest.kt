package cc.slokker.goatlauncher.data

import java.io.EOFException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BigPhotosTest {
    private fun big(w: Int, h: Int) = BigPhotos.isBig(w, h, 1920, 1080)

    @Test
    fun onlyPhotosWithTwiceThePixelsOfTheScreenGetACopy() {
        assertTrue("da NASA", big(9000, 6800))
        assertTrue("4K", big(3840, 2160))
        assertFalse(big(1920, 1080))
        assertFalse(big(2560, 1440))
        assertFalse("não se leu", big(-1, -1))
        // A encher a altura do ecrã, ficava quase do tamanho do original.
        assertFalse("panorâmica", big(12000, 1200))
    }

    @Test
    fun aChangedFileOrScreenGetsAnotherCopy() {
        val name = BigPhotos.copyName("/cache/a.1", 1000, 5, 1920, 1080)
        assertEquals(name, BigPhotos.copyName("/cache/a.1", 1000, 5, 1920, 1080))
        assertNotEquals(name, BigPhotos.copyName("/cache/a.1", 1001, 5, 1920, 1080))
        assertNotEquals(name, BigPhotos.copyName("/cache/a.1", 1000, 5, 3840, 2160))
        assertTrue(name.endsWith("-1920x1080.png"))
    }

    /** O princípio de um JPEG: um bloco de comentário e o SOF ([marker]) de uma foto de [w]×[h] com estas amostras. */
    private fun jpeg(marker: Int, w: Int, h: Int, vararg factors: Int): ByteArray {
        val sof = listOf(8, h shr 8, h and 0xFF, w shr 8, w and 0xFF, factors.size) + factors.flatMapIndexed { i, f -> listOf(i + 1, f, 0) }
        return (listOf(0xFF, 0xD8, 0xFF, 0xFE, 0, 5, 1, 2, 3, 0xFF, marker, 0, sof.size + 2) + sof).map { it.toByte() }.toByteArray()
    }

    @Test
    fun onlyAProgressiveJpegHasToBeOpenedWhole() {
        fun needs(bytes: ByteArray) = BigPhotos.bytesToOpen(bytes.inputStream())
        // 4:2:0: uma amostra e meia por pixel, a dois bytes. 4:4:4: três.
        assertEquals(9000L * 6800 * 3, needs(jpeg(0xC2, 9000, 6800, 0x22, 0x11, 0x11)))
        assertEquals(9000L * 6800 * 6, needs(jpeg(0xC2, 9000, 6800, 0x11, 0x11, 0x11)))
        assertEquals(0L, needs(jpeg(0xC0, 9000, 6800, 0x22, 0x11, 0x11)))
        assertEquals(0L, needs(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertThrows(EOFException::class.java) { needs(jpeg(0xC2, 9000, 6800, 0x22).copyOf(14)) }
    }

    @Test
    fun aPhotoThatNeedsAnEighthOfTheMemoryIsSkipped() {
        val gb = 1L shl 30
        val nasa = 9000L * 6800 * 3
        assertFalse(BigPhotos.tooHeavy(nasa, 3 * gb))
        assertTrue(BigPhotos.tooHeavy(nasa, gb))
        assertFalse(BigPhotos.tooHeavy(0, gb))
    }

    @Test
    fun theOldestCopiesGo() {
        val files = (1..BigPhotos.KEEP + 2).map { "f$it" to it.toLong() }
        assertEquals(listOf("f2", "f1"), BigPhotos.tooMany(files.shuffled()))
        assertEquals(emptyList<String>(), BigPhotos.tooMany(files.take(BigPhotos.KEEP)))
    }
}
