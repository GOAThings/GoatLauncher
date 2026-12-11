package cc.slokker.goatlauncher.data

import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** `POST /command/<name>?…` on port 6470: the GoatRemote commands at home, the same as away (RemoteCommands). */
class PhoneCommandsTest {
    private val calls = mutableListOf<Pair<String, JsonObject?>>()
    private var answer: CommandResult = CommandResult.Json("{\"ok\":true}")
    private val routes = PhoneRoutes(
        apps = { emptyList() },
        volume = { },
        opener = { OpenResult.OPENED },
        pngs = PerAppCache { ByteArray(0) },
        commands = { name, args -> calls += name to args; answer },
    )

    private fun call(method: String, path: String): LanReply {
        val raw = "$method $path HTTP/1.1\r\nHost: 192.168.1.20:6470\r\n\r\n"
        return runBlocking { routes.reply(requireNotNull(LanRequest.read(raw.byteInputStream()))) }
    }

    @Test
    fun jsonAnswer() {
        val reply = call("POST", "/command/status")
        assertEquals("200 OK", reply.status)
        assertEquals("application/json", reply.type)
        assertEquals("status", calls.single().first)
        assertNull(calls.single().second)
    }

    @Test
    fun argumentsAreDecoded() {
        call("POST", "/command/open_url?url=https%3A%2F%2Fyoutu.be%2Fabc%3Ft%3D1&x=a+b")
        val args = calls.single().second!!
        assertEquals("https://youtu.be/abc?t=1", args["url"].asString)
        assertEquals("a b", args["x"].asString)
    }

    @Test
    fun jpegAnswer() {
        answer = CommandResult.Jpeg(byteArrayOf(1, 2))
        val reply = call("POST", "/command/continue_image?id=4")
        assertEquals("image/jpeg", reply.type)
        assertEquals(2, reply.body.size)
    }

    @Test
    fun failureIsAConflictWithTheReason() {
        answer = CommandResult.Failed("no_pin")
        val reply = call("POST", "/command/lock_now")
        assertEquals("409 Conflict", reply.status)
        assertEquals("no_pin", String(reply.body))
    }

    @Test
    fun unknownGetAndOddNamesAreNotFound() {
        answer = CommandResult.Failed("unknown")
        assertEquals("404 Not Found", call("POST", "/command/nope").status)
        assertEquals("404 Not Found", call("GET", "/command/status").status)
        assertEquals("404 Not Found", call("POST", "/command/Status").status)
        assertEquals("404 Not Found", call("POST", "/command/").status)
        assertEquals(listOf("nope"), calls.map { it.first })
    }

    @Test
    fun withoutCommandsTheRouteIsMissing() {
        val bare = PhoneRoutes(apps = { emptyList() }, volume = { }, opener = { OpenResult.OPENED }, pngs = PerAppCache { ByteArray(0) })
        val raw = "POST /command/status HTTP/1.1\r\nHost: 192.168.1.20\r\n\r\n"
        assertEquals("404 Not Found", runBlocking { bare.reply(LanRequest.read(raw.byteInputStream())!!) }.status)
    }
}
