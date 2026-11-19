package com.example.nhom03_nhatkyso.feature.user.sharing
import android.view.View
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.databinding.ViewSharingEntryBinding
import com.example.nhom03_nhatkyso.domain.model.SharedRef
internal fun Fragment.bindSharingEntry(entry: ViewSharingEntryBinding, ref: SharedRef?) {
    entry.root.visibility = View.GONE
}
