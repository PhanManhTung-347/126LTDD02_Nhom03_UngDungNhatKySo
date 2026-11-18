package com.example.nhom03_nhatkyso.feature.user.moment

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.databinding.DialogMomentPhotoSourceBinding
import com.google.android.material.bottomsheet.BottomSheetDialog

object MomentPhotoSourceDialog {
    fun show(fragment: Fragment, onCamera: () -> Unit, onGallery: () -> Unit) {
        val dialog = BottomSheetDialog(fragment.requireContext())
        val ui = DialogMomentPhotoSourceBinding.inflate(fragment.layoutInflater)
        dialog.setContentView(ui.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        ui.btnCamera.setOnClickListener { dialog.dismiss(); onCamera() }
        ui.btnGallery.setOnClickListener { dialog.dismiss(); onGallery() }
        ui.btnDismiss.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}