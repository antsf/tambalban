package com.tambal_ban.core.ui

import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tambal_ban.R
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.databinding.ViewSearchOverlayBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The search field of Peta and Daftar. [onSearch] runs when the user sends the search from the keyboard. */
fun ViewSearchOverlayBinding.setup(activity: ComponentActivity, onTextChanged: (String) -> Unit, onSearch: (String) -> Unit, onFocused: () -> Unit = {}) {
    etSearch.doAfterTextChanged { text ->
        btnClearSearch.visibility = if (text.isNullOrEmpty()) View.INVISIBLE else View.VISIBLE
        onTextChanged(text?.toString().orEmpty())
    }
    btnClearSearch.setOnClickListener {
        etSearch.text.clear()
        etSearch.requestFocus()
    }
    etSearch.setOnFocusChangeListener { _, focused ->
        searchCard.strokeWidth = activity.dp(if (focused) 4 else 2)
        searchCard.strokeColor = activity.getColor(if (focused) R.color.accent else R.color.outline)
        if (focused) onFocused()
    }
    etSearch.setOnEditorActionListener { view, actionId, _ ->
        if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
        activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
        etSearch.clearFocus()
        val query = view.text.toString()
        AnalyticsHelper.logSearch(query)
        onSearch(query)
        true
    }
    animateHint(activity, etSearch)
}

/** Types example searches into the empty field, until it is used. */
private fun animateHint(activity: ComponentActivity, field: EditText) {
    val examples = activity.resources.getStringArray(R.array.search_examples)
    activity.lifecycleScope.launch {
        activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val motionOff = Settings.Global.getFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            val screenReader = activity.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled
            field.hint = activity.getString(R.string.search_hint)
            if (motionOff || screenReader) return@repeatOnLifecycle
            delay(1200)
            var next = 0
            while (true) {
                val example = examples[next++ % examples.size]
                for (length in (1..example.length) + (example.length - 1 downTo 0)) {
                    if (field.hasFocus() || field.text.isNotEmpty()) {
                        field.hint = activity.getString(R.string.search_hint)
                        while (field.hasFocus() || field.text.isNotEmpty()) delay(400)
                        break
                    }
                    field.hint = activity.getString(R.string.search_hint_example, example.take(length))
                    delay(if (length == example.length) 1600 else 80)
                }
            }
        }
    }
}
