package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalDate

/**
 * The website players manage their accounts on, which the lobby links to and shows some details of
 */
class Website {
    private val logger = InlineLogger()
    private val json = Json { ignoreUnknownKeys = true }
    private val client by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofMillis(TIMEOUT_MS)).build() }

    private val url: String
        get() = Settings["web.site.url", ""].trim().trimEnd('/')

    /**
     * @param email "none", "pending" or "registered"
     * @param recoveryDate recovery questions were set on or, when in the future, will change
     * @param message of the week
     */
    @Serializable
    data class Details(
        val email: String = "none",
        val recoveryDate: String? = null,
        val unreadMessages: Int = 0,
        val message: String? = null,
    )

    /**
     * Address of a [page] as named by the client, or null without a website
     */
    fun page(module: String, page: String): String? {
        if (url.isEmpty() || !module.matches(name) || !page.matches(name)) {
            return null
        }
        return "$url/m=$module/$page"
    }

    /**
     * @return null without a website or if it didn't answer in time
     */
    suspend fun details(accountName: String): Details? = withTimeoutOrNull(TIMEOUT_MS) { request(accountName) }

    private suspend fun request(accountName: String): Details? {
        val url = url
        if (url.isEmpty()) {
            return null
        }
        try {
            val request = HttpRequest.newBuilder(URI("$url/api/lobby"))
                .timeout(Duration.ofMillis(TIMEOUT_MS))
                .header("Authorization", "Bearer ${Settings["web.api.token", ""]}")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.encodeToString(mapOf("account" to accountName))))
                .build()
            val response = client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
            check(response.statusCode() == 200) { "status ${response.statusCode()}" }
            return json.decodeFromString<Details>(response.body()).also { it.recoveryDate?.let(LocalDate::parse) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn { "Unable to get lobby details from the website: $e" }
            return null
        }
    }

    private companion object {
        /** Of the whole request, its own timeout stops counting once the headers arrive */
        private const val TIMEOUT_MS = 1500L
        private val name = Regex("[a-zA-Z0-9_.-]{1,64}")
    }
}
