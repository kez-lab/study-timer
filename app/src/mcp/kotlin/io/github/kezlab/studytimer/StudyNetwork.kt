package io.github.kezlab.studytimer

import io.github.kezlab.inappmcp.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Intercepts only two loopback operations. The core sees stable route names, never
 * the real URL, request, response, account or individual session ID.
 */
internal class StudyNetwork(private val server: InAppMcpServer) : HttpInterceptor {
    private val mocks = server as MockHoldSupport

    init {
        server.registerEndpoints(listOf(
            EndpointDescriptor("Study", "guestUpload", "PUT", GUEST, listOf("id"), hasBody = true),
            EndpointDescriptor("Study", "dashboard", "POST", BOARD, hasBody = true),
        ))
    }

    override suspend fun intercept(method: String, path: String, proceed: () -> HttpReply): HttpReply {
        val route = when {
            method == "PUT" && upload.matches(path) -> GUEST
            method == "POST" && path == BOARD -> BOARD
            else -> return proceed()
        }
        val started = System.nanoTime()
        val dispatch = mocks.dispatchMockRule(method, route)
        val mocked = dispatch !is MockDispatch.NoMatch
        var status = 0
        try {
            val reply = when (dispatch) {
                MockDispatch.NoMatch -> proceed()
                is MockDispatch.Immediate -> failure(dispatch.rule)
                is MockDispatch.Held -> {
                    // SessionApi runs on Dispatchers.IO. Bound the wait and observe owner cancellation.
                    val context = currentCoroutineContext()
                    when (val outcome = dispatch.handle.awaitBlocking { !context.isActive }) {
                        is HoldOutcome.Released -> failure(outcome.rule)
                        is HoldOutcome.Cancelled, is HoldOutcome.TimedOut -> throw IOException("Mock interrupted")
                    }
                }
                is MockDispatch.Rejected -> throw IOException("Mock rejected")
            }
            status = reply.status
            return reply
        } finally {
            server.recordNetworkLog(NetworkLogEntry(
                method = method, url = route, path = route, statusCode = status,
                durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                mocked = mocked, responsePreview = "",
            ))
        }
    }

    // A tool cannot mark work as uploaded or supply a fabricated account or wallet.
    private suspend fun failure(rule: ApiMockRule): HttpReply {
        delay(rule.delayMs.coerceIn(0L, 30_000L))
        currentCoroutineContext().ensureActive()
        return HttpReply(rule.statusCode.takeIf { it in 400..599 } ?: 503, """{"error":"unavailable"}""")
    }

    private companion object {
        const val GUEST = "/sessions/{id}"
        const val BOARD = "/v1/dashboard"
        val upload = Regex("/sessions/[^/]+")
    }
}
