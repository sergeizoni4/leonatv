package kg.abzsoft.leonatv

import android.os.Bundle

/**
 * Hosts [SettingsFragment] with the playlist address and autostart options.
 */
class SettingsActivity : GuardedFragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_fragment, SettingsFragment())
                .commit()
        }
    }
}
