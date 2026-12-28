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
    private var isLoaded = false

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

        fun setEditingEnabled(enabled: Boolean) {
            input.isEnabled = enabled
            tagInput.isEnabled = enabled
            checkFavorite.isEnabled = enabled
            updateBtn.isEnabled = enabled
            btnInfo.isEnabled = enabled
            btnDelete.isEnabled = enabled
        }

        if (savedInstanceState != null) {
            originalContent = savedInstanceState.getString(KEY_ORIGINAL_CONTENT, "")
            originalFavorite = savedInstanceState.getBoolean(KEY_ORIGINAL_FAVORITE, false)
            originalTags = savedInstanceState.getStringArrayList(KEY_ORIGINAL_TAGS)?.toSet() ?: emptySet()
            isLoaded = savedInstanceState.getBoolean(KEY_LOADED, false)
            val creationDate = savedInstanceState.getString(KEY_CREATION_DATE)
            val lastModified = savedInstanceState.getString(KEY_LAST_MODIFIED)
            if (dreamId != -1 && creationDate != null && lastModified != null) {
                currentDream = Dream(
                    id = dreamId,
                    content = originalContent,
                    creationDate = creationDate,
                    lastModified = lastModified,
                    isFavorite = savedInstanceState.getBoolean(KEY_CURRENT_FAVORITE, false)
                )
            }
        }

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
            if (!isLoaded) {
                setEditingEnabled(false)
                Thread {
                    val loadedDream = db.dreamDao().getById(dreamId)
                    val tagsForDream = db.dreamDao().getTagsForDream(dreamId)

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (loadedDream == null) {
                            finish()
                            return@runOnUiThread
                        }
                        currentDream = loadedDream
                        originalContent = loadedDream.content // save original for comparison
                        originalFavorite = loadedDream.isFavorite
                        originalTags = tagsForDream.map { it.name }.toSet()
                        input.setText(loadedDream.content)
                        checkFavorite.isChecked = loadedDream.isFavorite
                        val existingTagsString = tagsForDream.joinToString(", ") { it.name }
                        if (existingTagsString.isNotEmpty()) {
                            tagInput.setText("$existingTagsString, ")
                        }
                        isLoaded = true
                        setEditingEnabled(true)
                    }
                }.start()
            }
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
            if (dreamId != -1 && !isLoaded) return@setOnClickListener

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
            val editingDreamId = dreamId
            val existingDream = currentDream

            Thread {
                val formatter = SimpleDateFormat("MMM dd, yyyy | hh:mm a", Locale.getDefault())
                val now = formatter.format(Date())

                var targetDreamId = editingDreamId
                db.runInTransaction {
                    // match these to dream.kt: id, content, creationDate, lastModified, isFavorite
                    if (!editingExisting) {
                        val newDream = Dream(
                            content = content,
                            creationDate = now,
                            lastModified = now,
                            isFavorite = isCurrentlyFavorite
                        )
                        targetDreamId = db.dreamDao().insert(newDream).toInt()
                    } else {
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

                    // save the tags (match existing names case-insensitively)
                    val tagsByName = db.dreamDao().getAllTags()
                        .associateByTo(mutableMapOf()) { it.name.trim().lowercase() }
                    enteredTagNames.forEach { name ->
                        val key = name.trim().lowercase()
                        var tagObj = tagsByName[key]
                        if (tagObj == null) {
                            val newTagId = db.dreamDao().insertTag(Tag(name = name, colorHex = Tag.AUTO_HEX)).toInt()
                            tagObj = Tag(id = newTagId, name = name, colorHex = Tag.AUTO_HEX)
                            tagsByName[key] = tagObj
                        }
                        db.dreamDao().insertDreamTagCrossRef(DreamTagCrossRef(targetDreamId, tagObj.id))
                    }
                }
                dreamId = targetDreamId

                runOnUiThread {
                    originalContent = content
                    originalFavorite = isCurrentlyFavorite
                    originalTags = enteredTagNames.toSet()
                    finish()
                }
            }.start()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_ORIGINAL_CONTENT, originalContent)
        outState.putBoolean(KEY_ORIGINAL_FAVORITE, originalFavorite)
        outState.putStringArrayList(KEY_ORIGINAL_TAGS, ArrayList(originalTags))
        outState.putBoolean(KEY_LOADED, isLoaded)
        currentDream?.let {
            outState.putString(KEY_CREATION_DATE, it.creationDate)
            outState.putString(KEY_LAST_MODIFIED, it.lastModified)
            outState.putBoolean(KEY_CURRENT_FAVORITE, it.isFavorite)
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

    companion object {
        private const val KEY_ORIGINAL_CONTENT = "original_content"
        private const val KEY_ORIGINAL_FAVORITE = "original_favorite"
        private const val KEY_ORIGINAL_TAGS = "original_tags"
        private const val KEY_LOADED = "loaded"
        private const val KEY_CREATION_DATE = "creation_date"
        private const val KEY_LAST_MODIFIED = "last_modified"
        private const val KEY_CURRENT_FAVORITE = "current_favorite"
    }

}
