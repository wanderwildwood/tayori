package com.fsck.k9.view

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.text.Editable
import android.text.TextWatcher
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.widget.TextView

/**
 * Paste, where a press and hold in a text field selected nothing and Android raised no menu.
 *
 * Android offers Paste over an empty field, or over the gap after the words, from the menu that
 * belongs to its caret. Where that menu comes up, this stays out of the way. Where it does not,
 * the same floating bar is raised with the one item, so a link copied in another app can always
 * be put into a new message with a press and hold.
 *
 * The clipboard is only asked whether it holds anything. What it holds is read by the field's
 * own Paste, when that is pressed.
 */
class PasteOnHold private constructor(private val field: TextView) {
    private var held = false
    private var androidOffered = false
    private var shown: ActionMode? = null

    @SuppressLint("ClickableViewAccessibility") // watches touches only; never takes one
    private fun attach() {
        field.customInsertionActionModeCallback = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                androidOffered = true
                return true
            }
            override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
            override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = false
            override fun onDestroyActionMode(mode: ActionMode) = Unit
        }
        field.setOnLongClickListener {
            held = true
            androidOffered = false
            false
        }
        field.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> dismiss()
                MotionEvent.ACTION_UP -> if (held) {
                    held = false
                    // Posted, so Android's own menu, raised as the finger lifts, has come up first.
                    field.post { offer() }
                }
                MotionEvent.ACTION_CANCEL -> held = false
            }
            false
        }
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = dismiss()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        // Watched on the window, so the field keeps its own focus listener. The bar belongs to this
        // field's caret: once the caret is somewhere else, the bar goes.
        field.viewTreeObserver.addOnGlobalFocusChangeListener { _, now -> if (now !== field) dismiss() }
    }

    private fun offer() {
        val wanted = shouldOffer(
            editable = field.isEnabled && field.isAttachedToWindow && field.onCheckIsTextEditor(),
            selectionStart = field.selectionStart,
            selectionEnd = field.selectionEnd,
            hasClip = hasSomethingToPaste(),
            androidOffered = androidOffered,
        )
        if (!wanted) return
        if (!field.isFocused) field.requestFocus()

        shown = field.startActionMode(
            object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    menu.add(Menu.NONE, android.R.id.paste, 0, android.R.string.paste)
                    return true
                }
                override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    // Closed first: the pasted words change the text, which would close it a second time.
                    shown = null
                    mode.finish()
                    if (item.itemId == android.R.id.paste && field.isFocused) {
                        field.onTextContextMenuItem(android.R.id.paste)
                    }
                    return true
                }
                override fun onDestroyActionMode(mode: ActionMode) {
                    if (shown === mode) shown = null
                }
                override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                    outRect.set(caretRect())
                }
            },
            ActionMode.TYPE_FLOATING,
        )
    }

    private fun dismiss() {
        val mode = shown ?: return
        shown = null
        mode.finish()
    }

    /** The line the caret is on, in the field's own coordinates, so the bar sits by it. */
    private fun caretRect(): Rect {
        val layout = field.layout ?: return Rect(0, 0, field.width, field.height)
        val offset = field.selectionStart.coerceIn(0, field.text.length)
        val line = layout.getLineForOffset(offset)
        val x = (layout.getPrimaryHorizontal(offset).toInt() + field.totalPaddingLeft - field.scrollX)
            .coerceIn(0, field.width)
        val dy = field.totalPaddingTop - field.scrollY
        return Rect(x, layout.getLineTop(line) + dy, x, layout.getLineBottom(line) + dy)
    }

    private fun hasSomethingToPaste(): Boolean = runCatching {
        (field.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).hasPrimaryClip()
    }.getOrDefault(false)

    companion object {
        /** For a field that can be written in. One per field; it takes the field's hold and touch listeners. */
        @JvmStatic
        fun attach(field: TextView) {
            PasteOnHold(field).attach()
        }

        /**
         * Whether the Paste bar is raised after a hold: only in a field that can be written in,
         * with nothing selected (a selection has Android's own menu, Paste in it), something on
         * the clipboard, and no menu of Android's own already up.
         */
        internal fun shouldOffer(
            editable: Boolean,
            selectionStart: Int,
            selectionEnd: Int,
            hasClip: Boolean,
            androidOffered: Boolean,
        ): Boolean {
            return editable && hasClip && !androidOffered && selectionStart >= 0 && selectionStart == selectionEnd
        }
    }
}
