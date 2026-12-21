package io.github.kezlab.studytimer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// adb reverse tcp:8765 tcp:8765 maps device loopback to mock-server/server.py.
class SessionApi(private val endpoint: String = "http://127.0.0.1:8765") {
    suspend fun upload(session: Session): Boolean = withContext(Dispatchers.IO) {
        val url = URL("$endpoint/sessions/${session.id}")
        val request = url.openConnection() as HttpURLConnection
        try {
            request.requestMethod = "PUT"
            request.connectTimeout = 2_000
            request.readTimeout = 4_000
            request.instanceFollowRedirects = false
            request.doOutput = true
            request.setRequestProperty("Content-Type", "application/json")
            val body = mapOf("seconds" to session.seconds.toLong(), "endedAtMs" to session.endedAtMs)
            val bytes = Json.encodeToString(body).toByteArray()
            request.setFixedLengthStreamingMode(bytes.size)
            request.outputStream.use { it.write(bytes) }
            request.responseCode in 200..201 && request.inputStream.bufferedReader().use {
                Json.decodeFromString<Session>(it.readText()) == session
            }
        } catch (_: IOException) {
            false
        } catch (_: SerializationException) {
            false
        } finally {
            request.disconnect()
        }
    }
}
