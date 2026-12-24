package wiki.asaf.wikisayit.data.wikidata

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import wiki.asaf.wikisayit.network.MediaWikiApiException
import wiki.asaf.wikisayit.network.NoAuthTokenProvider
import wiki.asaf.wikisayit.network.WikimediaClients
import wiki.asaf.wikisayit.ui.session.EntryKind
import wiki.asaf.wikisayit.ui.session.QueueEntry

class P443StatementWriterTest {
    private fun writerFor(
        responseBody: String,
        existingClaims: String = """{"claims":{}}""",
        captureRequestBody: (String) -> Unit = {},
    ): P443StatementWriter {
        val engine =
            MockEngine { request ->
                if (request.method == HttpMethod.Get) {
                    respond(
                        content =
                            if (request.url.parameters["action"] == "wbgetclaims") {
                                existingClaims
                            } else {
                                """{"query":{"tokens":{"csrftoken":"fake+csrf+token"}}}"""
                            },
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                } else {
                    captureRequestBody((request.body as FormDataContent).formData.toString())
                    respond(
                        content = responseBody,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            }
        val httpClient =
            HttpClient(engine) {
                expectSuccess = false
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }
        return P443StatementWriter(WikimediaClients(httpClient, NoAuthTokenProvider))
    }

    @Test
    fun `successful claim creation for an item completes without error`() =
        runTest {
            var body = ""
            val writer = writerFor("""{"success":1,"claim":{"id":"Q42${'$'}abc"}}""") { body = it }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "uk-Q42-мова-Ijon.ogg")

            assertTrue(body.contains("Q42"))
            assertTrue(body.contains("P443"))
        }

    @Test
    fun `claim creation for a lexeme form targets the specific form id, not the lexeme`() =
        runTest {
            var body = ""
            val writer = writerFor("""{"success":1}""") { body = it }
            val entry =
                QueueEntry(
                    label = "мова",
                    kind = EntryKind.FORM,
                    detail = "form",
                    lexemeId = "L708539",
                    formId = "L708539-F1",
                )

            writer.addPronunciation(entry, "uk-L708539-мова-Ijon.ogg")

            assertTrue(body.contains("L708539-F1"))
        }

    @Test
    fun `a credited speaker name adds a P2093 qualifier on the returned claim`() =
        runTest {
            val bodies = mutableListOf<String>()
            val writer = writerFor("""{"success":1,"claim":{"id":"Q42${'$'}abc"}}""") { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "uk-Q42-мова-Ijon.ogg", speakerName = "Yonatan", username = "Ijon")

            assertTrue(bodies.any { it.contains("wbsetqualifier") && it.contains("P2093") && it.contains("Yonatan") })
        }

    @Test
    fun `a speaker name identical to the username does not add a P2093 qualifier`() =
        runTest {
            val bodies = mutableListOf<String>()
            val writer = writerFor("""{"success":1,"claim":{"id":"Q42${'$'}abc"}}""") { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "uk-Q42-мова-Ijon.ogg", speakerName = "Ijon", username = "Ijon")

            assertTrue(bodies.none { it.contains("wbsetqualifier") })
        }

    @Test
    fun `a dialect adds a P518 qualifier on the returned claim`() =
        runTest {
            val bodies = mutableListOf<String>()
            val writer = writerFor("""{"success":1,"claim":{"id":"Q42${'$'}abc"}}""") { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "uk-Q42-мова-Ijon.ogg", dialect = "Litvish")

            assertTrue(bodies.any { it.contains("wbsetqualifier") && it.contains("P518") && it.contains("Litvish") })
        }

    private fun existingClaim(
        file: String,
        qualifiers: String = "{}",
    ) = """{"claims":{"P443":[{"id":"Q42${'$'}old","mainsnak":{"snaktype":"value","datavalue":
        {"value":"$file","type":"string"}},"qualifiers":$qualifiers}]}}"""

    @Test
    fun `a file that is already linked is not linked again`() =
        runTest {
            val bodies = mutableListOf<String>()
            val writer =
                writerFor("""{"success":1}""", existingClaim("SI Q42 (ukr) Ijon мова.ogg")) { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "SI_Q42_(ukr)_Ijon_мова.ogg")

            assertEquals(emptyList<String>(), bodies)
        }

    @Test
    fun `a statement for some other file does not count as linked`() =
        runTest {
            val bodies = mutableListOf<String>()
            val writer = writerFor("""{"success":1}""", existingClaim("Other.ogg")) { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "SI_Q42_(ukr)_Ijon_мова.ogg")

            assertTrue(bodies.single().contains("wbcreateclaim"))
        }

    @Test
    fun `an existing link only gets the qualifiers it lacks`() =
        runTest {
            val bodies = mutableListOf<String>()
            val existing = existingClaim("SI_Q42.ogg", qualifiers = """{"P2093":[{"snaktype":"value"}]}""")
            val writer = writerFor("""{"success":1}""", existing) { bodies.add(it) }
            val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

            writer.addPronunciation(entry, "SI_Q42.ogg", "Yonatan", "Ijon", "Litvish")

            val body = bodies.single()
            assertTrue(body.contains("wbsetqualifier") && body.contains("P518") && body.contains("Q42${'$'}old"))
        }

    @Test
    fun `a missing success flag surfaces the API error`() {
        val writer = writerFor("""{"error":{"code":"permissiondenied","info":"not allowed"}}""")
        val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "item", qid = "Q42")

        val exception =
            assertThrows(MediaWikiApiException::class.java) {
                runTest { writer.addPronunciation(entry, "uk-Q42-мова-Ijon.ogg") }
            }
        assertEquals("permissiondenied", exception.errorKey)
    }

    @Test
    fun `refuses to write a claim for an entry with no Wikidata id`() {
        val writer = writerFor("""{"success":1}""")
        val entry = QueueEntry(label = "мова", kind = EntryKind.ITEM, detail = "unresolved")

        assertThrows(IllegalArgumentException::class.java) {
            runTest { writer.addPronunciation(entry, "uk-mova-Ijon.ogg") }
        }
    }
}
