package com.example.nhom03_nhatkyso.feature.auth

import android.app.Activity
import android.content.Intent
import com.example.nhom03_nhatkyso.MainActivity
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.feature.admin.AdminActivity

/** Xóa task cũ để ViewModel của tài khoản trước không sống cùng tài khoản mới. */
object SessionNavigator {
    private fun restart(activity: Activity, target: Class<out Activity>) {
        activity.startActivity(Intent(activity, target).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        activity.finish()
    }
    fun enter(activity: Activity, session: UserSession) {
        val container = (activity.application as NhatKySoApplication).container
        container.session = session
        restart(activity, if (session.role == UserRole.ADMIN) AdminActivity::class.java
        else MainActivity::class.java)
    }
    fun adminChallenge(activity: Activity) {
        val container = (activity.application as NhatKySoApplication).container
        check(container.demoAdminAuth.hasPendingChallenge())
        container.session = null
        android.widget.Toast.makeText(activity, "Màn Admin sẽ được nối ở nhánh quản trị.", android.widget.Toast.LENGTH_LONG).show()
    }
    fun logout(activity: Activity) {
        val container = (activity.application as NhatKySoApplication).container
        container.demoAdminAuth.clearChallenge()
        container.session = null
        restart(activity, MainActivity::class.java)
    }
}