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
            auth.hasPendingChallenge() -> "otp"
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
        require(code.matches(Regex("[0-9]{6}"))) { "Nhập đủ 6 chữ số xác thực." }
        auth.verifyOtp(code)
        container.session = com.example.nhom03_nhatkyso.domain.model.UserSession(
            "admin.demo", "Quản trị viên", DemoAdminAuth.EMAIL,
            com.example.nhom03_nhatkyso.domain.model.UserRole.ADMIN, isLocal = false)
        authenticated = true
        navigate("dashboard", true)
        mutableData.value = repository.load()
        try { mutableData.value = repository.record("Đăng nhập", "Xác minh bằng OTP demo") }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { mutableMessage.value = "Đã đăng nhập; chưa ghi được nhật ký quản trị." }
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