package kg.abzsoft.leonatv

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import kotlin.math.roundToInt

/**
 * Card dialogs in the app style (Monst palette, rounded-xl cards and buttons).
 */
object TvDialogs {

    /** Shows [content] as a floating card that takes [widthFraction] of the screen width. */
    fun show(context: Context, content: View, widthFraction: Float = 0.52f): Dialog {
        val dialog = Dialog(context, R.style.Theme_Leonatv_Dialog)
        dialog.setContentView(content)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * widthFraction).roundToInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.65f)
        }
        return dialog
    }

    /**
     * Confirmation card with a primary and an optional secondary action.
     * Focus starts on the cancel button so a stray OK press never confirms.
     */
    fun confirm(
        context: Context,
        title: CharSequence,
        message: CharSequence,
        confirmText: CharSequence,
        onConfirm: () -> Unit,
        secondaryText: CharSequence? = null,
        onSecondary: (() -> Unit)? = null,
        destructive: Boolean = false,
        onDismiss: (() -> Unit)? = null
    ): Dialog {
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_confirm, null)
        content.findViewById<TextView>(R.id.confirm_title).text = title
        content.findViewById<TextView>(R.id.confirm_message).text = message

        val confirm = content.findViewById<TextView>(R.id.button_confirm)
        val secondary = content.findViewById<TextView>(R.id.button_secondary)
        val cancel = content.findViewById<TextView>(R.id.button_cancel)
        confirm.text = confirmText
        if (destructive) confirm.setBackgroundResource(R.drawable.bg_danger_button)
        secondary.isVisible = secondaryText != null
        secondary.text = secondaryText

        val dialog = show(context, content)
        confirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        secondary.setOnClickListener {
            dialog.dismiss()
            onSecondary?.invoke()
        }
        cancel.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { onDismiss?.invoke() }
        cancel.requestFocus()
        return dialog
    }
}
