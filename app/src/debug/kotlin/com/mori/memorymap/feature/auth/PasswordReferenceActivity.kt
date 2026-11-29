package com.mori.memorymap.feature.auth

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout

/**
 * Debug-only platform reference for the UI02-FIX accessibility investigation: a plain View EditText password field, so
 * TalkBack's handling of a View password (which honours the system "speak passwords" setting) can be compared with the
 * Compose field on the same device. Not part of the product.
 */
class PasswordReferenceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            contentDescription = "Tham chiếu"
        }
        setContentView(LinearLayout(this).apply {
            setPadding(48, 240, 48, 48)
            addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }
}
