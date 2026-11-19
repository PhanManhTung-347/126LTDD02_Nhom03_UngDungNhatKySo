package com.example.nhom03_nhatkyso.feature.user.sharing
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import com.example.nhom03_nhatkyso.domain.model.SharedRef
internal fun Fragment.installSharingEngagement(host: FragmentContainerView, ref: SharedRef, ownerOnly: Boolean) {
    host.visibility = View.GONE
}
