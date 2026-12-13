package uk.co.undergroundbunker.cookiecrumbles.recipes

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeClientTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(key: String? = "secret", reply: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        RecipeClient(ServerConfig("http://server:8080/", key), MockEngine { req -> requests += req; reply(req) })

    @Test
    fun sendsTheAppKeyAndReadsTheLibrary() = runTest {
        val c = client { respond("""[{"id":"a","name":"Lamb","sourceUrl":"https://bbc.co.uk/x","updatedAt":1.5},{"id":"b","name":"Eggs"}]""", headers = json) }
        val rows = c.library()
        assertEquals(listOf("Lamb", "Eggs"), rows.map { it.name })
        assertNull(rows[1].sourceUrl)
        assertEquals("http://server:8080/v1/recipes", requests.single().url.toString())
        assertEquals("secret", requests.single().headers["X-App-Key"])
    }

    @Test
    fun noKeyHeaderWhenNoneIsSet() = runTest {
        client(key = null) { respond("[]", headers = json) }.library()
        assertNull(requests.single().headers["X-App-Key"])
    }

    @Test
    fun readsARecipe() = runTest {
        val r = client { respond(EXAMPLE, headers = json) }.recipe("6f1c")
        assertEquals("Eggs on toast", r.name)
        assertEquals(HttpMethod.Get, requests.single().method)
        assertEquals("/v1/recipes/6f1c", requests.single().url.encodedPath)
    }

    @Test
    fun showsTheServersErrorMessage() = runTest {
        val e = assertFailsWith<RecipeError> {
            client { respond("""{"error":"Something specific went wrong."}""", HttpStatusCode.InternalServerError, json) }.recipe("a")
        }
        assertEquals("Something specific went wrong.", e.message)
    }

    @Test
    fun aWrongKeyIsExplained() = runTest {
        val e = assertFailsWith<RecipeError> {
            client { respond("""{"error":"Missing or wrong app key."}""", HttpStatusCode.Unauthorized, json) }.library()
        }
        assertTrue(e.message!!.contains("local.properties"))
    }

    @Test
    fun anUnreachableServerIsExplained() = runTest {
        val e = assertFailsWith<RecipeError> { client { throw RuntimeException("connection refused") }.recipe("a") }
        assertEquals("Couldn't reach the recipe server at http://server:8080.", e.message)
    }

    @Test
    fun aNewerFormatAsksForAnUpdate() = runTest {
        val e = assertFailsWith<RecipeError> {
            client { respond(EXAMPLE.replace("\"formatVersion\": 1", "\"formatVersion\": 2"), headers = json) }.recipe("a")
        }
        assertTrue(e.message!!.contains("Update the app"))
    }

    @Test
    fun recipeIdsAreEscapedInTheUrl() = runTest {
        client { respond(EXAMPLE, headers = json) }.recipe("a/b")
        assertEquals("/v1/recipes/a%2Fb", requests.single().url.encodedPath)
    }
}
