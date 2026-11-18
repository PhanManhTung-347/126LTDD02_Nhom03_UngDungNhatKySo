package com.example.nhom03_nhatkyso.core.ui

import android.os.Bundle
import android.view.View
import androidx.annotation.LayoutRes
import androidx.fragment.app.Fragment
import androidx.viewbinding.ViewBinding

abstract class BaseBindingFragment<B : ViewBinding>(
    @LayoutRes layoutId: Int,
    private val bind: (View) -> B
) : Fragment(layoutId) {
    private var viewBinding: B? = null
    protected val binding: B get() = checkNotNull(viewBinding)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewBinding = bind(view)
    }

    override fun onDestroyView() {
        viewBinding = null
        super.onDestroyView()
    }
}
