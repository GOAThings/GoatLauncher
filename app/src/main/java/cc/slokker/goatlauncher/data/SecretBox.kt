package cc.slokker.goatlauncher.data

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Um texto secreto em memória (ex.: a chave do TMDB do utilizador). Não aparece no toString, para não ir parar aos
 * registos (o AccountSettings é um data class e o SettingsRepository regista o que faz).
 */
class SecretText(val value: String) {
    override fun equals(other: Any?) = other is SecretText && other.value == value
    override fun hashCode() = value.hashCode()
    override fun toString() = "SecretText(***)"

    /** Os últimos 4 caracteres, para o utilizador reconhecer a chave sem a mostrar toda. */
    val hint: String get() = "…" + value.takeLast(4)
}

/**
 * Cifra os segredos que o utilizador põe na conta antes de irem para o servidor (AES-256-GCM, IV ao acaso). O
 * caminho já vai em HTTPS; isto é para o que fica guardado: quem só tiver a base de dados não os lê. A chave vem
 * com a app (as TVs entram na conta com um código do site e não partilham outro segredo), por isso quem tiver a base
 * de dados E a app consegue decifrar: o utilizador escolheu assim (10/12/2026).
 *
 * Formato: `v1:` + base64(IV de 12 bytes + texto cifrado com a etiqueta). Outro prefixo, ou dados estragados, dão null.
 */
object SecretBox {
    private const val PREFIX = "v1:"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** A chave v1: SHA-256 de um texto fixo da app. Mudá-la torna ilegíveis os segredos já guardados (subir a versão). */
    private val KEY = SecretKeySpec(
        MessageDigest.getInstance("SHA-256").digest("GoatLauncher · account secrets · v1 · 7f3c9a1e5b".toByteArray()),
        "AES",
    )
    private val random = SecureRandom()

    fun seal(plain: String): String {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, KEY, GCMParameterSpec(TAG_BITS, iv))
        return PREFIX + (iv + cipher.doFinal(plain.toByteArray())).toByteString().base64()
    }

    fun open(sealed: String): String? = runCatching {
        if (!sealed.startsWith(PREFIX)) return null
        val bytes = sealed.removePrefix(PREFIX).decodeBase64()?.toByteArray() ?: return null
        if (bytes.size <= IV_BYTES) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, KEY, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }.getOrNull()
}
