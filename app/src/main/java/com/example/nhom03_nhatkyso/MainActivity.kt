package com.example.nhom03_nhatkyso

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.withResumed
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.example.nhom03_nhatkyso.data.local.LocalPinRepository
import com.example.nhom03_nhatkyso.databinding.ActivityMainBinding
import com.example.nhom03_nhatkyso.feature.user.settings.PinSecurityActivity

/** Giữ trạng thái mở khóa qua xoay màn hình, nhưng mất khi tiến trình bị hủy. */
class AppLockSessionViewModel : ViewModel() { var unlocked = false }

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var pin: LocalPinRepository
    private val lockSession: AppLockSessionViewModel by viewModels()
    private var unlocked: Boolean
        get() = lockSession.unlocked
        set(value) { lockSession.unlocked = value }
    private var unlockPending = false
    private var internalPinFlow = false

    private val unlockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        unlockPending = false
        if (result.resultCode == Activity.RESULT_OK && pin.hasPin()) {
            unlocked = true
            binding.appContent.visibility = View.VISIBLE
        } else finishAffinity()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as NhatKySoApplication).container
        val session = container.session
        super.onCreate(if (session == null) null else savedInstanceState)
        pin = LocalPinRepository(this)
        if (!pin.hasPin()) unlocked = true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE)
        )
        binding = ActivityMainBinding.inflate(layoutInflater)
        // Che NavHost trước lần vẽ đầu nếu app đang khóa.
        binding.appContent.visibility = if (unlocked) View.VISIBLE else View.INVISIBLE
        setContentView(binding.root)
        findViewById<android.widget.FrameLayout>(R.id.main).addView(
            android.widget.Button(this).apply {
                text = "Test Admin"
                setOnClickListener {
                    startActivity(android.content.Intent(this@MainActivity,
                        com.example.nhom03_nhatkyso.feature.admin.AdminActivity::class.java))
                }
            }, android.widget.FrameLayout.LayoutParams(-2, -2).apply {
                gravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
            })

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, 0, bars.right, 0)
            binding.statusBarBackground.layoutParams = binding.statusBarBackground.layoutParams.apply {
                height = bars.top
            }
            binding.bottomInsetBackground.layoutParams = binding.bottomInsetBackground.layoutParams.apply {
                height = maxOf(bars.bottom, ime.bottom)
            }
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(binding.root)
        val host = supportFragmentManager.findFragmentById(R.id.nav_host_root)
                as androidx.navigation.fragment.NavHostFragment
        if (session?.role == com.example.nhom03_nhatkyso.domain.model.UserRole.ADMIN) {
            com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.enter(this, session)
            return
        }
        if (session == null) {
            host.navController.navigate(R.id.loginFragment, null, androidx.navigation.NavOptions.Builder()
                .setPopUpTo(R.id.nav_root, false).setLaunchSingleTop(true).build())
        } else if (host.navController.currentDestination?.id == R.id.introFragment) {
            lifecycleScope.launch {
                val loadError = try {
                    container.personalStore.prepare()
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    error.message
                }
                lifecycle.withResumed {
                    if (host.navController.currentDestination?.id == R.id.introFragment) {
                        host.navController.navigate(R.id.userShellFragment, null, androidx.navigation.NavOptions.Builder()
                            .setPopUpTo(R.id.nav_root, false).setLaunchSingleTop(true).build())
                        if (loadError != null) MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("Dữ liệu cục bộ")
                            .setMessage(loadError)
                            .setPositiveButton(R.string.close, null).show()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as NhatKySoApplication).reminderScheduler.refresh()
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        internalPinFlow = false
        if (!pin.hasPin()) {
            unlocked = true
            binding.appContent.visibility = View.VISIBLE
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (!unlocked && !unlockPending) {
            unlockPending = true
            binding.appContent.visibility = View.INVISIBLE
            unlockLauncher.launch(PinSecurityActivity.intent(this, PinSecurityActivity.MODE_UNLOCK))
        }
    }

    override fun onStop() {
        if (pin.hasPin() && pin.lockOnLeave() && !isChangingConfigurations &&
            !internalPinFlow && !unlockPending) {
            unlocked = false
            binding.appContent.visibility = View.INVISIBLE
        }
        super.onStop()
    }

    /** Giữ trang hiện tại khi mở màn tạo/đổi PIN thuộc chính ứng dụng. */
    fun beginInternalPinFlow() { internalPinFlow = true }

    fun lockImmediately() {
        if (!pin.hasPin()) return
        unlocked = false
        binding.appContent.visibility = View.INVISIBLE
        if (!unlockPending) {
            unlockPending = true
            unlockLauncher.launch(PinSecurityActivity.intent(this, PinSecurityActivity.MODE_UNLOCK))
        }
    }
}