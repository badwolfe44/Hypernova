package com.supernova.launcher.ui

import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.doAfterTextChanged
import com.supernova.launcher.R
import com.supernova.launcher.databinding.SheetNoteBinding
import com.supernova.launcher.feed.CardCheckItem
import com.supernova.launcher.feed.CardNote
import com.supernova.launcher.feed.CardNotes

// A notes card's note in a small sheet: the note itself, then the
// checklist, each item a tick box, its text and an x, and Add item. There
// is no Save: a moment after the typing stops, and again as the sheet
// closes (Done, Back, a drag, Home), what changed is handed to onSave,
// which writes it off the main thread (LauncherViewModel.upsertFeedCard).
// Used by the card itself (a tap on it, Edit note in its menu) and by the
// card editor, which keeps it for its own Save (savesAsYouType false):
// there the line under the title says the card's Save keeps it, as nothing
// is written until then.
object NoteSheet {

    fun show(
        activity: AppCompatActivity,
        title: String,
        note: CardNote,
        savesAsYouType: Boolean = true,
        onSave: (CardNote) -> Unit
    ) {
        val binding = SheetNoteBinding.inflate(LayoutInflater.from(activity))
        val dialog = Sheets.open(activity)
        dialog.setContentView(binding.root)
        binding.noteTitle.text = title
        if (!savesAsYouType) binding.noteSavedHint.setText(R.string.card_note_editor_hint)

        val items = CardNotes.shownItems(note).map { it.value }.toMutableList()
        var lastSaved = note
        val handler = Handler(Looper.getMainLooper())
        fun current() = CardNote(binding.noteText.text?.toString().orEmpty(), items.toList())

        lateinit var saveTask: Runnable
        fun saveNow() {
            handler.removeCallbacks(saveTask)
            val next = CardNotes.toSave(lastSaved, current()) ?: return
            lastSaved = next
            onSave(next)
        }
        saveTask = Runnable { saveNow() }
        // Debounced: one save once the typing pauses, not one per letter.
        fun changed() {
            handler.removeCallbacks(saveTask)
            handler.postDelayed(saveTask, SAVE_DELAY_MS)
        }

        binding.noteText.filters = arrayOf(InputFilter.LengthFilter(CardNotes.MAX_TEXT))
        binding.noteText.setText(note.text)
        binding.noteText.doAfterTextChanged { changed() }

        lateinit var refresh: (Int?) -> Unit
        fun addItem() {
            if (items.size >= CardNotes.MAX_ITEMS) {
                android.widget.Toast.makeText(activity, R.string.card_note_full, android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            // Blank until typed in: a save leaves it out.
            items.add(CardCheckItem())
            refresh(items.lastIndex)
        }
        refresh = { focus ->
            val list = binding.noteItems
            list.removeAllViews()
            items.forEachIndexed { index, item ->
                val field = EditText(activity).apply {
                    filters = arrayOf(InputFilter.LengthFilter(CardNotes.MAX_ITEM_TEXT))
                    setText(item.text)
                    hint = activity.getString(R.string.card_note_item_hint)
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    setSingleLine()
                    imeOptions = EditorInfo.IME_ACTION_NEXT
                    background = null
                    textSize = ITEM_SP
                    setTextColor(activity.getColor(R.color.textPrimary))
                    strike(this, item.done)
                    // Next on the last item starts another below it.
                    setOnEditorActionListener { _, action, _ ->
                        if (action == EditorInfo.IME_ACTION_NEXT && index == items.lastIndex) {
                            addItem()
                            true
                        } else {
                            false
                        }
                    }
                }
                val box = CheckBox(activity).apply {
                    isChecked = item.done
                    setOnCheckedChangeListener { _, checked ->
                        items[index] = items[index].copy(done = checked)
                        strike(field, checked)
                        binding.noteClearTicked.visibility = clearVisibility(items)
                        changed()
                    }
                }
                val remove = TextView(activity).apply {
                    text = "×"
                    gravity = Gravity.CENTER
                    textSize = REMOVE_SP
                    setTextColor(activity.getColor(R.color.textSecondary))
                    background = AppCompatResources.getDrawable(activity, R.drawable.ripple_icon)
                    setOnClickListener {
                        items.removeAt(index)
                        refresh(null)
                        changed()
                    }
                }
                // TalkBack names the box and the x by the item, kept up as
                // it is typed ("To-do" while it is blank).
                fun describe(text: String) {
                    val label = text.trim().ifEmpty { activity.getString(R.string.card_note_item_hint) }
                    box.contentDescription = label
                    remove.contentDescription = activity.getString(R.string.card_item_remove, label)
                }
                describe(item.text)
                field.doAfterTextChanged {
                    val text = it?.toString().orEmpty()
                    items[index] = items[index].copy(text = text)
                    describe(text)
                    changed()
                }
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = activity.dp(ROW_MIN_DP)
                    addView(box)
                    addView(field, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(remove, LinearLayout.LayoutParams(activity.dp(REMOVE_DP), activity.dp(ROW_MIN_DP)))
                }
                list.addView(row)
            }
            binding.noteAddItem.isEnabled = items.size < CardNotes.MAX_ITEMS
            binding.noteClearTicked.visibility = clearVisibility(items)
            focus?.let { at ->
                ((list.getChildAt(at) as? LinearLayout)?.getChildAt(1) as? EditText)?.let(::focusAndType)
            }
        }
        binding.noteAddItem.setOnClickListener { addItem() }
        binding.noteClearTicked.setOnClickListener {
            items.removeAll { it.done }
            refresh(null)
            changed()
        }
        binding.noteDone.setOnClickListener { dialog.dismiss() }
        // However it closes, the last change is written then.
        dialog.setOnDismissListener { saveNow() }
        refresh(null)
        // A note with nothing on it yet opens ready to type.
        if (CardNotes.isBlank(note)) {
            dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            focusAndType(binding.noteText)
        }
        dialog.show()
    }

    private fun clearVisibility(items: List<CardCheckItem>): Int =
        if (items.any { it.done }) View.VISIBLE else View.GONE

    // A ticked item reads as done: struck through and dimmed.
    private fun strike(field: EditText, done: Boolean) {
        field.paintFlags = if (done) {
            field.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            field.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        field.alpha = if (done) DONE_ALPHA else 1f
    }

    private fun focusAndType(field: EditText) {
        field.requestFocus()
        field.post {
            field.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // How long the typing has to pause before a save.
    private const val SAVE_DELAY_MS = 600L
    private const val ROW_MIN_DP = 48
    private const val REMOVE_DP = 40
    private const val ITEM_SP = 16f
    private const val REMOVE_SP = 18f
    private const val DONE_ALPHA = 0.6f
}
