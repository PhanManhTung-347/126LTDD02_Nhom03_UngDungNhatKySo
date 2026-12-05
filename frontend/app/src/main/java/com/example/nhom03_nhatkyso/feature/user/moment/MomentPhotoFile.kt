package com.example.nhom03_nhatkyso.feature.user.moment

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

object MomentPhotoFile {
    fun create(context: Context): Pair<File, Uri> {
        val directory = File(context.filesDir, "moments").apply { mkdirs() }
        val file = File(directory, "${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.momentphotos", file
        )
        return file to uri
    }
}