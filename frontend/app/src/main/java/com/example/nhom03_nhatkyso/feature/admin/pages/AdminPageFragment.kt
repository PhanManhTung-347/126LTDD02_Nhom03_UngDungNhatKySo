package com.example.nhom03_nhatkyso.feature.admin.pages

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.LayoutRes
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.feature.admin.AdminActivity
import com.example.nhom03_nhatkyso.feature.admin.AdminSnapshot
import com.example.nhom03_nhatkyso.feature.admin.AdminUi
import com.example.nhom03_nhatkyso.feature.admin.AdminViewModel

/** Mỗi trang có layout XML riêng. Chỉ các danh sách và số liệu động được dựng vào content. */
abstract class AdminPageFragment(@LayoutRes layoutId: Int) : Fragment(layoutId) {
    protected val vm: AdminViewModel by activityViewModels()
    protected val host: AdminActivity get() = requireActivity() as AdminActivity
    protected val ui: AdminUi get() = AdminUi(requireContext())
    protected val content: LinearLayout get() = requireView().findViewById(R.id.adminPageContent)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.setBackgroundColor(com.example.nhom03_nhatkyso.core.ui.PolishUi.background)
        val wrapper = content.parent as? LinearLayout
        wrapper?.let { box ->
            for (index in 0 until box.childCount) {
                val child = box.getChildAt(index)
                if (child !== content) child.visibility = View.GONE
            }
            box.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(28))
        }
        (content.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.topMargin = 0; content.layoutParams = it
        }
        (view as? androidx.core.widget.NestedScrollView)?.apply {
            isVerticalScrollBarEnabled = false; clipToPadding = false
        }
        onPageReady(view)
        if (!needsData) {
            render(null)
            return
        }
        vm.data.observe(viewLifecycleOwner) { snapshot ->
            if (snapshot == null && needsData) {
                content.removeAllViews()
                ui.add(content, ui.text("Đang tải dữ liệu quản trị…"), 0)
            } else render(snapshot)
        }
    }

    protected open val needsData: Boolean = true
    protected open fun onPageReady(view: View) = Unit
    protected abstract fun render(snapshot: AdminSnapshot?)
    protected fun showMissing() {
        content.removeAllViews()
        ui.heading(content, "Không tìm thấy bản ghi", "Bản ghi có thể đã bị xóa. Hãy quay lại danh sách.")
    }
}
