package app.ammusic.platform

import app.ammusic.data.AppDirs
import app.ammusic.youtube.Log
import app.ammusic.youtube.model.YtSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val Tag = "AmLogin"
private const val LoginUrl = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
private const val ConfigScript =
    "(function(){var c=window.yt&&window.yt.config_;return c&&c.VISITOR_DATA?JSON.stringify({v:c.VISITOR_DATA,d:c.DATASYNC_ID||null}):null})()"

class LoginCancelled : CancellationException("connexion annulée")

object BrowserLogin {
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    val browser: File? by lazy {
        val programs = listOfNotNull(System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles"))
        val local = System.getenv("LOCALAPPDATA")
        (
            programs.map { "$it\\Microsoft\\Edge\\Application\\msedge.exe" } +
                programs.map { "$it\\Google\\Chrome\\Application\\chrome.exe" } +
                listOfNotNull(local?.let { "$it\\Google\\Chrome\\Application\\chrome.exe" })
            ).map(::File).firstOrNull { it.isFile }
    }

    suspend fun signIn(): YtSession = withContext(Dispatchers.IO) {
        val executable = browser ?: throw IOException("Microsoft Edge ou Google Chrome est nécessaire pour se connecter")
        val profile = AppDirs.login.apply { mkdirs() }
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val process = ProcessBuilder(
            executable.path,
            "--user-data-dir=${profile.path}",
            "--remote-debugging-port=$port",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-features=Translate,msEdgeSidebarV2",
            "--window-size=520,780",
            "--app=$LoginUrl",
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val endpoint = withTimeout(20_000) {
                var url: String? = null
                while (url == null) {
                    if (!process.isAlive) throw LoginCancelled()
                    url = debuggerUrl(port)
                    if (url == null) delay(200)
                }
                url
            }
            DevTools(endpoint).use { devtools -> waitForSession(devtools, process) }
        } finally {
            if (process.isAlive) process.destroy()
        }
    }

    private fun debuggerUrl(port: Int): String? = runCatching {
        client.newCall(Request.Builder().url("http://127.0.0.1:$port/json/version").build()).execute().use { response ->
            Json.parseToJsonElement(response.body.string()).jsonObject["webSocketDebuggerUrl"]?.jsonPrimitive?.contentOrNull
        }
    }.getOrNull()

    private suspend fun waitForSession(devtools: DevTools, process: Process): YtSession = withTimeout(15 * 60_000L) {
        var session: YtSession? = null
        while (session == null) {
            if (!process.isAlive || devtools.closed.isCompleted) throw LoginCancelled()
            val cookies = devtools.call("Storage.getCookies")["cookies"]?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .filter { it["domain"]?.jsonPrimitive?.contentOrNull.orEmpty().endsWith("youtube.com") }
            val signedIn = cookies.any { it["name"]?.jsonPrimitive?.contentOrNull == "SAPISID" }
            val page = devtools.call("Target.getTargets")["targetInfos"]?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .firstOrNull { info ->
                    info["type"]?.jsonPrimitive?.contentOrNull == "page" &&
                        runCatching { URI(info["url"]?.jsonPrimitive?.contentOrNull.orEmpty()).host }.getOrNull() == "music.youtube.com"
                }
            if (signedIn && page != null) {
                val cookie = cookies.distinctBy { it["name"]?.jsonPrimitive?.contentOrNull }
                    .joinToString("; ") { "${it["name"]!!.jsonPrimitive.content}=${it["value"]!!.jsonPrimitive.content}" }
                val config = runCatching { pageConfig(devtools, page["targetId"]!!.jsonPrimitive.content) }.getOrNull()
                Log.i(Tag, "session récupérée (${cookies.size} cookies)")
                runCatching { devtools.call("Browser.close") }
                session = YtSession(cookie, config?.first, config?.second)
            } else {
                delay(800)
            }
        }
        session
    }

    private suspend fun pageConfig(devtools: DevTools, targetId: String): Pair<String?, String?>? {
        val attached = devtools.call("Target.attachToTarget", buildJsonObject {
            put("targetId", targetId)
            put("flatten", true)
        })
        val sessionId = attached["sessionId"]?.jsonPrimitive?.contentOrNull ?: return null
        repeat(15) {
            val result = devtools.call("Runtime.evaluate", buildJsonObject {
                put("expression", ConfigScript)
                put("returnByValue", true)
            }, sessionId)
            val value = result["result"]?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
            if (value != null) {
                val config = Json.parseToJsonElement(value).jsonObject
                return config["v"]?.jsonPrimitive?.contentOrNull to config["d"]?.jsonPrimitive?.contentOrNull
            }
            delay(400)
        }
        return null
    }

    private class DevTools(url: String) : AutoCloseable {
        private val ids = AtomicInteger()
        private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()
        val closed = CompletableDeferred<Unit>()
        private val socket: WebSocket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val message = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val id = message["id"]?.jsonPrimitive?.int ?: return
                val waiting = pending.remove(id) ?: return
                val error = message["error"]?.jsonObject
                if (error != null) {
                    waiting.completeExceptionally(IOException(error["message"]?.jsonPrimitive?.contentOrNull ?: "erreur du navigateur"))
                } else {
                    waiting.complete(message["result"]?.jsonObject ?: JsonObject(emptyMap()))
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = shutDown()

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = shutDown()
        })

        private fun shutDown() {
            closed.complete(Unit)
            pending.values.forEach { it.completeExceptionally(LoginCancelled()) }
            pending.clear()
        }

        suspend fun call(method: String, params: JsonObject? = null, sessionId: String? = null): JsonObject {
            val id = ids.incrementAndGet()
            val answer = CompletableDeferred<JsonObject>()
            pending[id] = answer
            val message = buildJsonObject {
                put("id", id)
                put("method", method)
                if (params != null) put("params", params)
                if (sessionId != null) put("sessionId", sessionId)
            }
            if (!socket.send(message.toString())) {
                pending.remove(id)
                throw LoginCancelled()
            }
            return withTimeout(10_000) { answer.await() }
        }

        override fun close() {
            socket.close(1000, null)
        }
    }
}
