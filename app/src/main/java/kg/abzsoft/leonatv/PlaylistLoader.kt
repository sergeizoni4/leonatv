package kg.abzsoft.leonatv

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

sealed class PlaylistResult {
    data class Success(val channels: List<Movie>) : PlaylistResult()
    data class Error(val message: String) : PlaylistResult()
}

/**
 * Downloads a playlist in the background and delivers the parsed channels on the main thread.
 */
object PlaylistLoader {

    private const val TAG = "PlaylistLoader"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun load(url: String, callback: (PlaylistResult) -> Unit) {
        executor.execute {
            val result = try {
                val content = download(url)
                val channels = M3uParser.parse(content)
                if (channels.isEmpty()) {
                    PlaylistResult.Error("Playlist is empty or has unsupported format")
                } else {
                    PlaylistResult.Success(channels)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load playlist: $url", e)
                PlaylistResult.Error(e.message ?: e.javaClass.simpleName)
            }
            mainHandler.post { callback(result) }
        }
    }

    private fun download(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "leonatv/1.1 (Android TV)")
            setRequestProperty("Accept", "*/*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return BufferedReader(
                InputStreamReader(connection.inputStream, Charsets.UTF_8)
            ).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
