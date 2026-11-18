package com.example.nhom03_nhatkyso.feature.user.ai
import android.view.View
import android.widget.EditText
import androidx.fragment.app.Fragment
object AiEntryPoints {
    fun diary(fragment: Fragment, before: View, title: EditText, content: EditText) = Unit
    fun moment(fragment: Fragment, before: View, title: EditText, note: EditText, selectedPhoto: () -> String?) = Unit
    fun week(fragment: Fragment, before: View, returnLabel: String = "Về trang chủ",
             weekTimestamp: () -> Long = { System.currentTimeMillis() }): View = before
}
