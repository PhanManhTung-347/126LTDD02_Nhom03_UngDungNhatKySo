package com.example.nhom03_nhatkyso.core.ui

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.DialogNksNoticeBinding

enum class NksDialogTone { INFO, SUCCESS, WARNING, DANGER }

/** Chỉ truyền Bundle; không giữ callback hay View của màn phía dưới trong DialogFragment. */
class NksDialogFragment : DialogFragment() {
    private var resultSent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        resultSent = savedInstanceState?.getBoolean("resultSent") ?: false
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val ui = DialogNksNoticeBinding.inflate(layoutInflater)
        val tone = NksDialogTone.values().firstOrNull { it.name == args.getString("tone") }
            ?: NksDialogTone.INFO
        val (foreground, background, icon, label) = when (tone) {
            NksDialogTone.INFO -> DialogTone(R.color.nks_cat_teal, R.color.nks_cat_teal_soft,
                R.drawable.ic_nks_notice_info, "THÔNG TIN")
            NksDialogTone.SUCCESS -> DialogTone(R.color.nks_cat_teal, R.color.nks_cat_teal_soft,
                R.drawable.ic_nks_notice_check, "HOÀN TẤT")
            NksDialogTone.WARNING -> DialogTone(R.color.nks_pf_amber, R.color.nks_pf_amber_soft,
                R.drawable.ic_nks_notice_warning, "XÁC NHẬN")
            NksDialogTone.DANGER -> DialogTone(R.color.nks_pf_red, R.color.nks_pf_red_soft,
                R.drawable.ic_nks_notice_warning, "CẦN XÁC NHẬN")
        }
        val color = ContextCompat.getColor(requireContext(), foreground)
        ui.iconContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(requireContext(), background))
        }
        ui.imgIcon.setImageResource(icon)
        ui.imgIcon.imageTintList = ColorStateList.valueOf(color)
        ui.tvEyebrow.text = label
        ui.tvEyebrow.setTextColor(color)
        ui.tvTitle.text = args.getString("title")
        ui.tvBody.text = args.getString("body")
        ui.tvBody.isVisible = !args.getString("body").isNullOrBlank()
        ui.btnConfirm.text = args.getString("confirm") ?: "Đã hiểu"
        ui.btnConfirm.backgroundTintList = ColorStateList.valueOf(color)
        ui.btnCancel.text = args.getString("cancel")
        ui.btnCancel.isVisible = !args.getString("cancel").isNullOrBlank()
        ui.btnConfirm.setOnClickListener { sendResult(true); dismiss() }
        ui.btnCancel.setOnClickListener { sendResult(false); dismiss() }

        return Dialog(requireContext()).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(ui.root)
            setCanceledOnTouchOutside(true)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    override fun onStart() {
        super.onStart()
        val density = resources.displayMetrics.density
        val screen = resources.displayMetrics.widthPixels
        val width = minOf((screen - 40 * density).toInt(), (400 * density).toInt())
        dialog?.window?.apply {
            decorView.setPadding(0, 0, 0, 0)
            setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.45f)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            setWindowAnimations(R.style.Animation_Nks_Pf_Dialog)
        }
    }

    private fun sendResult(confirmed: Boolean) {
        if (resultSent) return
        resultSent = true
        val key = requireArguments().getString("requestKey") ?: return
        parentFragmentManager.setFragmentResult(key, bundleOf("confirmed" to confirmed))
    }

    override fun onCancel(dialog: DialogInterface) {
        sendResult(false)
        super.onCancel(dialog)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("resultSent", resultSent)
        super.onSaveInstanceState(outState)
    }

    private data class DialogTone(val color: Int, val soft: Int, val icon: Int, val label: String)
}

/** Gọi trong onViewCreated cho hành động cần hoạt động cả sau khi xoay màn hình. */
fun Fragment.listenNksDialog(requestKey: String, onConfirmed: () -> Unit) {
    childFragmentManager.setFragmentResultListener(requestKey, viewLifecycleOwner) { _, result ->
        if (result.getBoolean("confirmed")) onConfirmed()
    }
}

fun Fragment.showNksDialog(
    title: String,
    body: String,
    tone: NksDialogTone = NksDialogTone.INFO,
    confirmText: String = "Đã hiểu",
    cancelText: String? = null,
    requestKey: String? = null
) {
    if (!isAdded) return
    val manager = childFragmentManager
    if (manager.isStateSaved || manager.findFragmentByTag("nks.notice") != null) return
    NksDialogFragment().apply {
        arguments = bundleOf("title" to title, "body" to body, "tone" to tone.name,
            "confirm" to confirmText, "cancel" to cancelText, "requestKey" to requestKey)
    }.showNow(manager, "nks.notice")
}