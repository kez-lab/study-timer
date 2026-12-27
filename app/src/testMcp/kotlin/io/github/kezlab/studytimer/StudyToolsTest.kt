package io.github.kezlab.studytimer

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kezlab.inappmcp.InAppMcp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

@OptIn(ExperimentalCoroutinesApi::class)
class StudyToolsTest {
    @Volatile private var store = ViewModelStore()

    @Before fun before() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun after() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun openScreen(seconds: Int): StudyModel {
        val disk = StudyModelTest.MemoryAccounts()
        disk.notebook(null).save(Notebook(plan = Plan(focusSeconds = seconds)))
        return ViewModelProvider.create(store, viewModelFactory {
            initializer { StudyModel(disk, StudyModelTest.FakeService()) { 0L } }
        })[StudyModel::class]
    }

    @Test fun lookupNeverCreatesOrReplacesTheScreensModel() {
        assertThrows(IllegalStateException::class.java) { store.requireStudyModel() }
        val ui = openScreen(10)
        assertSame(ui, store.requireStudyModel())
        assertSame(ui, store.requireStudyModel())
        store.clear()
        assertThrows(IllegalStateException::class.java) { store.requireStudyModel() }
    }

    @Test fun registeredStatusFailsBetweenOwnersAndReadsTheNextScreen() {
        val server = InAppMcp.start(port = 0) {
            logStartupBanner = false
            registerStudyTools({ store.requireStudyModel() }, elapsed = { 0L })
        }
        fun status(): JsonObject {
            val conn = URL("http://127.0.0.1:${server.port}/mcp").openConnection() as HttpURLConnection
            return try {
                conn.connectTimeout = 3_000
                conn.readTimeout = 3_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.bufferedWriter().use {
                    it.write("""{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"study_status"}}""")
                }
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                Json.parseToJsonElement(response).jsonObject.getValue("result").jsonObject
            } finally {
                conn.disconnect()
            }
        }
        fun remaining(): Long {
            val content = status().getValue("content").jsonArray.single().jsonObject
            val summary = Json.parseToJsonElement(content.getValue("text").jsonPrimitive.content)
            return summary.jsonObject.getValue("remainingMs").jsonPrimitive.long
        }

        try {
            assertTrue(status().getValue("isError").jsonPrimitive.boolean)
            openScreen(10)
            assertEquals(10_000L, remaining())
            store.clear()
            assertTrue(status().getValue("isError").jsonPrimitive.boolean)
            store = ViewModelStore()
            openScreen(60)
            assertEquals(60_000L, remaining())
        } finally {
            server.stop()
        }
    }
}
