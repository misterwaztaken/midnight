package com.kaz.midnight

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PinActivity : AppCompatActivity() {
    private var firstPin: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin)

        val isSetting = intent.getBooleanExtra("SETTING_PIN", false)
        val editPin = findViewById<EditText>(R.id.editPin)

        findViewById<Button>(R.id.btnCancel).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.btnOk).setOnClickListener {
            val typed = editPin.text.toString()

            if (isSetting) {
                val first = firstPin
                if (first == null) {
                    if (typed.length < 4) {
                        editPin.error = "Use at least 4 digits"
                    } else {
                        firstPin = typed
                        editPin.text.clear()
                        findViewById<TextView>(R.id.txtPinTitle).text = "Confirm your PIN"
                    }
                } else if (typed == first) {
                    Passcode.save(this, typed)
                    setResult(RESULT_OK)
                    finish()
                } else {
                    firstPin = null
                    editPin.error = "PINs didn't match, start again"
                    editPin.text.clear()
                    findViewById<TextView>(R.id.txtPinTitle).text = "Enter your PIN."
                }
            } else {
                if (Passcode.check(this, typed)) {
                    DreamLock.isUnlocked = true
                    setResult(RESULT_OK)
                    finish()
                } else {
                    editPin.error = "Wrong PIN"
                }
            }


        }


    }

}
