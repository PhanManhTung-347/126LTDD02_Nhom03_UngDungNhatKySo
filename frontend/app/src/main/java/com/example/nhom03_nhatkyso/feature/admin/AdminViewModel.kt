package com.example.nhom03_nhatkyso.feature.admin

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AdminViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val repository: AdminRepository = LocalAdminRepository(app)
    private val container = (app as com.example.nhom03_nhatkyso.NhatKySoApplication).container
    private val api = container.adminApiRepository

    internal suspend fun overview(owner: String) = api.overview(owner)
    internal suspend fun accounts(owner: String, query: String, offset: Int, limit: Int, locked: Boolean?) =
        api.accounts(owner, query, offset, limit, locked)
    internal suspend fun setLocked(owner: String, id: String, locked: Boolean, reason: String) =
        api.setLocked(owner, id, locked, reason)
    internal suspend fun account(owner: String, id: String) = api.account(owner, id)
    internal suspend fun revokeDevice(owner: String, accountId: String, sessionId: String) =
        api.revokeDevice(owner, accountId, sessionId)
    internal suspend fun audit(owner: String, limit: Int, before: Long?, keyword: String) =
        api.audit(owner, limit, before, keyword)
    internal suspend fun auditEvent(owner: String, id: String) = api.auditEvent(owner, id)
    internal suspend fun backups(owner: String, offset: Int, limit: Int, accountId: String?, status: String) =
        api.backups(owner, offset, limit, accountId, status)
    internal suspend fun backup(owner: String, id: String) = api.backup(owner, id)
    internal suspend fun retryBackup(owner: String, id: String) = api.retryBackup(owner, id)
    internal suspend fun deleteBackup(owner: String, id: String) = api.deleteBackup(owner, id)
    internal suspend fun statistics(owner: String, days: Int) = api.statistics(owner, days)
    internal suspend fun policy(owner: String) = api.policy(owner)
    internal suspend fun updatePolicy(owner: String, policy: org.json.JSONObject) = api.updatePolicy(owner, policy)
    internal suspend fun changePassword(owner: String, current: String, next: String) =
        api.changePassword(owner, current, next)

    private val auth = container.demoAdminAuth
    private var authenticated = container.session?.role == com.example.nhom03_nhatkyso.domain.model.UserRole.ADMIN
    private val mutableData = MutableLiveData<AdminSnapshot?>()
    val data: LiveData<AdminSnapshot?> = mutableData
    private val mutableBusy = MutableLiveData(false)
    val busy: LiveData<Boolean> = mutableBusy
    private val mutableMessage = MutableLiveData<String?>(null)
    val message: LiveData<String?> = mutableMessage
    val route: LiveData<String> = saved.getLiveData("route", "login")
    init {
        saved["route"] = when {
            authenticated -> saved.get<String>("route")?.takeUnless { it in listOf("login", "otp", "recover") } ?: "dashboard"
            container.backendSessions.hasAdminChallenge() -> "otp"
            else -> "login"
        }
        if (!authenticated) saved["stack"] = arrayListOf<String>()
        if (authenticated) reload()
    }

    fun draft(key: String, default: String = ""): String = saved.get<String>("draft.$key") ?: default
    fun draft(key: String, value: String, update: Boolean) { if (update) saved["draft.$key"] = value }
    fun clearMessage() { mutableMessage.value = null }
    fun tell(text: String) { mutableMessage.value = text }
    fun go(next: String, root: Boolean = false) {
        if (mutableBusy.value == true) return
        if (!authenticated && next !in listOf("login", "recover")) return
        navigate(next, root)
    }
    private fun navigate(next: String, root: Boolean = false) {
        val stack = if (root) arrayListOf() else ArrayList(saved.get<ArrayList<String>>("stack").orEmpty())
        if (!root) route.value?.let { stack.add(it) }
        saved["stack"] = stack; saved["route"] = next
    }
    fun back(): Boolean {
        if (mutableBusy.value == true) return true
        val stack = ArrayList(saved.get<ArrayList<String>>("stack").orEmpty())
        if (stack.isEmpty()) return false
        saved["route"] = stack.removeAt(stack.lastIndex); saved["stack"] = stack
        return true
    }
    private fun task(block: suspend () -> Unit) {
        if (mutableBusy.value == true) return
        mutableBusy.value = true; mutableMessage.value = null
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { mutableMessage.value = e.message ?: "Không thực hiện được thao tác." } finally { mutableBusy.value = false }
        }
    }
    fun login(email: String, password: String) = task {
        auth.begin(email, password); navigate("otp", true)
    }
    fun otp(code: String) = task {
        require(code.matches(Regex("[0-9]{6}"))) {
            "Nhập đủ 6 chữ số xác thực."
        }

        val adminSession = container.backendSessions.verifyAdmin(code)

        container.session = adminSession
        authenticated = true
        navigate("dashboard", true)
        mutableData.value = repository.load()
    }
    fun reload() = task { check(authenticated); mutableData.value = repository.load() }
    fun changePassword(current: String, next: String, repeat: String, code: String, recovery: Boolean) = task {
        check(recovery || authenticated)
        auth.change(current, next, repeat, code, recovery)
        authenticated = false; container.session = null; auth.clearChallenge(); mutableData.value = null
        var auditWarning = ""
        try {
            repository.record("Đổi mật khẩu demo", if (recovery) "Khôi phục qua OTP giả lập" else "Đổi theo xác nhận admin")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            auditWarning = " Chưa ghi được nhật ký quản trị."
        }
        // Mật khẩu không được ghi vào SavedStateHandle hoặc audit.
        mutableMessage.value = "Đã đổi mật khẩu DEMO. Hãy đăng nhập lại. Không có email nào được gửi.$auditWarning"
        navigate("login", true)
    }
    fun action(kind: String, target: String, value: String) = task {
        if (kind == "logout") {
            try {
                if (authenticated) repository.record("Đăng xuất", "Kết thúc phiên quản trị demo")
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Lỗi ghi audit không được chặn đăng xuất. */ }
            finally {
                authenticated = false
                container.session = null
                auth.clearChallenge()
                mutableData.value = null
                saved["stack"] = arrayListOf<String>()
                navigate("login", true)
            }
            return@task
        }
        check(authenticated) { "Vui lòng đăng nhập admin demo." }
        if (kind in setOf("lock", "unlock", "unlink", "retry", "delete"))
            require(target.isNotBlank()) { "Thiếu mã bản ghi cần thao tác." }
        var success = "Đã lưu thay đổi vào dữ liệu demo."
        val result = when (kind) {
            "lock" -> repository.setLocked(target, true, value)
            "unlock" -> repository.setLocked(target, false, "Mở khóa theo xác nhận admin demo")
            "unlink" -> repository.unlinkDevice(target, value)
            "retry" -> {
                delay(700) // Minh họa trạng thái đang chạy, không có mạng/backend.
                repository.retryBackup(target).also { s ->
                    if (s.backups.first { it.id == target }.status == BackupStatus.FAILED)
                        success = "Lần thử đã được ghi nhận nhưng vẫn thất bại. Xem lý do trong chi tiết."
                }
            }
            "delete" -> repository.deleteBackup(target)
            "config" -> {
                val parts = value.split("|")
                require(parts.size == 3) { "Cấu hình không hợp lệ." }
                val numbers = parts.map { it.toIntOrNull() ?: error("Nhập đủ ba số nguyên hợp lệ.") }
                repository.saveConfig(AdminConfig(numbers[0], numbers[1], numbers[2]))
            }
            "reset" -> repository.resetDemo()
            else -> error("Thao tác không được hỗ trợ.")
        }
        mutableData.value = result
        when (kind) {
            "delete" -> navigate("backups", true)
            "config" -> { saved.remove<String>("draft.quota"); saved.remove<String>("draft.versions"); saved.remove<String>("draft.warning"); navigate("system", true) }
            "reset" -> navigate("dashboard", true)
        }
        mutableMessage.value = success
    }
}