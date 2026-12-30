package com.kaz.midnight

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.textfield.TextInputLayout

class SettingsActivity : AppCompatActivity() {

    private fun performImport(uri: android.net.Uri) {
        val db = AppDatabase.getDatabase(this)

        Thread {
            try {
                val inputStream = contentResolver.openInputStream(uri)
                val jsonString = inputStream?.bufferedReader().use { it?.readText() } ?: ""
                val root = com.google.gson.JsonParser.parseString(jsonString.removePrefix("\uFEFF"))

                var importedCount = 0
                var duplicateCount = 0

                if (root.isJsonObject) {
                    // new format (ExportData with tags and cross-refs)
                    val obj = root.asJsonObject
                    require(
                        obj["dreams"]?.isJsonArray == true &&
                            obj["tags"]?.isJsonArray == true &&
                            obj["crossRefs"]?.isJsonArray == true
                    ) { "Missing backup fields" }
                    val backup = com.google.gson.Gson().fromJson(obj, ExportData::class.java)

                    db.runInTransaction {
                        // insert tags, mapping old ids to new ids
                        val tagsByName = db.dreamDao().getAllTags()
                            .associateByTo(mutableMapOf()) { it.name.trim().lowercase() }
                        val tagIdMap = mutableMapOf<Int, Int>()
                        backup.tags.forEach { tag ->
                            val name = tag.name.trim()
                            val key = name.lowercase()
                            if (key.isEmpty()) return@forEach
                            val existing = tagsByName[key]
                            if (existing != null) {
                                tagIdMap[tag.id] = existing.id
                            } else {
                                val color = normalizeTagColor(tag.colorHex) ?: Tag.DEFAULT_HEX
                                val newTag = Tag(name = name, colorHex = color)
                                val newId = db.dreamDao().insertTag(newTag).toInt()
                                tagsByName[key] = newTag.copy(id = newId)
                                tagIdMap[tag.id] = newId
                            }
                        }

                        // insert dreams, mapping old ids to new ids
                        val dreamIdMap = mutableMapOf<Int, Int>()
                        var dups = 0
                        backup.dreams.forEach { dream ->
                            val existing = db.dreamDao().findDuplicate(dream.content, dream.creationDate)
                            if (existing == null) {
                                val newId = db.dreamDao().insert(dream.copy(id = 0))
                                dreamIdMap[dream.id] = newId.toInt()
                            } else {
                                dreamIdMap[dream.id] = existing.id
                                dups++
                            }
                        }

                        // restore cross-refs using mapped ids
                        backup.crossRefs.forEach { ref ->
                            val newDreamId = dreamIdMap[ref.dreamId]
                            val newTagId = tagIdMap[ref.tagId]
                            if (newDreamId != null && newTagId != null) {
                                db.dreamDao().insertDreamTagCrossRef(
                                    DreamTagCrossRef(dreamId = newDreamId, tagId = newTagId)
                                )
                            }
                        }

                        importedCount = backup.dreams.size - dups
                        duplicateCount = dups
                    }
                } else if (root.isJsonArray) {
                    // old format (just a list of dreams, no tags)
                    val listType = object : com.google.gson.reflect.TypeToken<List<Dream>>() {}.type
                    val importedDreams: List<Dream> = com.google.gson.Gson().fromJson(root, listType)
                    requireNotNull(importedDreams) { "Empty backup" }

                    db.runInTransaction {
                        var dups = 0
                        importedDreams.forEach { dream ->
                            val existing = db.dreamDao().findDuplicate(dream.content, dream.creationDate)
                            if (existing == null) {
                                db.dreamDao().insert(dream.copy(id = 0))
                            } else {
                                dups++
                            }
                        }
                        importedCount = importedDreams.size - dups
                        duplicateCount = dups
                    }
                } else {
                    throw IllegalArgumentException("Unsupported backup format")
                }

                runOnUiThread {
                    val dreamsText = resources.getQuantityString(R.plurals.imported_dreams_count, importedCount, importedCount)
                    val duplicatesText = resources.getQuantityString(R.plurals.duplicates_skipped_count, duplicateCount, duplicateCount)
                    Toast.makeText(this, getString(R.string.import_result_format, dreamsText, duplicatesText), Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    Toast.makeText(this, R.string.import_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { performImport(it) }
    }

    private var pendingMode = LockMode.OFF

    private val setPinLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            DreamLock.saveMode(this, pendingMode)
        }
    }

    private val checkPinLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            DreamLock.saveMode(this, pendingMode)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // load theme before anything else
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        val savedTheme = prefs.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES)
        AppCompatDelegate.setDefaultNightMode(savedTheme)

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // toolbar setup
        val toolbar = findViewById<Toolbar>(R.id.settingsToolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        // buttons
        val btnImport = findViewById<Button>(R.id.btnImportDreams)
        btnImport.setOnClickListener {
            importLauncher.launch(arrayOf("application/json", "text/json", "text/plain", "application/octet-stream"))
        }

        val btnExport = findViewById<Button>(R.id.btnExportData)
        btnExport.setOnClickListener {
            startActivity(Intent(this, ExportActivity::class.java))
        }

        val btnLockMode = findViewById<Button>(R.id.btnLockMode) // NOTE: will probably change later
        btnLockMode.setOnClickListener {
            showLockModeDialog()
        }

        val btnAbout = findViewById<Button>(R.id.btnAbout)
        btnAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        // theme picker (custom adapter that doesnt filter anything)
        val themeSelector = findViewById<AutoCompleteTextView>(R.id.themeSelector)
        val themes = arrayOf(
            getString(R.string.theme_light),
            getString(R.string.theme_dark),
            getString(R.string.theme_system_default)
        )

        // custom adapter so the dropdown doesn't filter out options
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_dropdown_item_1line, themes) {
            override fun getFilter(): Filter {
                return object : Filter() {
                    override fun performFiltering(constraint: CharSequence?): FilterResults {
                        val results = FilterResults()
                        results.values = themes
                        results.count = themes.size
                        return results
                    }
                    override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                        notifyDataSetChanged()
                    }
                }
            }
        }

        themeSelector.setAdapter(adapter)

        // set the current theme from prefs
        val currentMode = prefs.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES)
        val initialText = when(currentMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> getString(R.string.theme_light)
            AppCompatDelegate.MODE_NIGHT_YES -> getString(R.string.theme_dark)
            else -> getString(R.string.theme_system_default)
        }
        themeSelector.setText(initialText, false)

