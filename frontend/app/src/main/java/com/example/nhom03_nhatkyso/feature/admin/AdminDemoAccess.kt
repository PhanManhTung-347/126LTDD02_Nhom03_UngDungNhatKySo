package com.example.nhom03_nhatkyso.feature.admin

import android.content.Context
import android.content.Intent
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.domain.model.UserRole

object AdminDemoAccess {
    const val ENABLED = false
    fun allowed(context: Context): Boolean {
        val container =
            (context.applicationContext as NhatKySoApplication).container

        return container.session?.role == UserRole.ADMIN ||
                container.backendSessions.hasAdminChallenge()
    }
    fun openAdmin(fragment: Fragment) {
        val c = (fragment.requireContext().applicationContext as NhatKySoApplication).container
        if (c.session?.role == UserRole.ADMIN)
            fragment.startActivity(Intent(fragment.requireContext(), AdminActivity::class.java))
    }
    @Suppress("UNUSED_PARAMETER")
    fun attach(fragment: Fragment, root: LinearLayout) = Unit
}
enum class AppRole { USER, ADMIN, DENIED }
object RoleRouter {
    fun fromBackend(role: String?) = when (role?.uppercase(java.util.Locale.ROOT)) {
        "USER" -> AppRole.USER
        "ADMIN" -> AppRole.ADMIN
        else -> AppRole.DENIED
    }
}