package kg.abzsoft.leonatv

import android.os.Bundle
import android.view.KeyEvent
import androidx.fragment.app.FragmentActivity

/**
 * Base activity that ignores the tail of the remote "OK" press which opened it.
 *
 * The click on a channel tile is handled on key-up in the previous activity, but on a real
 * remote the key-up can be delivered to the freshly opened screen as well, where it would
 * activate the focused control (start playback action, cycle a setting, close the screen).
 * Presses that started in this activity are unaffected: their key-down is seen first.
 */
open class GuardedFragmentActivity : FragmentActivity() {

    private var sawClickDown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A restored screen was not opened by a press that can leak into it.
        if (savedInstanceState == null) sawClickDown = false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isClickKey(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                sawClickDown = true
            } else if (!sawClickDown) {
                // Key-up without a key-down in this screen: it belongs to the previous screen.
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isClickKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
}
