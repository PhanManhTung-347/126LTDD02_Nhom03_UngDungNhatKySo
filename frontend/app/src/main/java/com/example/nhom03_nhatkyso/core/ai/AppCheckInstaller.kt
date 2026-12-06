package com.example.nhom03_nhatkyso.core.ai

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

internal object AppCheckInstaller {
    fun install(context: Context): Boolean {
        val app = FirebaseApp.initializeApp(context) ?: return false
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(appCheckProvider())
        return true
    }
}
