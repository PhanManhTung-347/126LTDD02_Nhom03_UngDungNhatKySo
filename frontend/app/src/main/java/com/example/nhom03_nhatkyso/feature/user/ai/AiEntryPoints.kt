package com.example.nhom03_nhatkyso.feature.user.ai

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout

/** Nối AI vào màn có sẵn, không thay Repository hoặc cách lưu của màn gốc. */
object AiEntryPoints {
    const val RESULT_KEY = "nks15.ai.result"
    private const val TAG = "nks15.ai.flow"

    fun diary(fragment: Fragment, before: View, title: EditText, content: EditText) {
        installResult(fragment, title, content) { "" }
        val ui = AiViews(fragment.requireContext())
        val button = ui.button("AI hỗ trợ viết") {
            openFlow(fragment, AiInput(owner(fragment), "diary",
                title.text.toString(), content.text.toString()))
        }.apply {
            setTextColor(ui.color(R.color.nks_stats_purple))
            backgroundTintList = android.content.res.ColorStateList.valueOf(ui.color(R.color.nks_mood_sad_soft))
        }
        insert(before, button, "nks15.diary", ui)
    }

    fun moment(fragment: Fragment, before: View, title: EditText, note: EditText,
               selectedPhoto: () -> String?) {
        installResult(fragment, title, note) { selectedPhoto().orEmpty() }
        val ui = AiViews(fragment.requireContext())
        val button = ui.button("AI gợi ý chú thích") {
            val uri = selectedPhoto()
            if (uri.isNullOrBlank()) {
                message(fragment, "Hãy chụp hoặc chọn một ảnh trước.")
            } else {
                openFlow(fragment, AiInput(owner(fragment), "moment", title.text.toString(),
                    note.text.toString(), uri))
            }
        }.apply {
            setTextColor(ui.color(R.color.nks_stats_purple))
            backgroundTintList = android.content.res.ColorStateList.valueOf(ui.color(R.color.nks_mood_sad_soft))
        }
        insert(fieldAnchor(before), button, "nks15.moment", ui)
    }

    fun week(fragment: Fragment, before: View, returnLabel: String = "Về trang chủ",
             weekTimestamp: () -> Long = { System.currentTimeMillis() }): View {
        val ui = AiViews(fragment.requireContext())
        val card = ui.row("Nhìn lại tuần cùng AI", "Gom những điều đáng nhớ của bạn",
            R.drawable.ic_nks_ai_book, true) {
            try { openFlow(fragment, AiWeekSnapshot.create(fragment, weekTimestamp()).copy(returnLabel = returnLabel)) } catch (error: IllegalArgumentException) { message(fragment, error.message.orEmpty()) }
        }
        insert(before, card, "nks15.week", ui)
        return card
    }

    private fun insert(before: View, view: View, tag: String, ui: AiViews) {
        val parent = before.parent as? LinearLayout
            ?: error("Điểm chèn AI cần là con trực tiếp của LinearLayout dọc.")
        require(parent.orientation == LinearLayout.VERTICAL) { "Đặt thẻ AI trong LinearLayout dọc." }
        if ((0 until parent.childCount).any { parent.getChildAt(it).tag == tag }) return
        view.tag = tag
        parent.addView(view, parent.indexOfChild(before), LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = ui.dp(12)
        })
    }

    private fun fieldAnchor(view: View): View {
        var candidate: View? = view
        while (candidate != null) {
            if (candidate is TextInputLayout) return candidate
            candidate = candidate.parent as? View
        }
        return view
    }

    private fun openFlow(fragment: Fragment, input: AiInput) {
        val manager = fragment.childFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null) return
        if (input.title.length + input.body.length > 32000) {
            message(fragment, "Mỗi lần hỗ trợ tối đa 32.000 ký tự. Nội dung gốc vẫn được giữ.")
            return
        }
        AiFlowDialogFragment().apply { arguments = bundleOf("input" to input.bundle()) }
            .showNow(manager, TAG)
    }

    private fun installResult(fragment: Fragment, title: EditText, body: EditText,
                              currentPhoto: () -> String) {
        fragment.childFragmentManager.setFragmentResultListener(RESULT_KEY, fragment.viewLifecycleOwner) { _, b ->
            if (b.getString("owner") != owner(fragment)) return@setFragmentResultListener
            val oldTitle = title.text.toString()
            val oldBody = body.text.toString()
            if (oldTitle != b.getString("baseTitle") || oldBody != b.getString("baseBody") ||
                currentPhoto() != b.getString("photo").orEmpty()) {
                message(fragment, "Bản viết hoặc ảnh đã đổi. Hãy tạo lại gợi ý từ nội dung hiện tại.")
                return@setFragmentResultListener
            }
            val kind = b.getString("kind")
            val nextTitle = if (kind in setOf("title", "both")) b.getString("title").orEmpty() else oldTitle
            val nextBody = when (kind) {
                "body", "both" -> b.getString("body").orEmpty()
                "question" -> oldBody + (if (oldBody.isBlank()) "" else "\n\n") + b.getString("body").orEmpty() + "\n"
                "title" -> oldBody
                else -> { message(fragment, "Kết quả AI không hợp lệ."); return@setFragmentResultListener }
            }
            val error = NksValidation.text(nextTitle, "Tiêu đề", 120) ?:
            if (currentPhoto().isBlank()) NksValidation.content(nextBody) else NksValidation.note(nextBody)
            if (error != null) { message(fragment, error); return@setFragmentResultListener }
            apply(b, title, body)
            val appliedTitle = title.text.toString()
            val appliedBody = body.text.toString()
            fragment.view?.let { root ->
                Snackbar.make(root, "Đã áp dụng vào bản nháp · chưa lưu", Snackbar.LENGTH_LONG)
                    .setAction("Hoàn tác") {
                        if (title.text.toString() == appliedTitle && body.text.toString() == appliedBody) {
                            title.setText(oldTitle); body.setText(oldBody)
                        } else message(fragment, "Bạn đã sửa nội dung sau đó; không tự ghi đè để hoàn tác.")
                    }.show()
            }
        }
    }

    private fun apply(result: Bundle, title: EditText, body: EditText) {
        when (result.getString("kind")) {
            "title" -> title.setText(result.getString("title"))
            "body" -> body.setText(result.getString("body"))
            "both" -> {
                title.setText(result.getString("title")); body.setText(result.getString("body"))
            }
            "question" -> {
                val prefix = body.text.toString()
                body.setText(prefix + (if (prefix.isBlank()) "" else "\n\n") + result.getString("body").orEmpty() + "\n")
                body.setSelection(body.text.length)
            }
        }
    }

    private fun owner(fragment: Fragment) = fragment.appContainer().session?.id ?: "local"
    private fun message(fragment: Fragment, text: String) {
        fragment.view?.let { Snackbar.make(it, text, Snackbar.LENGTH_LONG).show() }
    }
}