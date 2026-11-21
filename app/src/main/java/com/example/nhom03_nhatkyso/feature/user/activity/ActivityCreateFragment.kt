package com.example.nhom03_nhatkyso.feature.user.activity

import com.example.nhom03_nhatkyso.core.validation.*

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.fragment.app.activityViewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityCreateBinding
import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.example.nhom03_nhatkyso.feature.user.tracking.ActivityViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.feature.user.category.ActivityCategoryPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ActivityCreateFragment : BaseBindingFragment<FragmentUserActivityCreateBinding>(
    R.layout.fragment_user_activity_create, FragmentUserActivityCreateBinding::bind
) {
    private val vm: ActivityViewModel by activityViewModels {
        viewModelFactory {
            ActivityViewModel(appContainer().activityRepository, appContainer().diaryRepository,
                appContainer().activityLocationRepository)
        }
    }
    private var selectedCategoryId: String? = null
    private var categoryPicker: ActivityCategoryPicker? = null
    private var categoriesReady = false
    private var navigatingToTimer = false
    private var pendingStart = false
    private var permissionInFlight = false
    private var gpsChoice = false
    private var rendering = false

    private val requestLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionInFlight = false
        val continueStart = pendingStart
        pendingStart = false
        gpsChoice = allowed
        if (view != null && appContainer().session != null) {
            updateGpsControl()
            if (continueStart) {
                if (allowed) attemptStart()
                else confirmWithoutGps("Bạn chưa cấp quyền vị trí. Bạn có muốn ghi hoạt động không kèm hành trình GPS?")
            } else if (!allowed) showNksDialog("Chưa cấp quyền vị trí",
                "GPS đã được tắt cho hoạt động này. Bạn có thể bật quyền trong Cài đặt → Quyền truy cập.", NksDialogTone.WARNING)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = userSessionOrLogin() ?: return
        vm.bindUser(user.id)
        ValidationUi.watch(binding.tilTitle, NksValidation.TITLE_MAX, NksValidation::title)
        ValidationUi.watch(binding.tilNote, NksValidation.NOTE_MAX, NksValidation::note)
        vm.busy.observe(viewLifecycleOwner) { updateGpsControl() }
        configureToolbar(binding.toolbar, "Tạo hoạt động")
        selectedCategoryId = savedInstanceState?.getString("categoryId")
        categoriesReady = false
        gpsChoice = savedInstanceState?.getBoolean("gpsChoice")
            ?: appContainer().settingsRepository.get(user.id).gpsDefault
        pendingStart = savedInstanceState?.getBoolean("pendingStart") ?: false
        permissionInFlight = savedInstanceState?.getBoolean("permissionInFlight") ?: false
        navigatingToTimer = false
        listenNksDialog("activity.startWithoutGps") {
            gpsChoice = false
            updateGpsControl()
            startActivityEntry(false)
        }
        categoryPicker = ActivityCategoryPicker(binding.edtCategory) { selectedCategoryId = it }
        appContainer().categoryRepository.categories.asLiveData().observe(viewLifecycleOwner) { all ->
            categoryPicker?.submit(all.filter { it.userId == user.id }, selectedCategoryId)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                appContainer().categoryRepository.ensureCategories(user.id)
                categoriesReady = true
                updateGpsControl()
            } catch (error: CancellationException) { throw error } catch (error: Exception) { showNksDialog("Chưa đọc được danh mục", error.message.orEmpty(), NksDialogTone.WARNING) }
        }
        binding.btnManageCategories.setOnClickListener {
            if (rootNav().currentDestination?.id == R.id.activityCreateFragment)
                rootNav().navigate(R.id.activityCategoryListFragment)
        }
        updateGpsControl()
        binding.switchGps.setOnCheckedChangeListener { _, enabled ->
            if (!rendering) {
                gpsChoice = enabled
                // Chỉ hỏi quyền khi người dùng bật thủ công hoặc nhấn Bắt đầu.
                if (enabled && !hasLocationPermission()) askLocation(startAfter = false)
            }
        }
        binding.btnStartActivity.setOnClickListener { attemptStart() }
        vm.error.observe(viewLifecycleOwner) { binding.tilTitle.error = it }
        vm.activeActivity.observe(viewLifecycleOwner) { active ->
            if (active != null && active.userId == user.id && !navigatingToTimer) {
                navigatingToTimer = true
                if (active.gpsEnabled) {
                    try {
                        ContextCompat.startForegroundService(requireContext(),
                            Intent(requireContext(), LocationTrackingService::class.java).apply {
                                putExtra(LocationTrackingService.EXTRA_ACTIVITY_ID, active.id)
                            })
                    } catch (_: Exception) {
                        Toast.makeText(requireContext(), "Chưa khởi động được GPS. Kiểm tra quyền vị trí.", Toast.LENGTH_LONG).show()
                    }
                }
                rootNav().navigate(R.id.activityTrackingFragment)
            }
        }
    }

    private fun attemptStart() {
        if (vm.busy.value == true || permissionInFlight || navigatingToTimer || !categoriesReady) return
        if (!ValidationUi.show(
                binding.tilTitle to NksValidation.title(binding.edtTitle.text.toString()),
                binding.tilNote to NksValidation.note(binding.edtNote.text.toString())
            )) return
        if (gpsChoice && !hasLocationPermission()) {
            askLocation(startAfter = true)
            return
        }
        val manager = requireContext().getSystemService(LocationManager::class.java)
        if (gpsChoice && !LocationManagerCompat.isLocationEnabled(manager)) {
            confirmWithoutGps("Dịch vụ vị trí trên thiết bị đang tắt. Bạn có thể quay lại bật vị trí, hoặc tiếp tục không ghi hành trình GPS.")
            return
        }
        startActivityEntry(gpsChoice)
    }

    private fun askLocation(startAfter: Boolean) {
        if (permissionInFlight) return
        pendingStart = startAfter
        permissionInFlight = true
        updateGpsControl()
        requestLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun confirmWithoutGps(message: String) {
        showNksDialog("Tiếp tục không dùng GPS?", message, NksDialogTone.WARNING,
            "Tiếp tục", "Quay lại", "activity.startWithoutGps")
    }

    private fun startActivityEntry(gps: Boolean) {
        val user = userSessionOrLogin() ?: return
        val category = categoryPicker?.selected
        if (category == null) {
            showNksDialog("Chọn danh mục", "Vui lòng chọn một danh mục trước khi bắt đầu.")
            return
        }
        vm.start(userId = user.id, title = binding.edtTitle.text?.toString().orEmpty(),
            category = category.name, categoryId = category.id,
            note = binding.edtNote.text?.toString().orEmpty(), gpsEnabled = gps && hasLocationPermission())
    }

    private fun updateGpsControl() {
        rendering = true
        binding.switchGps.isChecked = gpsChoice
        rendering = false
        binding.switchGps.isEnabled = !permissionInFlight
        binding.btnStartActivity.isEnabled = vm.busy.value != true && !permissionInFlight && categoriesReady
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onDestroyView() {
        categoryPicker = null
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("categoryId", selectedCategoryId)
        outState.putBoolean("gpsChoice", gpsChoice)
        outState.putBoolean("pendingStart", pendingStart)
        outState.putBoolean("permissionInFlight", permissionInFlight)
        super.onSaveInstanceState(outState)
    }
}