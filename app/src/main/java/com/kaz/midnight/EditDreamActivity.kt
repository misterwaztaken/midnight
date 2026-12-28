package com.kaz.midnight

import android.os.Bundle
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.*

class EditDreamActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private var dreamId: Int = -1
    private var currentDream: Dream? = null
    private var originalContent: String = "" // track if user changed anything
    private var originalFavorite: Boolean = false
    private var originalTags: Set<String> = emptySet()
    private var isSaving = false

    private fun parseTagNames(raw: String): List<String> =
        raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_dream)

        db = AppDatabase.getDatabase(this)
        dreamId = intent.getIntExtra("DREAM_ID", -1)

        val header = findViewById<TextView>(R.id.txtEditHeader)

        val input = findViewById<EditText>(R.id.editDreamContent)
        val tagInput = findViewById<MultiAutoCompleteTextView>(R.id.tagAutoComplete)
        val updateBtn = findViewById<Button>(R.id.btnUpdateDream)
        val checkFavorite = findViewById<CheckBox>(R.id.checkFavorite)
        val btnInfo = findViewById<ImageButton>(R.id.btnDreamInfo)
        val btnDelete = findViewById<ImageButton>(R.id.btnDeleteDream)

        // tag autocomplete setup
        Thread {
            val tagNames = db.dreamDao().getAllTags().map { it.name }
            runOnUiThread {
                val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, tagNames)
                tagInput.setAdapter(adapter)
                tagInput.setTokenizer(MultiAutoCompleteTextView.CommaTokenizer())
            }
        }.start()

        // load dream data if we're editing an existing one
        if (dreamId != -1) {
            header.text = getString(R.string.header_edit_dream)
            Thread {
                currentDream = db.dreamDao().getById(dreamId)
                val tagsForDream = db.dreamDao().getTagsForDream(dreamId)

                runOnUiThread {
                    currentDream?.let {
                        originalContent = it.content // save original for comparison
                        originalFavorite = it.isFavorite
                        input.setText(it.content)
                        checkFavorite.isChecked = it.isFavorite
                    }
                    originalTags = tagsForDream.map { it.name }.toSet()
                    val existingTagsString = tagsForDream.joinToString(", ") { it.name }
                    if (existingTagsString.isNotEmpty()) {
                        tagInput.setText("$existingTagsString, ")
                    }
                }
            }.start()
        }

        // warn user if they try to leave with unsaved changes
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val currentContent = input.text.toString().trim()
                val currentTags = parseTagNames(tagInput.text?.toString() ?: "").toSet()
                val currentFavorite = checkFavorite.isChecked

                // nothing changed or new empty dream, just close
                if (currentContent == originalContent.trim() &&
                    currentFavorite == originalFavorite &&
                    currentTags == originalTags
                ) {
                    finish()
                } else {
                    AlertDialog.Builder(this@EditDreamActivity)
                        .setTitle(R.string.unsaved_changes_title)
                        .setMessage(R.string.unsaved_changes_message)
                        .setPositiveButton(getString(R.string.save)) { _, _ -> updateBtn.performClick() }
                        .setNegativeButton(getString(R.string.discard)) { _, _ -> finish() }
                        .setNeutralButton(getString(R.string.cancel), null)
                        .show()
                }
            }
        })

        // dream info button
        btnInfo.setOnClickListener {
            if (dreamId == -1) {
                Toast.makeText(this, R.string.new_entry_no_history, Toast.LENGTH_SHORT).show()
            } else {
                showDreamInfoDialog()
            }
        }

        // delete dream button
        btnDelete.setOnClickListener {
            if (dreamId != -1) {
                confirmDelete()
            }
        }

        // save/update dream
        updateBtn.setOnClickListener {
            if (isSaving) return@setOnClickListener

            val content = input.text.toString().trim()
            if (content.isEmpty()) {
                Toast.makeText(this, R.string.content_cannot_be_empty, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            isSaving = true
            updateBtn.isEnabled = false

            val isCurrentlyFavorite = checkFavorite.isChecked
            val rawTags = tagInput.text?.toString() ?: ""
            val enteredTagNames = parseTagNames(rawTags)
            val editingExisting = dreamId != -1
            val existingDream = currentDream

            Thread {
                val formatter = SimpleDateFormat("MMM dd, yyyy | hh:mm a", Locale.getDefault())
                val now = formatter.format(Date())

                // match these to dream.kt: id, content, creationDate, lastModified, isFavorite
                val targetDreamId: Int
                if (!editingExisting) {
                    val newDream = Dream(
                        content = content,
                        creationDate = now,
                        lastModified = now,
                        isFavorite = isCurrentlyFavorite
                    )
                    targetDreamId = db.dreamDao().insert(newDream).toInt()
                    dreamId = targetDreamId
                } else {
                    targetDreamId = dreamId
                    val updatedDream = Dream(
                        id = targetDreamId,
                        content = content,
                        creationDate = existingDream?.creationDate ?: now,
                        lastModified = now,
                        isFavorite = isCurrentlyFavorite
                    )
                    db.dreamDao().update(updatedDream)
                    // remove old tag links first
                    db.dreamDao().deleteTagsForDream(targetDreamId)
                }

                // save the tags
                enteredTagNames.forEach { name ->
                    var tagObj = db.dreamDao().getTagByName(name)
                    if (tagObj == null) {
                        val newTagId = db.dreamDao().insertTag(Tag(name = name, colorHex = Tag.AUTO_HEX)).toInt()
                        tagObj = Tag(id = newTagId, name = name, colorHex = Tag.AUTO_HEX)
                    }
                    db.dreamDao().insertDreamTagCrossRef(DreamTagCrossRef(targetDreamId, tagObj.id))
                }

                runOnUiThread {
                    originalContent = content
                    originalFavorite = isCurrentlyFavorite
                    originalTags = enteredTagNames.toSet()
                    finish()
                }
            }.start()
        }
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_dream_title)
            .setMessage(R.string.delete_dream_message)
            .setPositiveButton(R.string.delete) { _, _ ->
                Thread {
                    db.runInTransaction {
                        db.dreamDao().deleteTagsForDream(dreamId)
                        db.dreamDao().deleteById(dreamId)
                    }
                    runOnUiThread { finish() }
                }.start()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDreamInfoDialog() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_dream_info, null)

        val txtCreated = view.findViewById<TextView>(R.id.textCreated)
        val txtModified = view.findViewById<TextView>(R.id.textModified)
        val txtStats = view.findViewById<TextView>(R.id.textStats) // make sure this id exists in the xml

        // grab current text from the input
        val dreamInput = findViewById<EditText>(R.id.editDreamContent)
        val currentText = dreamInput.text.toString().trim()

        // count words and chars
        val charCount = currentText.length
        // split by whitespace but dont count empty strings as words
        val wordCount = if (currentText.isEmpty()) 0 else currentText.split("\\s+".toRegex()).size

        // fill in the dialog text
        txtCreated.text = currentDream?.creationDate ?: getString(R.string.not_saved_yet)
        txtModified.text = currentDream?.lastModified ?: getString(R.string.no_modifications)

        // show the stats
        val wordsText = resources.getQuantityString(R.plurals.word_count, wordCount, wordCount)
        val charsText = resources.getQuantityString(R.plurals.character_count, charCount, charCount)
        txtStats?.text = getString(R.string.dream_stats_format, wordsText, charsText)

        dialog.setContentView(view)
        dialog.show()
    }

}
