package kg.abzsoft.leonatv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Loads [PlaybackVideoFragment] in immersive landscape mode. */
class PlaybackActivity : GuardedFragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, PlaybackVideoFragment())
                .commit()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /**
     * The remote CHANNEL +/- keys zap to the next/previous channel of the loaded playlist.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val delta = when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> 1
            KeyEvent.KEYCODE_CHANNEL_DOWN -> -1
            else -> 0
        }
        if (delta != 0) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val fragment = supportFragmentManager.findFragmentById(android.R.id.content)
                    as? PlaybackVideoFragment
                fragment?.switchChannel(delta)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
    }

    companion object {
        /** Full channel list, so the player can zap between channels. */
        const val EXTRA_CHANNELS = "Channels"

        /** Index of the channel that is playing. */
        const val EXTRA_INDEX = "ChannelIndex"
    }
}
