package kg.abzsoft.leonatv

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

/**
 * Loads the channel list from the playlist configured in settings and shows it
 * as a responsive grid of rounded tiles.
 */
class MainFragment : Fragment() {

    private lateinit var grid: RecyclerView
    private lateinit var headerSubtitle: TextView
    private lateinit var buttonRefresh: ImageButton
    private lateinit var buttonSettings: ImageButton
    private lateinit var loadingState: View
    private lateinit var errorState: View
    private lateinit var errorMessage: TextView
    private lateinit var buttonRetry: TextView

    private val channelAdapter = ChannelAdapter(::play, ::showContextMenu)

    private var channels: List<Movie> = emptyList()
    /** [ChannelStore.revision] of the list on screen; -1 when nothing was shown yet. */
    private var shownRevision = -1L
    private var loadAttempted = false
    private var isLoading = false
    private var loadError: String? = null
    private var focusedInitialChannel = false
    private var resumeLastChannelPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Resume only on a fresh launch of the app, not on configuration changes.
        resumeLastChannelPending = savedInstanceState == null
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_channels, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        grid = view.findViewById(R.id.channel_grid)
        headerSubtitle = view.findViewById(R.id.header_subtitle)
        buttonRefresh = view.findViewById(R.id.button_refresh)
        buttonSettings = view.findViewById(R.id.button_settings)
        loadingState = view.findViewById(R.id.state_loading)
        errorState = view.findViewById(R.id.state_error)
        errorMessage = view.findViewById(R.id.error_message)
        buttonRetry = view.findViewById(R.id.button_retry)

        applySystemBarInsets(view)
        setupGrid()
        renderState()

        buttonRefresh.setOnClickListener { reloadChannels() }
        buttonSettings.setOnClickListener { openSettings() }
        buttonRetry.setOnClickListener { importFromPlaylist() }

