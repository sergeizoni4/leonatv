package kg.abzsoft.leonatv

import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Probes every channel stream and reports which ones answer.
 *
 * A channel counts as available when its address answers with HTTP 2xx/3xx.
 * Addresses that cannot be probed over HTTP (udp://, rtmp://, rtsp://…) are kept.
 * All callbacks are delivered on the main thread.
 */
class ChannelChecker(
    private val onProgress: (checked: Int, total: Int, alive: Int) -> Unit,
    private val onFinished: (alive: List<Movie>, dead: List<Movie>) -> Unit
) {

    private val cancelled = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var executor: ExecutorService? = null

    fun start(channels: List<Movie>) {
        val total = channels.size
        if (total == 0) {
            onFinished(emptyList(), emptyList())
            return
        }

        val results = BooleanArray(total)
        val checked = AtomicInteger(0)
        val alive = AtomicInteger(0)
        val pool = Executors.newFixedThreadPool(PARALLELISM) { runnable ->
            Thread(runnable, "channel-checker").apply { isDaemon = true }
        }
        executor = pool

        channels.forEachIndexed { index, channel ->
            pool.execute {
                if (cancelled.get()) return@execute
                val ok = isAvailable(channel.videoUrl.orEmpty())
                results[index] = ok
                val aliveNow = if (ok) alive.incrementAndGet() else alive.get()
                val done = checked.incrementAndGet()
                mainHandler.post {
                    if (cancelled.get()) return@post
                    onProgress(done, total, aliveNow)
                    if (done == total) {
                        val (good, bad) = channels.indices.partition { results[it] }
                        onFinished(good.map { channels[it] }, bad.map { channels[it] })
                    }
                }
            }
        }
        pool.shutdown()
    }

    fun cancel() {
        cancelled.set(true)
        executor?.shutdownNow()
    }

    private fun isAvailable(address: String): Boolean {
        val url = address.trim()
        if (url.isEmpty()) return false
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "http" && scheme != "https") return true

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
                // Only the first bytes are needed: live streams never end.
                setRequestProperty("Range", "bytes=0-1023")
                setRequestProperty("User-Agent", "leonatv/1.1 (Android TV)")
                setRequestProperty("Accept", "*/*")
            }
            connection.responseCode in 200..399
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val PARALLELISM = 8
        const val TIMEOUT_MS = 8_000
    }
}
