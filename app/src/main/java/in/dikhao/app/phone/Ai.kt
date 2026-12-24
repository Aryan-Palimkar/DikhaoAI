package `in`.dikhao.app.phone

import android.os.Handler
import android.os.Looper
import android.util.Log
import `in`.dikhao.app.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Talks to our server, which holds the AI key. Gives null when the AI cannot be reached. */
object Ai {
    private val background = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())

    fun lesson(request: JSONObject, done: (JSONObject?) -> Unit) = post("lesson", request, 50_000, done)
    fun rescue(request: JSONObject, done: (JSONObject?) -> Unit) = post("rescue", request, 12_000, done)

    private fun post(job: String, body: JSONObject, waitMs: Int, done: (JSONObject?) -> Unit) = background.execute {
        val started = System.currentTimeMillis()
        val answer = runCatching {
            val c = URL("${BuildConfig.SERVER}/api/$job").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 4000; c.readTimeout = waitMs; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().readText()) else null
            } finally { c.disconnect() }
        }.onFailure { Log.w("DIKHAO", "$job failed: ${it.javaClass.simpleName}") }.getOrNull()
        Log.i("DIKHAO", "$job ${answer?.let { it.optString("status") + it.optString("what") } ?: "none"} in ${System.currentTimeMillis() - started}ms")
        main.post { done(answer) }
    }.let {}
}
