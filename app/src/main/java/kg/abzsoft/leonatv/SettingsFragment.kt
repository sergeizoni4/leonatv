package kg.abzsoft.leonatv

import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import kotlin.math.roundToInt

/**
 * TV-friendly settings screen.
 *
 * Rows follow the same card style as the channel grid: video scaling, playlist address,
 * autostart, resuming the last channel and resetting the playlist address.
 */
class SettingsFragment : Fragment() {

    private lateinit var scaleRow: View
    private lateinit var scaleValue: TextView
    private lateinit var playlistRow: View
    private lateinit var playlistDescription: TextView
    private lateinit var channelsRow: View
    private lateinit var channelsDescription: TextView
    private lateinit var pruneRow: View
    private lateinit var autostartRow: View
    private lateinit var autostartDescription: TextView
    private lateinit var autostartToggle: ImageView
    private lateinit var resumeRow: View
    private lateinit var resumeDescription: TextView
    private lateinit var resumeToggle: ImageView
    private lateinit var resetRow: View
    private lateinit var aboutRow: View
    private lateinit var aboutDescription: TextView
    private lateinit var doneButton: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        scaleRow = view.findViewById(R.id.row_scale)
        scaleValue = scaleRow.findViewById(R.id.setting_value)
        playlistRow = view.findViewById(R.id.row_playlist)
        playlistDescription = playlistRow.findViewById(R.id.setting_description)
        channelsRow = view.findViewById(R.id.row_channels)
        channelsDescription = channelsRow.findViewById(R.id.setting_description)
        pruneRow = view.findViewById(R.id.row_prune)
        autostartRow = view.findViewById(R.id.row_autostart)
        autostartDescription = autostartRow.findViewById(R.id.setting_description)
        autostartToggle = autostartRow.findViewById(R.id.setting_toggle)
        resumeRow = view.findViewById(R.id.row_resume)
        resumeDescription = resumeRow.findViewById(R.id.setting_description)
        resumeToggle = resumeRow.findViewById(R.id.setting_toggle)
        resetRow = view.findViewById(R.id.row_reset)
        aboutRow = view.findViewById(R.id.row_about)
        aboutDescription = aboutRow.findViewById(R.id.setting_description)
        doneButton = view.findViewById(R.id.button_done)

        bindRow(scaleRow, R.drawable.ic_scale_fit, R.string.settings_video_scale)
        scaleValue.isVisible = true
        scaleRow.setOnClickListener { cycleScaleMode() }

        bindRow(playlistRow, R.drawable.ic_link, R.string.settings_playlist_url)
        playlistRow.findViewById<ImageView>(R.id.setting_chevron).isVisible = true
        playlistRow.setOnClickListener { showPlaylistUrlDialog() }

        bindRow(channelsRow, R.drawable.ic_list, R.string.settings_channels)
        channelsRow.findViewById<ImageView>(R.id.setting_chevron).isVisible = true
        channelsRow.setOnClickListener {
            startActivity(Intent(requireContext(), ChannelEditorActivity::class.java))
        }

        bindRow(pruneRow, R.drawable.ic_cleanup, R.string.settings_prune)
        pruneRow.findViewById<TextView>(R.id.setting_description)
            .setText(R.string.settings_prune_description)
        pruneRow.findViewById<ImageView>(R.id.setting_chevron).isVisible = true
        pruneRow.setOnClickListener { showPruneDialog() }

        bindRow(autostartRow, R.drawable.ic_power, R.string.settings_autostart)
        autostartToggle.isVisible = true
        autostartRow.setOnClickListener {
            setAutostart(!AppSettings.isAutostartEnabled(requireContext()))
        }

        bindRow(resumeRow, R.drawable.ic_play_circle, R.string.settings_resume_last)
        resumeToggle.isVisible = true
        resumeRow.setOnClickListener {
            setResumeLastChannel(!AppSettings.isResumeLastChannelEnabled(requireContext()))
        }

        bindRow(resetRow, R.drawable.ic_refresh, R.string.settings_reset_url)
        resetRow.findViewById<TextView>(R.id.setting_description)
            .setText(R.string.settings_reset_url_description)
        resetRow.findViewById<ImageView>(R.id.setting_chevron).isVisible = true
        resetRow.setOnClickListener { resetPlaylistUrl() }

        bindRow(aboutRow, R.drawable.ic_info, R.string.settings_about)
        aboutRow.findViewById<ImageView>(R.id.setting_chevron).isVisible = true
        aboutRow.setOnClickListener { showAboutDialog() }

        doneButton.setOnClickListener { activity?.finish() }

        applySystemBarInsets(view)
        renderSettings()

