package io.github.kezlab.studytimer

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class SessionApiTest {
    private val session = Session("75fad622-9ada-47b7-af2a-538087486cc5", 110_000, 10)
    private val saved = """{"id":"${session.id}","endedAtMs":110000,"seconds":10}"""
    private val server = MockWebServer().apply { start() }
    private val api = SessionApi("http://127.0.0.1:${server.port}")

    @After fun stop() = server.close()

    @Test fun acceptsCreateAndReplayForTheSameSession() = runBlocking {
        for (code in listOf(201, 200)) {
            server.enqueue(MockResponse(code = code, body = saved))
            assertTrue(api.upload(session))
            val request = server.takeRequest()
            assertEquals("PUT", request.method)
            assertEquals("/sessions/${session.id}", request.url.encodedPath)
            assertEquals(Json.parseToJsonElement("""{"seconds":10,"endedAtMs":110000}"""),
                Json.parseToJsonElement(requireNotNull(request.body).utf8()))
        }
    }

    @Test fun rejectsUnconfirmedDataEvenOnSuccessfulHttpStatus() = runBlocking {
        for (body in listOf("not JSON", "{}", saved.replace("110000", "120000"))) {
            server.enqueue(MockResponse(body = body))
            assertFalse(api.upload(session))
        }
    }

    @Test fun signedInUploadsBindTokenAndKeepPausedIntervals() = runBlocking {
        val auth = Access("test-session", Profile("one", "one", "12345678"))
        val split = session.copy(spans = listOf(Span(50_000, 55_000), Span(105_000, 110_000)))
        server.enqueue(MockResponse(code = 201, body = Json.encodeToString(split)))
        assertTrue(api.upload(split, auth))
        val request = server.takeRequest()
        assertEquals("Bearer test-session", request.headers["Authorization"])
        assertEquals("/v1/sessions/${session.id}", request.url.encodedPath)
        assertTrue(requireNotNull(request.body).utf8().contains("spans"))
        server.enqueue(MockResponse(code = 200, body = saved))
        assertFalse(api.upload(split, auth))
        server.takeRequest()
        server.enqueue(MockResponse(code = 200, body = saved))
        assertTrue(api.upload(split))
        val guest = server.takeRequest()
        assertNull(guest.headers["Authorization"])
        assertFalse(requireNotNull(guest.body).utf8().contains("spans"))
    }

    @Test fun failedLoginDoesNotForwardCredentialsOnRedirect() = runBlocking {
        server.enqueue(MockResponse(code = 307, headers = okhttp3.Headers.headersOf("Location", "/other")))
        try {
            api.signIn("guest", "fixture-only", null)
            fail("redirect must fail")
        } catch (e: ServiceProblem) {
            assertEquals(307, e.status)
        }
        assertEquals(1, server.requestCount)
    }

    @Test fun leavesRejectedRecordsPending() = runBlocking {
        for (code in listOf(409, 503)) {
            server.enqueue(MockResponse(code = code, body = saved))
            assertFalse(api.upload(session))
        }
    }
}