        // Hold OK on a tile (or on the empty grid) to open the same context menu.
        grid.setOnLongClickListener {
            showContextMenu()
            true
        }
    }

    /**
     * The saved channel list is the source of truth: it is never replaced automatically.
     * The playlist address is downloaded only on the very first start (nothing saved yet)
     * or when the user asks for it with the refresh button.
     */
    override fun onResume() {
        super.onResume()
        if (isLoading) return
        val context = requireContext()
        if (ChannelStore.hasSavedList(context)) {
            if (shownRevision != ChannelStore.revision) showSavedChannels()
        } else if (!loadAttempted) {
            importFromPlaylist()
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

    private fun setupGrid() {
        val spanCount = calculateSpanCount()
        val spacing = (GRID_SPACING_DP * resources.displayMetrics.density).toInt()

        grid.layoutManager = GridLayoutManager(requireContext(), spanCount)
        grid.addItemDecoration(GridSpacingItemDecoration(spanCount, spacing))
        grid.adapter = channelAdapter
    }

    private fun calculateSpanCount(): Int {
        val widthDp = resources.configuration.screenWidthDp
        return (widthDp / MIN_TILE_WIDTH_DP).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    }

    private fun showSavedChannels() {
        val context = requireContext()
        shownRevision = ChannelStore.revision
        loadAttempted = true
        loadError = null
        showChannels(ChannelStore.load(context).orEmpty())
    }

    private fun showChannels(list: List<Movie>) {
        channels = list
        channelAdapter.submitList(channels) {
            if (!isAdded) return@submitList
            if (channels.isNotEmpty()) {
                focusFirstChannel()
                resumeLastChannelIfNeeded()
            }
        }
        renderState()
    }

    /** Downloads the playlist address and replaces the saved list with it. */
    private fun importFromPlaylist() {
        if (isLoading) return
        val url = AppSettings.getPlaylistUrl(requireContext())
        isLoading = true
        loadError = null
        renderState()
        spinRefreshButton()

        PlaylistLoader.load(url) { result ->
            if (!isAdded || view == null) return@load
            isLoading = false
            loadAttempted = true
            when (result) {
                is PlaylistResult.Success -> {
                    ChannelStore.save(requireContext(), ChannelStore.normalize(result.channels))
                    showSavedChannels()
                }

                is PlaylistResult.Error -> {
                    loadError = result.message
                    if (channels.isNotEmpty()) {
                        // Keep the current list; just report the failure.
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.channels_import_failed, result.message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    renderState()
                }
            }
        }
    }

    /** Refresh button: replacing an existing list needs an explicit confirmation. */
    private fun reloadChannels() {
        if (isLoading) return
        val context = requireContext()
        if (!ChannelStore.hasSavedList(context)) {
            importFromPlaylist()
            return
        }
        TvDialogs.confirm(
            context = context,
            title = getString(R.string.import_confirm_title),
            message = getString(
                R.string.import_confirm_message,
                AppSettings.getPlaylistUrl(context)
            ),
            confirmText = getString(R.string.import_confirm_action),
            onConfirm = { importFromPlaylist() },
            onDismiss = { if (isAdded) buttonRefresh.requestFocus() }
        )
    }

    private fun renderState() {
        val loading = isLoading && channels.isEmpty()
        val showError = !isLoading && channels.isEmpty() && loadAttempted

        if (showError) focusedInitialChannel = false

        loadingState.isVisible = loading
        errorState.isVisible = showError
        buttonRefresh.isEnabled = !isLoading
        buttonRefresh.alpha = if (isLoading) 0.55f else 1f

        headerSubtitle.text = when {
            channels.isNotEmpty() -> getString(
                R.string.header_subtitle,
                resources.getQuantityString(
                    R.plurals.channels_count,
                    channels.size,
                    channels.size
                )
            )

            loading -> getString(R.string.channels_loading)

            else -> getString(R.string.channels_offline)
        }

        if (showError) {
            val detail = loadError?.takeIf { it.isNotBlank() }
            errorMessage.text = if (detail != null) {
                getString(R.string.channels_error) + "\n\n" + detail
            } else {
                getString(R.string.channels_list_empty)
            }
            buttonRetry.post { if (isAdded) buttonRetry.requestFocus() }
        }
    }

    private fun spinRefreshButton() {
        buttonRefresh.animate().rotationBy(360f).setDuration(REFRESH_SPIN_MS).start()
    }

    private fun focusFirstChannel() {
        if (focusedInitialChannel) return
        focusedInitialChannel = true
        grid.post {
            if (!isAdded) return@post
            val holder = grid.findViewHolderForAdapterPosition(0)
            if (holder != null) {
                holder.itemView.requestFocus()
            } else {
                grid.requestFocus()
            }
        }
    }

    private fun play(channel: Movie) {
        val intent = Intent(requireContext(), PlaybackActivity::class.java)
        intent.putExtra(DetailsActivity.MOVIE, channel)
        intent.putExtra(PlaybackActivity.EXTRA_CHANNELS, ArrayList(channels))
        intent.putExtra(PlaybackActivity.EXTRA_INDEX, channels.indexOf(channel))
        startActivity(intent)
    }

    /**
     * On a fresh app start, continues playback of the channel that was watched last.
     */
    private fun resumeLastChannelIfNeeded() {
        if (!resumeLastChannelPending) return
        resumeLastChannelPending = false

        val context = context ?: return
        if (!AppSettings.isResumeLastChannelEnabled(context)) return
        val channel = AppSettings.findLastChannel(context, channels) ?: return
        if (!isAdded) return
        grid.post { if (isAdded) play(channel) }
    }

    /**
     * TV context menu: opened by holding OK on a tile.
     */
    private fun showContextMenu() {
        val context = context ?: return
        if (!isAdded) return

        val dialog = Dialog(context, R.style.Theme_Leonatv_Dialog)
        val content = layoutInflater.inflate(R.layout.dialog_main_menu, null)
        val previousFocus = activity?.currentFocus

        bindMenuItem(dialog, content, R.id.menu_editor, R.drawable.ic_list, R.string.menu_editor) {
            openEditor()
        }
        bindMenuItem(dialog, content, R.id.menu_refresh, R.drawable.ic_refresh, R.string.menu_refresh) {
            reloadChannels()
        }
        bindMenuItem(dialog, content, R.id.menu_settings, R.drawable.ic_settings, R.string.menu_settings) {
            openSettings()
        }

        dialog.setContentView(content)
        dialog.setOnDismissListener {
            if (!isAdded) return@setOnDismissListener
            val target = previousFocus?.takeIf { it.isAttachedToWindow } ?: buttonSettings
            target.requestFocus()
        }
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (resources.displayMetrics.widthPixels * MENU_WIDTH_FRACTION).roundToInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.65f)
        }
        content.findViewById<View>(R.id.menu_editor).requestFocus()
    }

    private fun bindMenuItem(
        dialog: Dialog,
        content: View,
        rowId: Int,
        iconRes: Int,
        titleRes: Int,
        action: () -> Unit
    ) {
        val row = content.findViewById<View>(rowId)
        row.findViewById<ImageView>(R.id.menu_icon).setImageResource(iconRes)
        row.findViewById<TextView>(R.id.menu_title).setText(titleRes)
        row.setOnFocusChangeListener { view, hasFocus ->
            view.animate()
                .translationX(if (hasFocus) dp(FOCUSED_SHIFT_DP) else 0f)
                .setDuration(FOCUS_ANIMATION_MS)
                .start()
        }
        row.setOnClickListener {
            dialog.dismiss()
            // Let the menu restore focus before another dialog takes over.
            grid.post { if (isAdded) action() }
        }
    }

    private fun dp(value: Int): Float = value * resources.displayMetrics.density

    private fun openEditor() {
        startActivity(Intent(requireContext(), ChannelEditorActivity::class.java))
    }

    private fun openSettings() {
        startActivity(Intent(requireContext(), SettingsActivity::class.java))
    }

    private companion object {
        const val MIN_TILE_WIDTH_DP = 240
        const val MIN_COLUMNS = 2
        const val MAX_COLUMNS = 6
        const val GRID_SPACING_DP = 14
        const val REFRESH_SPIN_MS = 700L
        const val FOCUSED_SHIFT_DP = 4
        const val FOCUS_ANIMATION_MS = 140L
        const val MENU_WIDTH_FRACTION = 0.42f
    }
}
