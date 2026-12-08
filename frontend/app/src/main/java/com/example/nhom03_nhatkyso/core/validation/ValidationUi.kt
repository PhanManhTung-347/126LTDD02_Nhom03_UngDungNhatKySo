package com.example.nhom03_nhatkyso.core.validation

import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputLayout

object ValidationUi {
    fun watch(box: TextInputLayout, max: Int? = null, rule: (String) -> String?) {
        val edit = box.editText ?: return
        if (max != null) { box.isCounterEnabled = true; box.counterMaxLength = max }
        var touched = false
        val previous = edit.onFocusChangeListener
        edit.setOnFocusChangeListener { v, focused ->
            previous?.onFocusChange(v, focused)
            if (!focused) { touched = true; box.error = rule(edit.text?.toString().orEmpty()) }
        }
        edit.doAfterTextChanged {
            if (touched || box.error != null) box.error = rule(it?.toString().orEmpty())
        }
    }
    fun show(vararg fields: Pair<TextInputLayout, String?>): Boolean {
        fields.forEach { (box, error) -> box.error = error }
        val first = fields.firstOrNull { it.second != null }
        first?.first?.editText?.requestFocus()
        return first == null
    }
    fun showEdits(vararg fields: Pair<EditText, String?>): Boolean {
        fields.forEach { (edit, error) -> edit.error = error }
        val first = fields.firstOrNull { it.second != null }
        first?.first?.requestFocus()
        return first == null
    }
    fun watchEdit(edit: EditText, rule: (String) -> String?) {
        var touched = false
        val previous = edit.onFocusChangeListener
        edit.setOnFocusChangeListener { view, focused ->
            previous?.onFocusChange(view, focused)
            if (!focused) { touched = true; edit.error = rule(edit.text.toString()) }
        }
        edit.doAfterTextChanged { if (touched || edit.error != null) edit.error = rule(it.toString()) }
    }
}