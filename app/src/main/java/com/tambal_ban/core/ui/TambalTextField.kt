package com.tambal_ban.core.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.Parcelable
import android.text.InputType
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.SparseArray
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.tambal_ban.R

class TambalTextField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val textInputLayout: TextInputLayout
    private val editText: TextInputEditText

    init {
        orientation = VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_tambal_text_field, this, true)
        textInputLayout = findViewById(R.id.textInputLayout)
        editText = findViewById(R.id.editText)

        context.obtainStyledAttributes(attrs, R.styleable.TambalTextField).apply {
            try {
                getString(R.styleable.TambalTextField_fieldLabel)?.let {
                    findViewById<TextView>(R.id.tvFieldLabel).apply { text = it; visibility = VISIBLE }
                }

                // Hint
                val hint = getString(R.styleable.TambalTextField_fieldHint) ?: getString(R.styleable.TambalTextField_android_hint)
                editText.hint = hint

                // Icon
                val iconRes = getResourceId(R.styleable.TambalTextField_fieldIcon, -1)
                if (iconRes != -1) {
                    textInputLayout.startIconDrawable = context.getDrawable(iconRes)
                }

                // Variant / InputType
                val variant = getInt(R.styleable.TambalTextField_fieldVariant, 0)
                setupVariant(variant)

                // Override manual inputType if provided
                val manualInputType = getInt(R.styleable.TambalTextField_android_inputType, -1)
                if (manualInputType != -1) {
                    editText.inputType = manualInputType
                }

                // imeOptions (e.g. actionSearch)
                val imeOptions = getInt(R.styleable.TambalTextField_android_imeOptions, -1)
                if (imeOptions != -1) {
                    editText.imeOptions = imeOptions
                }

            } finally {
                recycle()
            }
        }
    }

    private fun setupVariant(variant: Int) {
        when (variant) {
            1 -> { // Email
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            }
            2 -> { // Password
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                editText.typeface = Typeface.DEFAULT // password fields default to monospace
                textInputLayout.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
                textInputLayout.setEndIconDrawable(R.drawable.selector_password_toggle)
            }
            3 -> { // Phone
                editText.inputType = InputType.TYPE_CLASS_PHONE
            }
            else -> { // Text
                editText.inputType = InputType.TYPE_CLASS_TEXT
            }
        }
    }

    // Every field holds a child with the same id: left to the children, all fields would come back with the last one's text.
    override fun dispatchSaveInstanceState(container: SparseArray<Parcelable>) = dispatchFreezeSelfOnly(container)
    override fun dispatchRestoreInstanceState(container: SparseArray<Parcelable>) = dispatchThawSelfOnly(container)

    override fun onSaveInstanceState(): Parcelable =
        Bundle().apply { putParcelable("self", super.onSaveInstanceState()); putString("text", text) }

    override fun onRestoreInstanceState(state: Parcelable?) {
        val saved = state as Bundle
        @Suppress("DEPRECATION")
        super.onRestoreInstanceState(saved.getParcelable("self"))
        setText(saved.getString("text").orEmpty())
    }

    fun setText(text: String) {
        editText.setText(text)
    }

    fun setError(error: String?) {
        textInputLayout.error = error
    }

    fun addTextChangedListener(watcher: TextWatcher) {
        editText.addTextChangedListener(watcher)
    }

    fun setOnEditorActionListener(listener: android.widget.TextView.OnEditorActionListener) {
        editText.setOnEditorActionListener(listener)
    }

    val text: String get() = editText.text.toString()

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        editText.isEnabled = enabled
        textInputLayout.isEnabled = enabled
    }
}
