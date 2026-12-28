package com.kaz.midnight

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat

class SetupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        // language stuffs
        val languages = listOf(
            "English" to "en",
            "Français" to "fr",
            "Español" to "es"
        )
        val languageBox = findViewById<AutoCompleteTextView>(R.id.dropdownLanguage)
        languageBox.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, languages.map { it.first })
        )

        val currentCode = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val currentLanguage = languages.find { currentCode.startsWith(it.second) } ?: languages[0]
        languageBox.setText(currentLanguage.first, false)

        languageBox.setOnItemClickListener { _, _, position, _ ->
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(languages[position].second)
            )
        }

        // theme stuffs
        val themes = listOf(
            getString(R.string.theme_light) to AppCompatDelegate.MODE_NIGHT_NO,
            getString(R.string.theme_dark) to AppCompatDelegate.MODE_NIGHT_YES,
            getString(R.string.theme_system_default) to AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        )
        val themeBox = findViewById<AutoCompleteTextView>(R.id.dropdownTheme)
        themeBox.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, themes.map { it.first })
        )

        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        val currentMode = prefs.getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES)
        val currentTheme = themes.find { it.second == currentMode } ?: themes[1]
        themeBox.setText(currentTheme.first, false)

        themeBox.setOnItemClickListener { _, _, position, _ ->
            val mode = themes[position].second
            prefs.edit { putInt("theme_mode", mode) }
            AppCompatDelegate.setDefaultNightMode(mode)
        }

        // le start button
        findViewById<Button>(R.id.btnGetStarted).setOnClickListener {
            getSharedPreferences("setup", MODE_PRIVATE)
                .edit { putBoolean("done", true) }
            finish()
        }
    }
}
