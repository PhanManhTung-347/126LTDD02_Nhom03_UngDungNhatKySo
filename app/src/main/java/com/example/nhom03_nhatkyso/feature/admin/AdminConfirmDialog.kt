package com.example.nhom03_nhatkyso.feature.admin

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import android.widget.EditText
import android.widget.ScrollView
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AdminConfirmDialog : DialogFragment() {
    private val vm: AdminViewModel by activityViewModels()
    private var input: EditText? = null
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val ui = AdminUi(requireContext())
        val content = ui.column().apply {
            setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24))
            background = ui.shape(Color.WHITE, 24)
        }
        val danger = args.getBoolean("danger")
        val color = if (danger) AdminColors.red else AdminColors.green
        ui.badge(content, if (danger) "XÁC NHẬN THAO TÁC" else "LƯU THAY ĐỔI", color)
        ui.add(content, ui.text(args.getString("title").orEmpty(), 22f, AdminColors.navy, true), 16)
        ui.add(content, ui.text(args.getString("body").orEmpty(), 15f, AdminColors.secondary))
        val hint = args.getString("hint").orEmpty()
        if (hint.isNotEmpty()) input = ui.field(content, hint, savedInstanceState?.getString("input").orEmpty())
        ui.action(content, args.getString("confirm") ?: "Xác nhận", color) {
            if (vm.busy.value == true) return@action
            val value = input?.text?.toString()?.trim() ?: args.getString("value").orEmpty()
            val error = when (args.getString("kind")) {
                "lock" -> NksValidation.lockReason(value)
                "unlink" -> NksValidation.requestCode(value)
                else -> null
            }
            if (error != null) { input?.error = error; input?.requestFocus(); return@action }
            vm.action(args.getString("kind").orEmpty(), args.getString("target").orEmpty(), value)
            dismiss()
        }
        ui.action(content, "Quay lại", AdminColors.secondary) { dismiss() }
        return MaterialAlertDialogBuilder(requireContext()).setView(ScrollView(requireContext()).apply {
            addView(content)
        }).create()
    }
    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((resources.displayMetrics.widthPixels - 48 * resources.displayMetrics.density).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT)
            setDimAmount(.55f)
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("input", input?.text?.toString()); super.onSaveInstanceState(outState)
    }
    override fun onDestroyView() { input = null; super.onDestroyView() }
    companion object {
        fun create(kind: String, target: String, title: String, body: String,
                   danger: Boolean = false, hint: String = "", value: String = "", confirm: String = "Xác nhận") =
            AdminConfirmDialog().apply { arguments = bundleOf("kind" to kind, "target" to target,
                "title" to title, "body" to body, "danger" to danger, "hint" to hint, "value" to value, "confirm" to confirm) }
    }
}