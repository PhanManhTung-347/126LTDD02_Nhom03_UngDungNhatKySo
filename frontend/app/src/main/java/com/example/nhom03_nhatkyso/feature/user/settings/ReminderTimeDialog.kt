package com.example.nhom03_nhatkyso.feature.user.settings

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.DialogReminderTimeBinding

class ReminderTimeDialog : DialogFragment() {
    private var hour = 21
    private var minute = 30

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        hour = savedInstanceState?.getInt("hour") ?: requireArguments().getInt("hour", 21)
        minute = savedInstanceState?.getInt("minute") ?: requireArguments().getInt("minute", 30)
        val ui = DialogReminderTimeBinding.inflate(layoutInflater)
        ui.picker.setIs24HourView(true)
        ui.picker.hour = hour
        ui.picker.minute = minute
        ui.picker.setOnTimeChangedListener { _, h, m -> hour = h; minute = m }
        ui.btnCancel.setOnClickListener { dismiss() }
        ui.btnApply.setOnClickListener {
            ui.picker.clearFocus()
            parentFragmentManager.setFragmentResult(RESULT_KEY,
                bundleOf("hour" to ui.picker.hour, "minute" to ui.picker.minute))
            dismiss()
        }
        return Dialog(requireContext()).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(ui.root)
            setCanceledOnTouchOutside(true)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    override fun onStart() {
        super.onStart()
        val d = resources.displayMetrics.density
        dialog?.window?.apply {
            decorView.setPadding(0, 0, 0, 0)
            setLayout(minOf((resources.displayMetrics.widthPixels - 32 * d).toInt(), (400 * d).toInt()),
                WindowManager.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.45f)
            setWindowAnimations(R.style.Animation_Nks_Pf_Dialog)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("hour", hour); outState.putInt("minute", minute)
        super.onSaveInstanceState(outState)
    }

    companion object { const val RESULT_KEY = "reminder.time" }
}