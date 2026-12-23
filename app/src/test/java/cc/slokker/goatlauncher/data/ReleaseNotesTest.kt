package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** As novidades que a página da versão nova tira das notas do GitHub. */
class ReleaseNotesTest {
    private fun of(notes: String) = ReleaseNotes.highlights(notes)

    @Test
    fun bulletsWithoutTitles() {
        assertEquals(
            listOf(ReleaseHighlight(null, "New clear glass look for Settings."), ReleaseHighlight(null, "All pop-ups share one style.")),
            of("## 0.15.0\r\n\r\n- New clear glass look for Settings.\r\n* All pop-ups share one style.\r\n"),
        )
    }

    @Test
    fun aBoldStartFollowedByASeparatorIsTheTitle() {
        assertEquals(
            listOf(
                ReleaseHighlight("Sleep timer", "In Settings, or on any button you choose."),
                ReleaseHighlight("Screen saver", "The photos change during the night."),
                ReleaseHighlight("Remove one title", "Hold OK on it."),
            ),
            of("- **Sleep timer**: in Settings, or on any button you choose.\n- **Screen saver:** the photos change during the night.\n- **Remove one title** – hold OK on it."),
        )
        // Uma palavra a negrito no princípio da frase não é um título.
        assertEquals(listOf(ReleaseHighlight(null, "New button in the top bar")), of("- **New** button in the top bar"))
        // Só o título: é a frase.
        assertEquals(listOf(ReleaseHighlight(null, "Faster start")), of("- **Faster start**"))
    }

    @Test
    fun markdownIsLeftOut() {
        assertEquals(
            listOf(ReleaseHighlight(null, "Read the guide and press OK")),
            of("![Settings](https://example.invalid/a.png)\n<img src=\"b.png\">\n- Read [the guide](https://example.invalid) and press `OK`"),
        )
    }

    @Test
    fun notesWithoutAListGiveTheirLines() {
        assertEquals(
            listOf(ReleaseHighlight(null, "Fixes the clock.")),
            of("# GoatLauncher 0.9\n\nAndroid TV:\n\nFixes the clock."),
        )
        assertEquals(emptyList<ReleaseHighlight>(), of(""))
        assertEquals(emptyList<ReleaseHighlight>(), of("## 0.15.0\n- \n---\n"))
    }
}
