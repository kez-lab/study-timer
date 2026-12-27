package io.github.kezlab.studytimer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId

class ServiceProblem(val status: Int, val reason: String) : IOException(reason)

const val LOOPBACK = "http://127.0.0.1:8765"

interface StudyService {
    suspend fun upload(session: Session, auth: Access? = null): Boolean
    suspend fun signIn(login: String, password: String, nickname: String?): Access
    suspend fun logout(auth: Access)
    suspend fun sessions(auth: Access): List<Session>
    suspend fun dashboard(auth: Access, presence: Presence): Dashboard
    suspend fun nickname(auth: Access, name: String): Profile
    suspend fun friends(auth: Access, action: String, target: String)
    suspend fun shop(auth: Access, buddy: Buddy, buy: Boolean): Wallet
}

internal data class HttpReply(val status: Int, val body: String)

internal fun interface HttpInterceptor {
    suspend fun intercept(method: String, path: String, proceed: () -> HttpReply): HttpReply
}

// Each authenticated call receives the immutable session that originated it.
internal class SessionApi(
    private val endpoint: String = LOOPBACK,
    private val guestEndpoint: String = LOOPBACK,
    private val interceptor: HttpInterceptor? = null,
) : StudyService {
    private suspend inline fun <reified T> request(
        path: String, auth: Access? = null, body: JsonObject? = null,
        method: String = if (body == null) "GET" else "POST",
    ): T = withContext(Dispatchers.IO) {
        val send = { exchange(method, path, auth, body) }
        val reply = interceptor?.intercept(method, path, send) ?: send()
        if (reply.status !in 200..201) {
            val reason = runCatching {
                Json.parseToJsonElement(reply.body).jsonObject["error"]?.jsonPrimitive?.content
            }.getOrNull()
            throw ServiceProblem(reply.status, reason ?: "unavailable")
        }
        try {
            Json.decodeFromString<T>(reply.body)
        } catch (_: SerializationException) {
            throw ServiceProblem(0, "invalid_response")
        }
    }

    private fun exchange(method: String, path: String, auth: Access?, body: JsonObject?): HttpReply {
        val origin = if (path.startsWith("/v1/")) endpoint else guestEndpoint
        val connection = URL("$origin$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 2_000
            connection.readTimeout = 4_000
            connection.instanceFollowRedirects = false
            if (auth != null) connection.setRequestProperty("Authorization", "Bearer ${auth.token}")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val bytes = body.toString().toByteArray()
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..201) connection.inputStream else connection.errorStream
            return HttpReply(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun upload(session: Session, auth: Access?): Boolean {
        val local = auth == null
        val wire = if (local) session.copy(spans = emptyList()) else session
        val path = if (local) "/sessions" else "/v1/sessions"
        return try {
            request<Session>("$path/${wire.id}", auth, buildJsonObject {
                put("seconds", wire.seconds)
                put("endedAtMs", wire.endedAtMs)
                if (wire.spans.isNotEmpty()) put("spans", Json.encodeToJsonElement(wire.spans))
            }, "PUT") == wire
        } catch (_: IOException) {
            false // Keep the original local row and ID, including pause gaps.
        }
    }

    override suspend fun signIn(login: String, password: String, nickname: String?): Access =
        request(if (nickname == null) "/v1/login" else "/v1/register", body = buildJsonObject {
            put("login", login.trim())
            put("password", password)
            if (nickname != null) put("nickname", nickname.trim())
        })

    override suspend fun logout(auth: Access) {
        request<JsonObject>("/v1/logout", auth, buildJsonObject {})
    }

    override suspend fun sessions(auth: Access): List<Session> = request("/v1/sessions", auth)

    override suspend fun dashboard(auth: Access, presence: Presence): Dashboard =
        request("/v1/dashboard", auth, buildJsonObject {
            put("zone", ZoneId.systemDefault().id)
            put("activity", presence.activity)
            put("remainingMs", presence.remainingMs)
        })

    override suspend fun nickname(auth: Access, name: String): Profile =
        request("/v1/nickname", auth, buildJsonObject { put("nickname", name.trim()) })

    override suspend fun friends(auth: Access, action: String, target: String) {
        request<JsonObject>("/v1/friends", auth, buildJsonObject {
            put("action", action)
            put(if (action == "request") "code" else "id", target)
        })
    }

    override suspend fun shop(auth: Access, buddy: Buddy, buy: Boolean): Wallet =
        request("/v1/shop", auth, buildJsonObject {
            put("action", if (buy) "buy" else "equip")
            put("character", buddy.id)
        })
}
