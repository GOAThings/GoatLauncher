package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbFeedTest {
    private fun movie(title: String?, backdrop: String?, date: String? = "2026-11-20") = buildString {
        append("{")
        append(listOfNotNull(
            title?.let { "\"title\":\"$it\"" },
            backdrop?.let { "\"backdrop_path\":\"$it\"" } ?: "\"backdrop_path\":null",
            date?.let { "\"release_date\":\"$it\"" },
            "\"media_type\":\"movie\"",
        ).joinToString(","))
        append("}")
    }

    @Test
    fun parsesBackdropsWithTitleAndYear() {
        val json = """{"page":1,"results":[${movie("Night Train", "/a1.jpg")},${movie("No Picture", null)},${movie("Odd", "a2.jpg")},${movie("Undated", "/a3.jpg", date = "")}]}"""
        val photos = TmdbFeed.parse(json)
        assertEquals(
            listOf(
                OnlinePhoto("https://image.tmdb.org/t/p/original/a1.jpg", "Night Train (2026)", "TMDB"),
                OnlinePhoto("https://image.tmdb.org/t/p/original/a3.jpg", "Undated", "TMDB"),
            ),
            photos,
        )
    }

    @Test
    fun keepsTheFirstTenAndSkipsRepeats() {
        val movies = (1..14).map { movie("Film $it", "/b$it.jpg") } + movie("Again", "/b1.jpg")
        val photos = TmdbFeed.parse("""{"results":[${(listOf(movie("Again", "/b1.jpg")) + movies).joinToString(",")}]}""")
        assertEquals(10, photos.size)
        assertEquals("https://image.tmdb.org/t/p/original/b1.jpg", photos.first().url)
        assertEquals(10, photos.map { it.url }.distinct().size)
    }

    @Test
    fun badAnswersGiveNothing() {
        assertTrue(TmdbFeed.parse("").isEmpty())
        assertTrue(TmdbFeed.parse("""{"status_code":7,"status_message":"Invalid API key"}""").isEmpty())
        assertTrue(TmdbFeed.parse("<html>").isEmpty())
    }
}
