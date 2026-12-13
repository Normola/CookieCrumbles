package uk.co.undergroundbunker.cookiecrumbles.recipes

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

/** Where the recipe server is. [appKey] is sent as X-App-Key when the server has APP_KEY set. */
data class ServerConfig(val baseUrl: String, val appKey: String? = null)

/** Something went wrong talking to the server. The message is fine to show the cook. */
class RecipeError(message: String) : Exception(message)

/**
 * Reads recipes from the CookieCrumbles server. The app can't add recipes: that's done on the server's management page,
 * because it spends AI credits. [engine] is for tests; the app uses the platform's default.
 */
class RecipeClient(private val config: ServerConfig, engine: HttpClientEngine? = null) {
    private val base = config.baseUrl.trimEnd('/')

    private val http = if (engine != null) HttpClient(engine) { setup() } else HttpClient { setup() }

    private fun HttpClientConfig<*>.setup() {
        expectSuccess = false
        install(ContentNegotiation) { json(RecipeJson) }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 10_000
        }
        defaultRequest { config.appKey?.let { header("X-App-Key", it) } }
    }

    /** Every recipe in the server's library, newest first. */
    suspend fun library(): List<RecipeSummary> = send { get("$base/v1/recipes") }

    suspend fun recipe(id: String): Recipe = checked(send { get("$base/v1/recipes/${id.encodeURLPathPart()}") })

    fun close() = http.close()

    private fun checked(r: Recipe): Recipe {
        if (r.formatVersion != FORMAT_VERSION) {
            throw RecipeError("This recipe is in a newer format than this app understands. Update the app.")
        }
        return r
    }

    private suspend inline fun <reified T> send(request: HttpClient.() -> HttpResponse): T {
        val res = try {
            http.request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw RecipeError("The recipe server took too long to answer. Try again.")
        } catch (e: Exception) {
            throw RecipeError("Couldn't reach the recipe server at $base.")
        }
        if (!res.status.isSuccess()) {
            val message = try { res.body<ErrorBody>().error } catch (e: Exception) { null }
            throw RecipeError(
                message?.takeIf { res.status.value != 401 }
                    ?: when (res.status.value) {
                        401 -> "The app key doesn't match the server's. Check cookiecrumbles.appKey in local.properties."
                        404 -> "That recipe isn't on the server any more."
                        else -> "The recipe server had a problem (${res.status.value})."
                    },
            )
        }
        return try {
            res.body()
        } catch (e: Exception) {
            throw RecipeError("The server sent something this app can't read. The app may need updating.")
        }
    }
}

@Serializable
private data class ErrorBody(val error: String)
