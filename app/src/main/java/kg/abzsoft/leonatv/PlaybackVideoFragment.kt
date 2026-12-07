package kg.abzsoft.leonatv

import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.leanback.app.VideoSupportFragment
import androidx.leanback.app.VideoSupportFragmentGlueHost
import androidx.leanback.media.MediaPlayerAdapter
import androidx.leanback.media.PlaybackTransportControlGlue
import androidx.leanback.widget.Action
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.PlaybackControlsRow
import java.util.Date
import kotlin.math.roundToInt

/**
 * Handles video playback with media controls and picture scaling
 * (fit / fill / stretch), configurable from settings and from the player itself.
 */
class PlaybackVideoFragment : VideoSupportFragment() {

    private lateinit var playerAdapter: LiveMediaPlayerAdapter
    private lateinit var transportControlGlue: ScaleControlGlue

    private var channels: List<Movie> = emptyList()
    private var channelIndex = 0

    private var videoWidth = 0
    private var videoHeight = 0

    private var clockView: TextView? = null
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, delayToNextMinute())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val intent = activity?.intent
        @Suppress("DEPRECATION")
        val movie = intent?.getSerializableExtra(DetailsActivity.MOVIE) as? Movie
        @Suppress("DEPRECATION")
        val playlist = intent?.getSerializableExtra(PlaybackActivity.EXTRA_CHANNELS) as? ArrayList<Movie>

        channels = playlist?.toList().orEmpty()
        channelIndex = intent?.getIntExtra(PlaybackActivity.EXTRA_INDEX, 0) ?: 0
        if (channels.isEmpty() && movie != null) channels = listOf(movie)
        if (channelIndex !in channels.indices) {
            channelIndex = channels.indexOf(movie).coerceAtLeast(0)
        }
        val channel = channels.getOrNull(channelIndex) ?: movie ?: run {
            activity?.finish()
            return
        }
        AppSettings.setLastChannel(requireContext(), channel)

        val glueHost = VideoSupportFragmentGlueHost(this@PlaybackVideoFragment)
        playerAdapter = LiveMediaPlayerAdapter(requireContext())
        playerAdapter.setRepeatAction(PlaybackControlsRow.RepeatAction.INDEX_NONE)

        transportControlGlue = ScaleControlGlue(requireContext(), playerAdapter)
        transportControlGlue.host = glueHost
        transportControlGlue.title = channel.title
        transportControlGlue.subtitle = getString(R.string.playback_live)
        transportControlGlue.playWhenPrepared()

        playerAdapter.setDataSource(Uri.parse(channel.videoUrl))
        applyPlayerScalingMode()
    }

    /**
     * Switches to the next (+1) or previous (-1) channel of the playlist, wrapping around.
     */
    fun switchChannel(delta: Int) {
        if (!::playerAdapter.isInitialized || channels.size < 2) return

        channelIndex = (channelIndex + delta + channels.size) % channels.size
        val channel = channels[channelIndex]
        AppSettings.setLastChannel(requireContext(), channel)

        // Keep the current channel when the activity is recreated.
        activity?.intent?.apply {
            putExtra(DetailsActivity.MOVIE, channel)
            putExtra(PlaybackActivity.EXTRA_INDEX, channelIndex)
        }

        transportControlGlue.title = channel.title
        transportControlGlue.subtitle = getString(R.string.playback_live)
        videoWidth = 0
        videoHeight = 0

        playerAdapter.setDataSource(Uri.parse(channel.videoUrl))
        transportControlGlue.playWhenPrepared()
        applyPlayerScalingMode()
        updateLoadingIndicator()
    }

    /**
     * Leanback keeps its own "buffering" flag that is not cleared when a new source is set,
     * so after an unavailable channel the spinner could stay on a working one.
     * The indicator state is computed here from the adapter's own, per-channel state instead.
     */
    override fun onBufferingStateChanged(start: Boolean) {
        updateLoadingIndicator()
    }

    override fun onError(errorCode: Int, errorMessage: CharSequence?) {
        super.onError(errorCode, errorMessage)
        updateLoadingIndicator()
    }

    private fun updateLoadingIndicator() {
        val manager = progressBarManager ?: return
        if (!::playerAdapter.isInitialized) return
        val loading = !playerAdapter.hasError &&
            (playerAdapter.isBuffering || !playerAdapter.isPrepared)
        if (loading) manager.show() else manager.hide()
    }

    /**
     * Leanback starts the auto-hide timer on resume (pause -> play) only when the fragment
     * view has focus. After tapping the play button on a touch screen it has none, so the
     * controls stayed on screen forever. Start the hide timer ourselves in that case.
     */
    override fun setControlsOverlayAutoHideEnabled(enabled: Boolean) {
        val changed = enabled != isControlsOverlayAutoHideEnabled
        super.setControlsOverlayAutoHideEnabled(enabled)
        if (changed && enabled && isResumed && view?.hasFocus() != true) {
            tickle()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.post { applyVideoScaling() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val root = super.onCreateView(inflater, container, savedInstanceState)

        // System clock overlay in the top-left corner of the player.
        val clock = TextView(requireContext()).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setBackgroundResource(R.drawable.bg_clock)
            val padH = dp(10)
            val padV = dp(4)
            setPadding(padH, padV, padH, padV)
            alpha = 0.92f
            isFocusable = false
            isClickable = false
        }
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START
        )
        params.setMargins(dp(24), dp(16), 0, 0)
        (root as ViewGroup).addView(clock, params)
        clockView = clock
        updateClock()

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            params.setMargins(dp(24) + bars.left, dp(16) + bars.top, 0, 0)
            clock.layoutParams = params
            insets
        }
        ViewCompat.requestApplyInsets(root)

        return root
    }

    override fun onResume() {
        super.onResume()
        applyVideoScaling()
        clockHandler.removeCallbacks(clockTick)
        clockTick.run()
    }

    override fun onVideoSizeChanged(videoWidth: Int, videoHeight: Int) {
        this.videoWidth = videoWidth
        this.videoHeight = videoHeight
        applyVideoScaling()
    }

    override fun onPause() {
        super.onPause()
        transportControlGlue.pause()
        clockHandler.removeCallbacks(clockTick)
    }

    override fun onDestroyView() {
        clockHandler.removeCallbacks(clockTick)
        clockView = null
        super.onDestroyView()
    }

    private fun updateClock() {
        val view = clockView ?: return
        // TV-style 24-hour clock, independent of the phone locale.
        view.text = DateFormat.format("HH:mm", Date())
    }

    private fun delayToNextMinute(): Long =
        (60_000L - System.currentTimeMillis() % 60_000L).coerceAtLeast(1_000L)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()

    /**
     * Resizes the player surface and tells MediaPlayer how to scale the picture.
     */
    private fun applyVideoScaling() {
        val root = view ?: return
        val surface = surfaceView ?: return

        if (root.width == 0 || root.height == 0) {
            root.post { if (isAdded) applyVideoScaling() }
            return
        }

        val mode = AppSettings.getVideoScaleMode(requireContext())
        if (mode == VideoScaleMode.FIT && videoWidth > 0 && videoHeight > 0) {
            // Leanback sizes the surface to the video aspect ratio, giving black bars.
            super.onVideoSizeChanged(videoWidth, videoHeight)
        } else {
            // Full-screen surface: cropping or stretching is done by MediaPlayer.
            val params = surface.layoutParams
            if (params.width != root.width || params.height != root.height) {
                params.width = root.width
                params.height = root.height
                surface.layoutParams = params
            }
        }

        applyPlayerScalingMode(mode)
    }

    private fun applyPlayerScalingMode(
        mode: VideoScaleMode = AppSettings.getVideoScaleMode(requireContext())
    ) {
        if (!playerAdapter.isPrepared) return
        try {
            playerAdapter.mediaPlayer.setVideoScalingMode(
                if (mode == VideoScaleMode.ZOOM) {
                    MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                } else {
                    MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT
                }
            )
        } catch (ignored: RuntimeException) {
            // Not prepared yet or the device/codec does not support the requested mode.
            // The mode is applied again when the video size is known.
        }
    }

    private fun cycleScaleMode() {
        val context = requireContext()
        val next = AppSettings.getVideoScaleMode(context).next()
        AppSettings.setVideoScaleMode(context, next)
        transportControlGlue.updateScaleAction(next)
        applyVideoScaling()
        Toast.makeText(
            context,
            getString(R.string.scale_changed, getString(next.labelRes)),
            Toast.LENGTH_SHORT
        ).show()
    }

    /** Transport glue with an extra picture-scaling button in the control bar. */
    private inner class ScaleControlGlue(
        private val glueContext: android.content.Context,
        adapter: MediaPlayerAdapter
    ) : PlaybackTransportControlGlue<MediaPlayerAdapter>(glueContext, adapter) {

        private lateinit var scaleAction: PlaybackControlsRow.MultiAction

        override fun onCreateSecondaryActions(secondaryActionsAdapter: ArrayObjectAdapter) {
            super.onCreateSecondaryActions(secondaryActionsAdapter)

            scaleAction = ScaleMultiAction(ACTION_SCALE)
            scaleAction.setDrawables(
                arrayOf(
                    ContextCompat.getDrawable(glueContext, R.drawable.ic_scale_fit)!!,
                    ContextCompat.getDrawable(glueContext, R.drawable.ic_scale_zoom)!!,
                    ContextCompat.getDrawable(glueContext, R.drawable.ic_scale_stretch)!!
                )
            )
            scaleAction.setLabels(
                arrayOf(
                    glueContext.getString(R.string.scale_fit),
                    glueContext.getString(R.string.scale_zoom),
                    glueContext.getString(R.string.scale_stretch)
                )
            )
            scaleAction.setIndex(AppSettings.getVideoScaleMode(glueContext).ordinal)
            secondaryActionsAdapter.add(scaleAction)
        }

        override fun onActionClicked(action: Action) {
            if (action.id == ACTION_SCALE.toLong()) {
                cycleScaleMode()
            } else {
                super.onActionClicked(action)
            }
        }

        override fun onPreparedStateChanged() {
            super.onPreparedStateChanged()
            // Scaling can only be applied once the player has a prepared video.
            if (playerAdapter.isPrepared) applyPlayerScalingMode()
        }

        fun updateScaleAction(mode: VideoScaleMode) {
            scaleAction.setIndex(mode.ordinal)
            val adapter = controlsRow?.secondaryActionsAdapter as? ArrayObjectAdapter ?: return
            val index = adapter.indexOf(scaleAction)
            if (index >= 0) {
                adapter.notifyArrayItemRangeChanged(index, 1)
            }
        }
    }

    private companion object {
        const val ACTION_SCALE = 100
    }

    /** MediaPlayerAdapter that tracks buffering/error state per data source. */
    private inner class LiveMediaPlayerAdapter(
        context: android.content.Context
    ) : MediaPlayerAdapter(context) {

        var isBuffering = false
            private set
        var hasError = false
            private set

        override fun setDataSource(uri: Uri?): Boolean {
            isBuffering = false
            hasError = false
            return super.setDataSource(uri)
        }

        override fun onInfo(what: Int, extra: Int): Boolean {
            when (what) {
                MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                MediaPlayer.MEDIA_INFO_BUFFERING_END -> isBuffering = false
            }
            updateLoadingIndicator()
            return super.onInfo(what, extra)
        }

        override fun onError(what: Int, extra: Int): Boolean {
            hasError = true
            isBuffering = false
            updateLoadingIndicator()
            // Handled: do not report the stream as "completed".
            return true
        }
    }
}

/** Concrete multi-state action for the picture scaling button. */
private class ScaleMultiAction(id: Int) : PlaybackControlsRow.MultiAction(id)
