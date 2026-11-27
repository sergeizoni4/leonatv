package kg.abzsoft.leonatv

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Channel list editor (CRUD).
 *
 * All changes are made on a working copy; nothing is written until the user presses
 * "Save changes". Leaving with unsaved changes asks whether to save them.
 */
class ChannelEditorFragment : Fragment() {

    private lateinit var list: RecyclerView
    private lateinit var subtitle: TextView
    private lateinit var emptyView: TextView
    private lateinit var buttonAdd: TextView
    private lateinit var buttonSave: TextView

    private val channels = ArrayList<Movie>()
    private val adapter = EditorAdapter()
    private var dirty = false
    private var loading = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_channel_editor, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        list = view.findViewById(R.id.editor_list)
        subtitle = view.findViewById(R.id.editor_subtitle)
        emptyView = view.findViewById(R.id.editor_empty)
        buttonAdd = view.findViewById(R.id.button_add)
        buttonSave = view.findViewById(R.id.button_save_changes)

        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        buttonAdd.setOnClickListener { showEditDialog(null) }
        buttonSave.setOnClickListener { saveChanges() }

        applySystemBarInsets(view)
        loadChannels()
    }

    private fun loadChannels() {
        val context = requireContext()
        val saved = ChannelStore.load(context)
        if (saved != null) {
            showChannels(saved)
            return
        }

        // Nothing saved yet: start from the playlist address once.
        loading = true
        render()
        PlaylistLoader.load(AppSettings.getPlaylistUrl(context)) { result ->
            if (!isAdded || view == null) return@load
            loading = false
            when (result) {
                is PlaylistResult.Success -> {
                    showChannels(result.channels)
                    // The imported list is not saved yet: offer to save it.
                    dirty = result.channels.isNotEmpty()
                }

                is PlaylistResult.Error -> {
                    showChannels(emptyList())
                    Toast.makeText(
                        context,
                        getString(R.string.editor_import_failed, result.message),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            render()
        }
    }

    private fun showChannels(source: List<Movie>) {
        channels.clear()
        channels.addAll(source)
        dirty = false
        adapter.notifyDataSetChanged()
        render()
        list.post {
            if (!isAdded) return@post
            if (channels.isEmpty()) buttonAdd.requestFocus() else focusPosition(0)
        }
    }

    private fun render() {
        emptyView.isVisible = !loading && channels.isEmpty()
        buttonSave.isEnabled = dirty
        buttonSave.alpha = if (dirty) 1f else 0.55f

        val count = resources.getQuantityString(
            R.plurals.channels_count,
            channels.size,
            channels.size
        )
        subtitle.text = when {
            loading -> getString(R.string.channels_loading)
            dirty -> getString(R.string.editor_subtitle_dirty, count)
            else -> getString(R.string.editor_subtitle_saved, count)
        }
    }

    private fun markDirty() {
        dirty = true
        render()
    }

    private fun saveChanges() {
        if (!dirty) return
        val context = requireContext()
        val normalized = ChannelStore.normalize(channels)
        ChannelStore.save(context, normalized)
        channels.clear()
        channels.addAll(normalized)
        dirty = false
        render()
        Toast.makeText(context, R.string.editor_saved, Toast.LENGTH_SHORT).show()
    }

    /** Called by the host activity on Back. */
    fun leave() {
        if (!dirty) {
            activity?.finish()
            return
        }
        TvDialogs.confirm(
            context = requireContext(),
            title = getString(R.string.editor_unsaved_title),
            message = getString(R.string.editor_unsaved_message),
            confirmText = getString(R.string.editor_save),
            onConfirm = {
                saveChanges()
                activity?.finish()
            },
            secondaryText = getString(R.string.editor_discard),
            onSecondary = { activity?.finish() }
        )
    }

    // region Actions on a single channel

    private fun showActions(position: Int) {
        val channel = channels.getOrNull(position) ?: return
        val content = layoutInflater.inflate(R.layout.dialog_channel_actions, null)
        content.findViewById<TextView>(R.id.actions_title).text = channel.title.orEmpty()

        val dialog = TvDialogs.show(requireContext(), content, ACTIONS_WIDTH_FRACTION)
        fun bind(rowId: Int, iconRes: Int, titleRes: Int, enabled: Boolean, action: () -> Unit) {
            val row = content.findViewById<View>(rowId)
            row.findViewById<ImageView>(R.id.menu_icon).setImageResource(iconRes)
            row.findViewById<TextView>(R.id.menu_title).setText(titleRes)
            row.isVisible = enabled
            row.setOnClickListener {
                dialog.dismiss()
                list.post { if (isAdded) action() }
            }
        }

        bind(R.id.action_edit, R.drawable.ic_edit, R.string.editor_action_edit, true) {
            showEditDialog(position)
        }
        bind(R.id.action_move_up, R.drawable.ic_arrow_up, R.string.editor_action_up, position > 0) {
            move(position, position - 1)
        }
        bind(
            R.id.action_move_down,
            R.drawable.ic_arrow_down,
            R.string.editor_action_down,
            position < channels.lastIndex
        ) {
            move(position, position + 1)
        }
        bind(R.id.action_delete, R.drawable.ic_delete, R.string.editor_action_delete, true) {
            confirmDelete(position)
        }
        content.findViewById<View>(R.id.action_edit).requestFocus()
    }

    private fun move(from: Int, to: Int) {
        if (from !in channels.indices || to !in channels.indices) return
        val item = channels.removeAt(from)
        channels.add(to, item)
        adapter.notifyItemMoved(from, to)
        adapter.notifyItemRangeChanged(minOf(from, to), 2)
        markDirty()
        focusPosition(to)
    }

    private fun confirmDelete(position: Int) {
        val channel = channels.getOrNull(position) ?: return
        TvDialogs.confirm(
            context = requireContext(),
            title = getString(R.string.editor_delete_title),
            message = getString(R.string.editor_delete_message, channel.title.orEmpty()),
            confirmText = getString(R.string.editor_action_delete),
            destructive = true,
            onConfirm = {
                if (position !in channels.indices) return@confirm
                channels.removeAt(position)
                adapter.notifyItemRemoved(position)
                adapter.notifyItemRangeChanged(position, channels.size - position)
                markDirty()
                if (channels.isEmpty()) {
                    buttonAdd.requestFocus()
                } else {
                    focusPosition(position.coerceAtMost(channels.lastIndex))
                }
            }
        )
    }

    /** Creates a channel when [position] is null, otherwise edits the channel at [position]. */
    private fun showEditDialog(position: Int?) {
        val context = requireContext()
        val existing = position?.let { channels.getOrNull(it) }
        val content = layoutInflater.inflate(R.layout.dialog_channel_edit, null)
        val title = content.findViewById<EditText>(R.id.input_title)
        val url = content.findViewById<EditText>(R.id.input_url)
        val group = content.findViewById<EditText>(R.id.input_group)
        val logo = content.findViewById<EditText>(R.id.input_logo)
        val error = content.findViewById<TextView>(R.id.edit_error)

        content.findViewById<TextView>(R.id.edit_dialog_title).setText(
            if (existing == null) R.string.editor_new_channel else R.string.editor_edit_channel
        )
        title.setText(existing?.title.orEmpty())
        url.setText(existing?.videoUrl.orEmpty())
        group.setText(existing?.group.orEmpty())
        logo.setText(existing?.cardImageUrl.orEmpty())

        val dialog = TvDialogs.show(context, content, EDIT_WIDTH_FRACTION)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        fun apply() {
            val name = title.text.toString().trim()
            val address = url.text.toString().trim()
            val problem = when {
                name.isEmpty() -> R.string.editor_error_title
                address.isEmpty() -> R.string.editor_error_url
                !address.contains("://") -> R.string.editor_error_url_scheme
                else -> null
            }
            if (problem != null) {
                error.setText(problem)
                error.isVisible = true
                (if (name.isEmpty()) title else url).requestFocus()
                return
            }

            val groupName = group.text.toString().trim().ifEmpty { null }
            val channel = (existing ?: Movie()).copy(
                title = name,
                videoUrl = address,
                group = groupName,
                studio = groupName,
                cardImageUrl = logo.text.toString().trim().ifEmpty { null }
            )
            val target: Int
            if (position == null || existing == null) {
                channels.add(channel)
                target = channels.lastIndex
                adapter.notifyItemInserted(target)
            } else {
                channels[position] = channel
                target = position
                adapter.notifyItemChanged(position)
            }
            dialog.dismiss()
            markDirty()
            focusPosition(target)
        }

        content.findViewById<View>(R.id.button_edit_cancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.button_edit_apply).setOnClickListener { apply() }
        logo.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                apply()
                true
            } else {
                false
            }
        }
        title.requestFocus()
    }

    // endregion

    private fun focusPosition(position: Int) {
        list.scrollToPosition(position)
        list.post {
            if (!isAdded) return@post
            list.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus()
        }
    }

    private fun applySystemBarInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private inner class EditorAdapter : RecyclerView.Adapter<EditorAdapter.Holder>() {

        override fun getItemCount(): Int = channels.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(
                LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_channel_edit, parent, false)
            )

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.bind(channels[position], position)
        }

        inner class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val number: TextView = itemView.findViewById(R.id.edit_number)
            private val title: TextView = itemView.findViewById(R.id.edit_title)
            private val url: TextView = itemView.findViewById(R.id.edit_url)
            private val group: TextView = itemView.findViewById(R.id.edit_group)

            init {
                itemView.setOnClickListener {
                    val position = bindingAdapterPosition
                    if (position != RecyclerView.NO_POSITION) showActions(position)
                }
                itemView.setOnFocusChangeListener { view, hasFocus ->
                    view.animate()
                        .translationX(if (hasFocus) FOCUSED_SHIFT_DP * view.resources.displayMetrics.density else 0f)
                        .setDuration(FOCUS_ANIMATION_MS)
                        .start()
                }
            }

            fun bind(channel: Movie, position: Int) {
                number.text = (position + 1).toString()
                title.text = channel.title.orEmpty()
                url.text = channel.videoUrl.orEmpty()
                group.text = channel.group.orEmpty()
                group.isVisible = !channel.group.isNullOrBlank()
            }
        }
    }

    private companion object {
        const val FOCUSED_SHIFT_DP = 4f
        const val FOCUS_ANIMATION_MS = 140L
        const val ACTIONS_WIDTH_FRACTION = 0.42f
        const val EDIT_WIDTH_FRACTION = 0.62f
    }
}
