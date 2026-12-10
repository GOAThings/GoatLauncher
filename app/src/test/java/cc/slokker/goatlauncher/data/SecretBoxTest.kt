package cc.slokker.goatlauncher.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretBoxTest {
    private val key = "0123456789abcdef0123456789abcdef"

    @Test
    fun sealsAndOpens() {
        val sealed = SecretBox.seal(key)
        assertTrue(sealed.startsWith("v1:"))
        assertFalse(sealed.contains(key))
        assertEquals(key, SecretBox.open(sealed))
        // IV ao acaso: a mesma chave cifra-se de outra maneira de cada vez.
        assertNotEquals(sealed, SecretBox.seal(key))
    }

    @Test
    fun damagedOrUnknownGivesNull() {
        val sealed = SecretBox.seal(key)
        val flipped = sealed.dropLast(2) + (if (sealed[sealed.length - 2] == 'A') "B" else "A") + sealed.last()
        assertNull(SecretBox.open(flipped))
        assertNull(SecretBox.open("v2:" + sealed.removePrefix("v1:")))
        assertNull(SecretBox.open(key))
        assertNull(SecretBox.open("v1:"))
        assertNull(SecretBox.open("v1:!!!"))
    }

    @Test
    fun secretTextHidesItself() {
        val secret = SecretText(key)
        assertFalse(secret.toString().contains(key))
        assertEquals("…cdef", secret.hint)
        assertFalse(AccountSettings(tmdbKey = secret).toString().contains(key))
    }

    @Test
    fun accountKeepsTheKeyEncrypted() {
        val json = AccountSettings(tmdbKey = SecretText(key)).toJson()
        val sealed = json.get("tmdb_key").asString
        assertFalse(json.toString().contains(key))
        val back = AccountSettings.fromJson(JsonParser.parseString(json.toString()).asJsonObject)
        assertEquals(SecretText(key), back.tmdbKey)
        // Sem mudança, a conta não muda (não se cifra de novo).
        assertEquals(sealed, back.toJson().get("tmdb_key").asString)
        assertEquals(sealed, back.copy(showGreeting = false).toJson().get("tmdb_key").asString)
        // Outra chave cifra-se de novo; tirar a chave tira o campo.
        assertNotEquals(sealed, back.copy(tmdbKey = SecretText("other")).toJson().get("tmdb_key").asString)
        assertFalse(back.copy(tmdbKey = null).toJson().has("tmdb_key"))
    }

    @Test
    fun unreadableKeyIsKeptForNewerApps() {
        val raw = JsonParser.parseString("""{"tmdb_key":"v2:something-newer"}""").asJsonObject
        val account = AccountSettings.fromJson(raw)
        assertNull(account.tmdbKey)
        assertEquals("v2:something-newer", account.copy(showGreeting = false).toJson().get("tmdb_key").asString)
    }

    /** O servidor (ou um script) cifra com a chave em hex: o que sair tem de abrir na app. */
    @Test
    fun opensWhatTheServerSeals() {
        val hex = "42e7a1271111d9e94ff53b7ed729e430cd12ee84b60ea2db1968b597a47e0696"
        val raw = ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val iv = ByteArray(12) { it.toByte() }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(raw, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
        val sealed = "v1:" + java.util.Base64.getEncoder().encodeToString(iv + cipher.doFinal(key.toByteArray()))
        assertEquals(key, SecretBox.open(sealed))
    }

    @Test
    fun feedWithoutKeyAsksNothing() {
        val feed = TmdbFeed(okhttp3.OkHttpClient(), "test", { " " })
        try {
            feed.fetch(TmdbFeed.ID)
            throw AssertionError("should not fetch")
        } catch (e: MissingKeyException) {
            // ok
        }
        assertEquals("eyJhbGciOi.abc", TmdbFeed.cleanKey("  Bearer eyJhbGciOi.abc \n"))
    }
}
