package com.example.nhom03_nhatkyso.core.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.LayoutInflater
import android.widget.TextView
import android.view.Gravity
import androidx.fragment.app.Fragment

/** Đích thử tạm cho phân hệ chưa đến lượt triển khai. */
class PendingFeatureFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        return TextView(requireContext()).apply {
            text = "Phân hệ này sẽ được bổ sung ở nhánh tiếp theo."
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
    }
}
