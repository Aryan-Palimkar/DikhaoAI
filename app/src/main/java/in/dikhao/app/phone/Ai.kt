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

    fun lesson(request: JSONObject, done: (JSONObject?, Int) -> Unit) = post("lesson", request, 50_000, done)
    /** After a failed connection, answers "no AI" at once for a while, so she never waits for a server that is not there. */
    fun rescue(request: JSONObject, done: (JSONObject?) -> Unit) {
        if (System.currentTimeMillis() < unreachableUntil) main.post { done(null) } else post("rescue", request, 12_000) { answer, _ -> done(answer) }
    }

    @Volatile private var unreachableUntil = 0L
    private fun reached(yes: Boolean) { unreachableUntil = if (yes) 0 else System.currentTimeMillis() + 20_000 }

    /** Wakes the server when practice starts, so the first rescue does not have to. */
    fun wake() = background.execute {
        runCatching {
            val c = URL("${BuildConfig.SERVER}/api/rescue").openConnection() as HttpURLConnection
            c.connectTimeout = 4000; c.readTimeout = 4000
            (if (c.responseCode < 400) c.inputStream else c.errorStream)?.use { it.readBytes() }
        }.let { reached(it.isSuccess) }
    }

    private fun post(job: String, body: JSONObject, waitMs: Int, done: (JSONObject?, Int) -> Unit) = background.execute {
        val started = System.currentTimeMillis()
        var status = 0
        val answer = runCatching {
            val c = URL("${BuildConfig.SERVER}/api/$job").openConnection() as HttpURLConnection
            try {
                // Reading the answer to the end lets Android keep the connection open for the next question.
                c.connectTimeout = 4000; c.readTimeout = waitMs; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                status = c.responseCode
                if (status == 200) c.inputStream.bufferedReader().use { JSONObject(it.readText()) }
                else {
                    c.errorStream?.close()
                    null
                }
            } catch (e: java.io.IOException) { c.disconnect(); throw e }
        }.onSuccess { reached(true) }.onFailure { reached(false); Log.w("DIKHAO", "$job failed: ${it.javaClass.simpleName}") }.getOrNull()
        Log.i("DIKHAO", "$job HTTP $status in ${System.currentTimeMillis() - started}ms")
        main.post { done(answer, status) }
    }.let {}
}
