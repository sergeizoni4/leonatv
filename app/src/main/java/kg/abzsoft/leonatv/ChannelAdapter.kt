package kg.abzsoft.leonatv

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target

/**
 * Adapter for the channel tile grid: logo, name and focus highlight.
 */
class ChannelAdapter(
    private val onChannelClick: (Movie) -> Unit,
    private val onChannelLongClick: () -> Unit = {}
) : ListAdapter<Movie, ChannelAdapter.ChannelViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_channel, parent, false)
        return ChannelViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: ChannelViewHolder) {
        holder.release()
    }

    inner class ChannelViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val logo: ImageView = itemView.findViewById(R.id.channel_logo)
        private val initial: TextView = itemView.findViewById(R.id.channel_initial)
        private val name: TextView = itemView.findViewById(R.id.channel_name)

        init {
            itemView.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onChannelClick(getItem(position))
                }
            }
            itemView.setOnLongClickListener {
                onChannelLongClick()
                true
            }
            itemView.setOnFocusChangeListener { view, hasFocus ->
                val scale = if (hasFocus) FOCUSED_SCALE else 1f
                view.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(FOCUS_ANIMATION_MS)
                    .start()
                view.z = if (hasFocus) 1f else 0f
            }
        }

        fun bind(channel: Movie) {
            name.text = channel.title
            bindLogo(channel)
        }

        private fun bindLogo(channel: Movie) {
            val logoUrl = channel.cardImageUrl
            if (logoUrl.isNullOrBlank()) {
                Glide.with(logo).clear(logo)
                logo.setImageDrawable(null)
                showInitial(channel)
                return
            }

            initial.isVisible = false
            Glide.with(logo)
                .load(logoUrl)
                .fitCenter()
                .listener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean
                    ): Boolean {
                        showInitial(channel)
                        return false
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any?,
                        target: Target<Drawable>,
                        dataSource: DataSource,
                        isFirstResource: Boolean
                    ): Boolean {
                        initial.isVisible = false
                        return false
                    }
                })
                .into(logo)
        }

        private fun showInitial(channel: Movie) {
            initial.text = channel.title?.trim()?.take(1)?.uppercase().orEmpty()
            initial.isVisible = initial.text.isNotEmpty()
        }

        fun release() {
            Glide.with(logo).clear(logo)
            initial.isVisible = false
            itemView.animate().cancel()
            itemView.scaleX = 1f
            itemView.scaleY = 1f
            itemView.z = 0f
        }
    }

    private companion object {
        const val FOCUSED_SCALE = 1.05f
        const val FOCUS_ANIMATION_MS = 150L

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<Movie>() {
            override fun areItemsTheSame(oldItem: Movie, newItem: Movie): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Movie, newItem: Movie): Boolean =
                oldItem == newItem
        }
    }
}
