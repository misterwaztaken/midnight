package com.kaz.midnight

import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit

class SetupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_setup)

        val startButton = findViewById<Button>(R.id.btnGetStarted)

        startButton.setOnClickListener {
            getSharedPreferences("setup", MODE_PRIVATE)
                .edit {
                    putBoolean("done", true)
                }

            finish()
        }
    }
}
