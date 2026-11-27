package kg.abzsoft.leonatv

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local, user-editable copy of the channel list.
 *
 * Once a list is saved here, the app starts from it and never replaces it on its own:
 * the playlist address is downloaded again only when the user explicitly asks for it.
 */
object ChannelStore {

    private const val TAG = "ChannelStore"
    private const val FILE_NAME = "channels.json"

    private const val KEY_TITLE = "title"
    private const val KEY_URL = "url"
    private const val KEY_GROUP = "group"
    private const val KEY_LOGO = "logo"

    /** Incremented on every save, so screens can tell that their copy is outdated. */
    @Volatile
    var revision: Long = 0
        private set

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

    fun hasSavedList(context: Context): Boolean = file(context).exists()

    /** Returns the saved list, or null when nothing has been saved yet. */
    fun load(context: Context): List<Movie>? {
        val file = file(context)
        if (!file.exists()) return null
        return try {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString(KEY_URL).trim()
                if (url.isEmpty()) return@mapNotNull null
                Movie(
                    id = index.toLong(),
                    title = item.optString(KEY_TITLE).ifBlank { null },
                    videoUrl = url,
                    group = item.optString(KEY_GROUP).ifBlank { null },
                    studio = item.optString(KEY_GROUP).ifBlank { null },
                    cardImageUrl = item.optString(KEY_LOGO).ifBlank { null }
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Saved channel list is unreadable", e)
            null
        }
    }

    fun save(context: Context, channels: List<Movie>) {
        val array = JSONArray()
        channels.forEach { channel ->
            val url = channel.videoUrl?.trim().orEmpty()
            if (url.isEmpty()) return@forEach
            array.put(
                JSONObject()
                    .put(KEY_TITLE, channel.title.orEmpty())
                    .put(KEY_URL, url)
                    .put(KEY_GROUP, channel.group.orEmpty())
                    .put(KEY_LOGO, channel.cardImageUrl.orEmpty())
            )
        }
        // Write to a temporary file first so a crash never leaves a half-written list.
        val target = file(context)
        val temp = File(target.parentFile, "$FILE_NAME.tmp")
        temp.writeText(array.toString(), Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.delete()
            temp.renameTo(target)
        }
        revision++
    }

    /** Renumbers ids so they match positions in the list. */
    fun normalize(channels: List<Movie>): List<Movie> =
        channels.mapIndexed { index, channel -> channel.copy(id = index.toLong()) }
}
