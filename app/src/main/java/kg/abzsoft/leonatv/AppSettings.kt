package kg.abzsoft.leonatv

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores user preferences: playlist address and autostart flag.
 */
object AppSettings {

    /**
     * Playlist used until the user sets a different address in settings.
     */
    const val DEFAULT_PLAYLIST_URL =
        "https://raw.githubusercontent.com/sergeizoni4/yuu/refs/heads/main/main."

    private const val PREFS_NAME = "leonatv_settings"
    private const val KEY_PLAYLIST_URL = "playlist_url"
    private const val KEY_AUTOSTART = "autostart"
    private const val KEY_VIDEO_SCALE = "video_scale_mode"
    private const val KEY_RESUME_LAST = "resume_last_channel"
    private const val KEY_LAST_CHANNEL_URL = "last_channel_url"
    private const val KEY_LAST_CHANNEL_TITLE = "last_channel_title"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPlaylistUrl(context: Context): String {
        val url = prefs(context).getString(KEY_PLAYLIST_URL, null)
        return if (url.isNullOrBlank()) DEFAULT_PLAYLIST_URL else url.trim()
    }

    fun setPlaylistUrl(context: Context, url: String) {
        val value = url.trim()
        if (value.isBlank()) {
            resetPlaylistUrl(context)
        } else {
            prefs(context).edit().putString(KEY_PLAYLIST_URL, value).apply()
        }
    }

    fun resetPlaylistUrl(context: Context) {
        prefs(context).edit().remove(KEY_PLAYLIST_URL).apply()
    }

    fun isAutostartEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTOSTART, false)

    fun setAutostartEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTOSTART, enabled).apply()
    }

    fun getVideoScaleMode(context: Context): VideoScaleMode =
        VideoScaleMode.fromValue(
            prefs(context).getInt(KEY_VIDEO_SCALE, VideoScaleMode.FIT.value)
        )

    fun setVideoScaleMode(context: Context, mode: VideoScaleMode) {
        prefs(context).edit().putInt(KEY_VIDEO_SCALE, mode.value).apply()
    }

    /** Whether the last watched channel is reopened when the app starts. */
    fun isResumeLastChannelEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RESUME_LAST, true)

    fun setResumeLastChannelEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RESUME_LAST, enabled).apply()
    }

    /** Remembers the channel that is currently playing. */
    fun setLastChannel(context: Context, channel: Movie) {
        val url = channel.videoUrl ?: return
        prefs(context).edit()
            .putString(KEY_LAST_CHANNEL_URL, url)
            .putString(KEY_LAST_CHANNEL_TITLE, channel.title)
            .apply()
    }

    /**
     * Returns the last watched channel if it is still present in the playlist.
     */
    fun findLastChannel(context: Context, channels: List<Movie>): Movie? {
        val url = prefs(context).getString(KEY_LAST_CHANNEL_URL, null).orEmpty()
        if (url.isBlank()) return null
        return channels.firstOrNull { it.videoUrl == url }
    }

    fun clearLastChannel(context: Context) {
        prefs(context).edit()
            .remove(KEY_LAST_CHANNEL_URL)
            .remove(KEY_LAST_CHANNEL_TITLE)
            .apply()
    }
}
