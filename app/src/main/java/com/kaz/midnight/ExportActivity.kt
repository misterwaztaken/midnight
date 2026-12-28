package com.kaz.midnight

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.google.gson.Gson
import java.io.BufferedWriter
import java.io.IOException
import java.io.OutputStreamWriter

class ExportActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var formatHint: TextView
    private var selectedFormat = "JSON"

    // file picker to save export
    private val createFileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri -> saveFileToUri(uri, selectedFormat) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_export)

        db = AppDatabase.getDatabase(this)

        if (savedInstanceState != null) {
            selectedFormat = savedInstanceState.getString(KEY_SELECTED_FORMAT, "JSON") ?: "JSON"
        }

        val toolbar = findViewById<Toolbar>(R.id.exportToolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        formatHint = findViewById(R.id.txtFormatHint)
        val formatSelector = findViewById<AutoCompleteTextView>(R.id.exportFormatSelector)
        val btnConfirm = findViewById<Button>(R.id.btnConfirmExport)

        // format dropdown
        val formats = arrayOf(
            getString(R.string.format_json),
            getString(R.string.format_plain_text)
        )
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, formats)
        formatSelector.setAdapter(adapter)

        fun updateFormatHint() {
            formatHint.text = when (selectedFormat) {
                "JSON" -> getString(R.string.export_json_hint)
                else -> getString(R.string.export_txt_hint)
            }
        }

        formatSelector.setText(
            if (selectedFormat == "JSON") getString(R.string.format_json) else getString(R.string.format_plain_text),
            false
        )
        updateFormatHint()

        formatSelector.setOnItemClickListener { _, _, position, _ ->
            selectedFormat = if (position == 0) "JSON" else "TXT"
            updateFormatHint()
        }

        btnConfirm.setOnClickListener {
            // open file picker
            val fileName = if (selectedFormat == "JSON") "midnight_backup.json" else "my_dreams.txt"
            val mimeType = if (selectedFormat == "JSON") "application/json" else "text/plain"

            // open system folder picker
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimeType
                putExtra(Intent.EXTRA_TITLE, fileName)
            }
            createFileLauncher.launch(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SELECTED_FORMAT, selectedFormat)
    }

    // write the data to the picked file
    private fun saveFileToUri(uri: Uri, format: String) {
        Thread {
            val dreams = db.dreamDao().getAllSync()
            val tags = db.dreamDao().getAllTags()
            val crossRefs = db.dreamDao().getAllCrossRefs()

            val content = if (format == "JSON") {
                Gson().toJson(ExportData(dreams, tags, crossRefs))
            } else {
                buildString {
                    dreams.forEach {
                        append("DATE: ${it.creationDate}\nCONTENT: ${it.content}\n\n---\n\n")
                    }
                }
            }

            try {
                val outputStream = contentResolver.openOutputStream(uri)
                    ?: throw IOException(getString(R.string.export_open_failed))
                outputStream.use { stream ->
                    BufferedWriter(OutputStreamWriter(stream)).use { writer ->
                        writer.write(content)
                    }
                }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, R.string.export_successful, Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, getString(R.string.export_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    companion object {
        private const val KEY_SELECTED_FORMAT = "selected_format"
    }
}
