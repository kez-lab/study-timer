package io.github.kezlab.studytimer

import io.github.kezlab.inappmcp.ApiMockRule
import io.github.kezlab.inappmcp.InAppMcp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class StudyNetworkTest {
    private val server = InAppMcp.create()
    private val network = StudyNetwork(server)
    private val guestRoute = "/sessions/{id}"

    @Test fun oneShotInjectionLeavesRetryRealAndRedactsBothReplies() = runBlocking {
        val path = "/sessions/never-emit-this-identifier"
        server.putMockRule(ApiMockRule(guestRoute, 503, method = "PUT", remainingHits = 1))
        val down = network.intercept("PUT", path) { error("Fault must not reach the server") }
        assertEquals(503, down.status)
        val saved = network.intercept("PUT", path) { HttpReply(201, "never-emit-this-reply") }
        assertEquals(201, saved.status)
        val entries = server.recentNetworkLogs()
        assertEquals(2, entries.size)
        assertEquals(503, entries.single { it.mocked }.statusCode)
        assertEquals(201, entries.single { !it.mocked }.statusCode)
        assertTrue(entries.all { it.path == guestRoute && it.url == guestRoute && it.responsePreview.isEmpty() })
    }

    @Test fun authAndOwnerOperationsAreNeverInterceptedOrRecorded() = runBlocking {
        for ((method, path) in listOf(
            "POST" to "/v1/login", "POST" to "/v1/register", "POST" to "/v1/logout",
            "GET" to "/v1/sessions", "PUT" to "/v1/sessions/owner",
            "POST" to "/v1/shop", "POST" to "/v1/friends", "POST" to "/v1/nickname",
        )) {
            server.putMockRule(ApiMockRule(path, 503))
            val real = HttpReply(200, "private")
            assertSame(real, network.intercept(method, path) { real })
        }
        assertTrue(server.recentNetworkLogs().isEmpty())
    }

    @Test fun dashboardErrorsCannotInjectAnAccountOrLedger() = runBlocking {
        val path = "/v1/dashboard"
        for ((requested, effective) in listOf(401 to 401, 200 to 503, 302 to 503)) {
            server.putMockRule(ApiMockRule(path, requested, body = "private"))
            val failure = network.intercept("POST", path) { error("Unexpected real call") }
            assertEquals(effective, failure.status)
            assertFalse(failure.body.contains("private"))
        }
        assertFalse(server.recentNetworkLogs().toString().contains("private"))
    }

    @Test fun ioFailureDoesNotExposeExceptionDetails() = runBlocking {
        try {
            network.intercept("PUT", "/sessions/example") { throw IOException("private") }
            fail("The caller must see an IOException")
        } catch (_: IOException) {
            val log = server.recentNetworkLogs().single()
            assertEquals(0, log.statusCode)
            assertFalse(log.mocked)
            assertFalse(log.toString().contains("private"))
        }
    }
}
