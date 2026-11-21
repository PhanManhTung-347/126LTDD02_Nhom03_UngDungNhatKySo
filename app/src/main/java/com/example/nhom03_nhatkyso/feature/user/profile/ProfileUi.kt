package com.example.nhom03_nhatkyso.feature.user.profile

import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.data.local.ProfilePhotoStore
import com.example.nhom03_nhatkyso.databinding.ViewProfileAvatarBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ProfileAvatarBinder(
    private val owner: LifecycleOwner,
    private val ui: ViewProfileAvatarBinding,
    private val photos: ProfilePhotoStore
) {
    private var path: String? = null
    private var job: Job? = null

    fun bind(fullName: String, avatarPath: String?) {
        val words = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        ui.tvInitials.text = words.takeLast(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("").ifBlank { "B" }
        ui.imgAvatar.contentDescription = "Ảnh đại diện của $fullName"
        if (avatarPath == null) {
            job?.cancel(); path = null
            ui.imgAvatar.setImageDrawable(null)
            ui.imgAvatar.isVisible = false
            ui.tvInitials.isVisible = true
            return
        }
        if (path == avatarPath) return
        path = avatarPath
        job?.cancel()
        ui.imgAvatar.isVisible = false
        ui.tvInitials.isVisible = true
        job = owner.lifecycleScope.launch {
            val bitmap = try { photos.readAvatar(avatarPath) }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { null }
            if (path != avatarPath) { bitmap?.recycle(); return@launch }
            ui.imgAvatar.setImageBitmap(bitmap)
            ui.imgAvatar.isVisible = bitmap != null
            ui.tvInitials.isVisible = bitmap == null
        }
    }

    fun clear() { job?.cancel() }
}