package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AerialVideosTest {
    @Test
    fun idsAreUniqueAndSafeFileNames() {
        val ids = AerialVideos.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        ids.forEach { assertTrue(it, it.matches(Regex("[a-z0-9_]+"))) }
    }

    @Test
    fun onlyFreeLicences() {
        val free = setOf("Public domain", "CC0", "CC BY 3.0", "CC BY 4.0", "CC BY-SA 3.0", "CC BY-SA 4.0")
        AerialVideos.ALL.forEach { assertTrue("${it.id}: ${it.license}", it.license in free) }
    }

    @Test
    fun clipsAreForwardAndPlayTimeIsBounded() {
        AerialVideos.ALL.forEach { e ->
            if (e.endSec > 0) assertTrue(e.id, e.endSec > e.startSec)
            assertTrue(e.id, AerialVideos.playMs(e) in 45_000L..120_000L)
        }
        // Um pedaço de 2 min fica 2 min; um de 56 s fica no mínimo (dá voltas).
        assertEquals(120_000L, AerialVideos.playMs(AerialVideos.byId("aerial_haneji")!!))
        assertEquals(56_000L, AerialVideos.playMs(AerialVideos.byId("aerial_beach")!!))
    }

    @Test
    fun creditNamesAuthorAndLicence() {
        assertEquals("the Dronalist · CC BY 3.0", AerialVideos.credit(AerialVideos.byId("aerial_chicago")!!))
    }

    @Test
    fun keepsAtMostThreeDeletingTheOldestFirst() {
        val videos = listOf("a" to 10L, "b" to 30L, "c" to 20L)
        // Para caber mais um (ficam 2): sai o visto há mais tempo.
        assertEquals(listOf("a"), AerialCache.oldest(videos, keep = emptySet(), room = AerialCache.MAX_FILES - 1))
        // O que está a passar nunca sai, mesmo sendo o mais antigo.
        assertEquals(listOf("c"), AerialCache.oldest(videos, keep = setOf("a"), room = 2))
        assertEquals(emptyList<String>(), AerialCache.oldest(videos.take(2), keep = emptySet(), room = 2))
    }
}
