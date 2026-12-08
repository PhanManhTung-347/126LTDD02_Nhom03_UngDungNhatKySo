package com.example.nhom03_nhatkyso.feature.auth

import android.app.Activity
import android.content.Intent
import com.example.nhom03_nhatkyso.MainActivity
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.feature.admin.AdminActivity
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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

        check(container.backendSessions.hasAdminChallenge()) {
            "Chưa có yêu cầu xác thực Admin từ backend."
        }

        container.session = null
        restart(activity, AdminActivity::class.java)
    }
    fun logout(activity: ComponentActivity) {
        if (activity.isFinishing) return

        val container = (activity.application as NhatKySoApplication).container
        container.session = null
        container.demoAdminAuth.clearChallenge()

        activity.lifecycleScope.launch {
            try {
                container.backendSessions.logout()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(
                    activity,
                    "Chưa xác nhận được việc thu hồi phiên với máy chủ.",
                    Toast.LENGTH_SHORT
                ).show()
            }

            restart(activity, MainActivity::class.java)
        }
    }
}