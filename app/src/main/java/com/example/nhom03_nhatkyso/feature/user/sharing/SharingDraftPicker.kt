package com.example.nhom03_nhatkyso.feature.user.sharing
import android.os.Bundle
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
internal class SharingDraftPicker(fragment: Fragment, kind: SharedKind, originalRef: SharedRef?, saved: Bundle?, parent: LinearLayout, index: Int) {
    suspend fun apply(ref: SharedRef) = Unit
    fun save(out: Bundle) = Unit
}