        // open dropdown on click
        themeSelector.setOnClickListener {
            themeSelector.showDropDown()
        }

        themeSelector.setOnItemClickListener { _, _, position, _ ->
            val selectedTheme = themes[position]
            val mode = when (position) {
                0 -> AppCompatDelegate.MODE_NIGHT_NO
                1 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }

            prefs.edit().putInt("theme_mode", mode).apply()
            AppCompatDelegate.setDefaultNightMode(mode)

            // post so the ui is ready before we reset the text
            themeSelector.post {
                themeSelector.setText(selectedTheme, false)
            }
        }

        // language stuffs
        val languages = listOf(
            "English" to "en",
            "Français" to "fr",
            "Español" to "es"
        )
        val languageBox = findViewById<AutoCompleteTextView>(R.id.languageSelector)
        languageBox.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, languages.map { it.first })
        )

        val currentCode = resources.configuration.locales[0].language
        val currentLanguage = languages.find { currentCode.startsWith(it.second) } ?: languages[0]
        languageBox.setText(currentLanguage.first, false)

        languageBox.setOnClickListener {
            languageBox.showDropDown()
        }

        languageBox.setOnItemClickListener { _, _, position, _ ->
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(languages[position].second)
            )
        }

    }



    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.settings_menu, menu)
        val searchItem = menu?.findItem(R.id.action_search)
        val searchView = searchItem?.actionView as SearchView
        searchView.queryHint = getString(R.string.search_settings_hint)

        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                filterSettings(newText ?: "")
                return true
            }
        })
        return true
    }

    private fun filterSettings(query: String) {
        val q = query.lowercase()

        val btnImport = findViewById<Button>(R.id.btnImportDreams)
        val btnExport = findViewById<Button>(R.id.btnExportData)
        val btnAbout = findViewById<Button>(R.id.btnAbout)
        val themeLayout = findViewById<TextInputLayout>(R.id.themeInputLayout)
        val dataHeader = findViewById<View>(R.id.headerData)
        val appearanceHeader = findViewById<View>(R.id.headerAppearance)
        val btnLockMode = findViewById<Button>(R.id.btnLockMode)

        val showData = q.isEmpty() || getString(R.string.settings_search_keywords_data).lowercase().contains(q)
        val showAppearance = q.isEmpty() || getString(R.string.settings_search_keywords_appearance).lowercase().contains(q)
        val showAbout = q.isEmpty() || getString(R.string.settings_search_keywords_about).lowercase().contains(q)

        dataHeader.visibility = if (showData) View.VISIBLE else View.GONE
        btnImport.visibility = if (showData) View.VISIBLE else View.GONE
        btnExport.visibility = if (showData) View.VISIBLE else View.GONE
        btnLockMode.visibility = if (showData) View.VISIBLE else View.GONE
        appearanceHeader.visibility = if (showAppearance) View.VISIBLE else View.GONE
        themeLayout.visibility = if (showAppearance) View.VISIBLE else View.GONE

        findViewById<TextInputLayout>(R.id.languageInputLayout).visibility =
            if (showAppearance) View.VISIBLE else View.GONE

        btnAbout.visibility = if (showAbout) View.VISIBLE else View.GONE
    }

    private fun showLockModeDialog() {
        val modes = LockMode.values()
        val labels = arrayOf("Off", "Select", "Full")
        val current = DreamLock.loadMode(this)

        AlertDialog.Builder(this)
            .setTitle("Dream lock")
            .setSingleChoiceItems(labels, current.ordinal) { dialog, which ->
                val picked = modes[which]

                val currentMode = DreamLock.loadMode(this)

                if (picked == currentMode) {
                    // nothing changed, do nothing
                } else if (currentMode == LockMode.OFF) {
                    pendingMode = picked
                    val intent = Intent(this, PinActivity::class.java).putExtra("SETTING_PIN", true)
                    setPinLauncher.launch(intent)
                } else {
                    pendingMode = picked
                    val intent = Intent(this, PinActivity::class.java).putExtra("SETTING_PIN", false)
                    checkPinLauncher.launch(intent)
                }
                dialog.dismiss()
            }
            .show()
    }
}
