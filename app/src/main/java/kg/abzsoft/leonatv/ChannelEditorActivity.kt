package kg.abzsoft.leonatv

import android.os.Bundle

/**
 * Hosts [ChannelEditorFragment]: add, edit, reorder and delete channels.
 */
class ChannelEditorActivity : GuardedFragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_fragment, ChannelEditorFragment())
                .commit()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val editor = supportFragmentManager.findFragmentById(R.id.settings_fragment)
            as? ChannelEditorFragment
        if (editor != null) {
            // The editor asks about unsaved changes and finishes the activity itself.
            editor.leave()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
