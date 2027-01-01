package world.gregs.voidps.engine.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.system.measureTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebsiteTest {

    private val website = Website()
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private var request = ""
    private var authorisation: String? = null

    @BeforeEach
    fun setup() {
        server.executor = executor
        server.start()
        Settings.load(mapOf("web.site.url" to "http://127.0.0.1:${server.address.port}/", "web.api.token" to "secret"))
    }

    @AfterEach
    fun teardown() {
        Settings.clear()
        server.stop(0)
        executor.shutdownNow()
    }

    private fun respond(status: Int = 200, delay: Long = 0, body: String) {
        server.createContext("/api/lobby") { exchange ->
            authorisation = exchange.requestHeaders.getFirst("Authorization")
            request = exchange.requestBody.readBytes().decodeToString()
            Thread.sleep(delay)
            exchange.sendResponseHeaders(status, body.length.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
    }

    @Test
    fun `Details of an account are requested without its name in the address`() = runBlocking {
        respond(body = """{"email":"registered","recoveryDate":"2027-01-15","unreadMessages":3,"message":"Hello","extra":1}""")

        assertEquals(Website.Details("registered", "2027-01-15", 3, "Hello"), website.details("player@example.com"))
        assertEquals("""{"account":"player@example.com"}""", request)
        assertEquals("Bearer secret", authorisation)
    }

    @Test
    fun `Missing details are left out`() = runBlocking {
        respond(body = """{"email":"none","recoveryDate":null,"message":null}""")

        assertEquals(Website.Details(), website.details("player"))
    }

    @Test
    fun `Refused requests have no details`() = runBlocking {
        respond(status = 401, body = "{}")

        assertNull(website.details("player"))
    }

    @Test
    fun `Responses which don't make sense have no details`() = runBlocking {
        respond(body = "<html></html>")
        assertNull(website.details("player"))

        server.removeContext("/api/lobby")
        respond(body = """{"recoveryDate":"yesterday"}""")
        assertNull(website.details("player"))
    }

    @Test
    fun `Slow websites aren't waited for`() = runBlocking {
        respond(delay = 5_000, body = "{}")

        val time = measureTimeMillis { assertNull(website.details("player")) }

        assertTrue(time < 3_000)
    }

    @Test
    fun `Websites which stop halfway aren't waited for`() = runBlocking {
        server.createContext("/api/lobby") { exchange ->
            exchange.sendResponseHeaders(200, 2)
            exchange.responseBody.flush()
            Thread.sleep(5_000)
        }

        val time = measureTimeMillis { assertNull(website.details("player")) }

        assertTrue(time < 3_000)
    }

    @Test
    fun `Websites which are down have no details`() = runBlocking {
        server.stop(0)

        assertNull(website.details("player"))
    }

    @Test
    fun `Pages are only opened on the website`() = runBlocking {
        Settings.load(mapOf("web.site.url" to "https://example.com/"))
        assertEquals("https://example.com/m=ticketing/inbox.ws", website.page("ticketing", "inbox.ws"))
        assertNull(website.page("ticketing/../..", "inbox.ws"))
        assertNull(website.page("ticketing", "inbox.ws?a=b"))
        assertNull(website.page("", ""))

        Settings.load(mapOf("web.site.url" to ""))
        assertNull(website.page("ticketing", "inbox.ws"))
        assertNull(website.details("player"))
    }
}