        if (savedInstanceState == null) {
            view.post { if (isAdded) scaleRow.requestFocus() }
        }
    }

    override fun onResume() {
        super.onResume()
        renderSettings()
    }

    private fun bindRow(row: View, iconRes: Int, titleRes: Int) {
        row.findViewById<ImageView>(R.id.setting_icon).setImageResource(iconRes)
        row.findViewById<TextView>(R.id.setting_title).setText(titleRes)
        row.setOnFocusChangeListener { view, hasFocus ->
            view.animate()
                .translationX(if (hasFocus) dp(FOCUSED_SHIFT_DP) else 0f)
                .setDuration(FOCUS_ANIMATION_MS)
                .start()
        }
    }

    private fun renderSettings() {
        val context = context ?: return

        scaleValue.text = getString(AppSettings.getVideoScaleMode(context).labelRes)
        playlistDescription.text = AppSettings.getPlaylistUrl(context)

        val saved = ChannelStore.load(context)
        channelsDescription.text = if (saved == null) {
            getString(R.string.settings_channels_description)
        } else {
            resources.getQuantityString(R.plurals.channels_count, saved.size, saved.size) +
                " · " + getString(R.string.settings_channels_description)
        }

        val autostart = AppSettings.isAutostartEnabled(context)
        autostartToggle.isSelected = autostart
        autostartDescription.setText(
            if (autostart) R.string.settings_autostart_on else R.string.settings_autostart_off
        )

        val resume = AppSettings.isResumeLastChannelEnabled(context)
        resumeToggle.isSelected = resume
        resumeDescription.setText(
            if (resume) R.string.settings_resume_last_on else R.string.settings_resume_last_off
        )

        aboutDescription.text = getString(
            R.string.settings_about_description,
            appVersion(),
            getString(R.string.app_developer)
        )
    }

    private fun cycleScaleMode() {
        val context = requireContext()
        val next = AppSettings.getVideoScaleMode(context).next()
        AppSettings.setVideoScaleMode(context, next)
        renderSettings()
        Toast.makeText(
            context,
            getString(R.string.scale_changed, getString(next.labelRes)),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun setAutostart(enabled: Boolean) {
        val context = requireContext()
        AppSettings.setAutostartEnabled(context, enabled)
        renderSettings()
        if (enabled) requestOverlayPermission()
    }

    private fun setResumeLastChannel(enabled: Boolean) {
        AppSettings.setResumeLastChannelEnabled(requireContext(), enabled)
        renderSettings()
    }

    private fun resetPlaylistUrl() {
        val context = requireContext()
        AppSettings.resetPlaylistUrl(context)
        renderSettings()
        Toast.makeText(context, R.string.settings_url_reset, Toast.LENGTH_SHORT).show()
    }

    /**
     * Shows a card-style editor for the playlist address.
     */
    private fun showPlaylistUrlDialog() {
        val context = requireContext()
        val dialog = Dialog(context, R.style.Theme_Leonatv_Dialog)
        val content = layoutInflater.inflate(R.layout.dialog_playlist_url, null)
        val input = content.findViewById<EditText>(R.id.playlist_url_input)

        input.setText(AppSettings.getPlaylistUrl(context))
        input.setSelection(input.text.length)
        input.imeOptions = input.imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI

        content.findViewById<View>(R.id.button_cancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.button_save).setOnClickListener {
            if (savePlaylistUrl(input.text.toString())) dialog.dismiss()
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && savePlaylistUrl(input.text.toString())) {
                dialog.dismiss()
                true
            } else {
                false
            }
        }

        dialog.setContentView(content)
        dialog.setOnDismissListener { if (isAdded) playlistRow.requestFocus() }
        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (resources.displayMetrics.widthPixels * DIALOG_WIDTH_FRACTION).roundToInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.65f)
            setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            )
        }
        input.requestFocus()
    }

    /**
     * Probes every channel and keeps only the ones that answer; the rest are dropped
     * and the result is saved right away. If no channel answers at all (most likely the
     * device is offline), the list is left untouched.
     */
    private fun showPruneDialog() {
        val context = requireContext()
        val content = layoutInflater.inflate(R.layout.dialog_channel_check, null)
        val spinner = content.findViewById<ProgressBar>(R.id.prune_spinner)
        val icon = content.findViewById<ImageView>(R.id.prune_status_icon)
        val status = content.findViewById<TextView>(R.id.prune_status)
        val detail = content.findViewById<TextView>(R.id.prune_detail)
        val bar = content.findViewById<ProgressBar>(R.id.prune_progress)
        val close = content.findViewById<TextView>(R.id.button_prune_close)

        val dialog = TvDialogs.show(context, content, DIALOG_WIDTH_FRACTION)
        var checker: ChannelChecker? = null
        var finished = false

        fun finish(success: Boolean, title: String, message: String) {
            finished = true
            spinner.isVisible = false
            icon.isVisible = true
            icon.setImageResource(if (success) R.drawable.ic_check else R.drawable.ic_error)
            icon.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(
                    context,
                    if (success) R.color.status_success else R.color.status_error
                )
            )
            status.text = title
            detail.text = message
            close.setText(R.string.about_close)
            close.requestFocus()
        }

        fun runCheck(channels: List<Movie>) {
            if (!dialog.isShowing) return
            if (channels.isEmpty()) {
                finish(false, getString(R.string.prune_empty), "")
                return
            }
            bar.max = channels.size
            status.text = getString(R.string.prune_progress, 0, channels.size)
            checker = ChannelChecker(
                onProgress = { checked, total, alive ->
                    if (!dialog.isShowing) return@ChannelChecker
                    bar.progress = checked
                    status.text = getString(R.string.prune_progress, checked, total)
                    detail.text = getString(R.string.prune_counts, alive, checked - alive)
                },
                onFinished = { alive, dead ->
                    if (!isAdded || !dialog.isShowing) return@ChannelChecker
                    when {
                        dead.isEmpty() -> finish(
                            true,
                            getString(R.string.prune_nothing),
                            getString(R.string.prune_nothing_detail, alive.size)
                        )

                        alive.isEmpty() -> finish(
                            false,
                            getString(R.string.prune_all_dead),
                            getString(R.string.prune_all_dead_detail)
                        )

                        else -> {
                            ChannelStore.save(context, ChannelStore.normalize(alive))
                            renderSettings()
                            finish(
                                true,
                                getString(R.string.prune_done, dead.size),
                                getString(R.string.prune_done_detail, alive.size)
                            )
                        }
                    }
                }
            ).also { it.start(channels) }
        }

        close.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener {
            if (!finished) checker?.cancel()
            if (isAdded) pruneRow.requestFocus()
        }
        close.requestFocus()

        val saved = ChannelStore.load(context)
        if (saved != null) {
            runCheck(saved)
            return
        }
        // Nothing saved yet: check the channels of the playlist address.
        status.setText(R.string.prune_preparing)
        PlaylistLoader.load(AppSettings.getPlaylistUrl(context)) { result ->
            if (!isAdded || !dialog.isShowing) return@load
            when (result) {
                is PlaylistResult.Success -> runCheck(result.channels)
                is PlaylistResult.Error -> finish(
                    false,
                    getString(R.string.prune_failed, result.message),
                    ""
                )
            }
        }
    }

    /**
     * Shows a card with the app logo, version and developer details.
     */
    private fun showAboutDialog() {
        val context = requireContext()
        val dialog = Dialog(context, R.style.Theme_Leonatv_Dialog)
        val content = layoutInflater.inflate(R.layout.dialog_about, null)

        content.findViewById<TextView>(R.id.about_version).text = appVersion()
        content.findViewById<TextView>(R.id.about_package).text = context.packageName
        content.findViewById<View>(R.id.button_close).setOnClickListener { dialog.dismiss() }

        dialog.setContentView(content)
        dialog.setOnDismissListener { if (isAdded) aboutRow.requestFocus() }
        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (resources.displayMetrics.widthPixels * DIALOG_WIDTH_FRACTION).roundToInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.65f)
        }
        content.findViewById<View>(R.id.button_close).requestFocus()
    }

    /** Version name and build number, for example "1.1 (2)". */
    private fun appVersion(): String {
        val context = requireContext()
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName} ($code)"
        } catch (ignored: PackageManager.NameNotFoundException) {
            getString(R.string.about_version_unknown)
        }
    }

    private fun savePlaylistUrl(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        val valid = url.startsWith("http://", true) || url.startsWith("https://", true)
        if (!valid) {
            Toast.makeText(requireContext(), R.string.settings_url_invalid, Toast.LENGTH_SHORT)
                .show()
            return false
        }

        val context = requireContext()
        AppSettings.setPlaylistUrl(context, url)
        renderSettings()
        Toast.makeText(context, R.string.settings_url_saved, Toast.LENGTH_SHORT).show()
        return true
    }

    /**
     * Starting an activity right after boot is restricted on Android 10+.
     * The "display over other apps" permission makes the app exempt from that restriction.
     */
    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val context = requireContext()
        if (Settings.canDrawOverlays(context)) return

        Toast.makeText(context, R.string.settings_overlay_needed, Toast.LENGTH_LONG).show()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        try {
            startActivity(intent)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (ignored: Exception) {
                // Some TV devices do not expose this screen; autostart still works on them.
            }
        }
    }

    private fun applySystemBarInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(
                left = bars.left,
                top = bars.top,
                right = bars.right,
                bottom = bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun dp(value: Int): Float = value * resources.displayMetrics.density

    private companion object {
        const val FOCUSED_SHIFT_DP = 4
        const val FOCUS_ANIMATION_MS = 140L
        const val DIALOG_WIDTH_FRACTION = 0.62f
    }
}
