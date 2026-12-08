package com.example.nhom03_nhatkyso.feature.user.moment

import com.example.nhom03_nhatkyso.core.validation.*

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserMomentFormBinding
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.example.nhom03_nhatkyso.domain.repository.getOrCreateDailyDiary
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class MomentFormFragment : BaseBindingFragment<FragmentUserMomentFormBinding>(
    R.layout.fragment_user_moment_form,
    FragmentUserMomentFormBinding::bind
) {
    private var sharingPicker: com.example.nhom03_nhatkyso.feature.user.sharing.SharingDraftPicker? = null
    private var saving = false
    private var original: MomentEntry? = null
    private var photoUri: String? = null
    private var mood = "Bình yên"
    private var date = 0L
    private var activityId: String? = null
    private var latitude: Double? = null
    private var longitude: Double? = null
    private var accuracyMeters: Float? = null
    private var pendingCameraFile: File? = null
    private var pendingCameraUri: Uri? = null
    private var locationToken: CancellationTokenSource? = null
    private var locationLoading = false

    private val chooseImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                requireContext().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Nội dung của nhà cung cấp có thể chỉ cho quyền tạm thời.
            }
            photoUri = uri.toString()
            if (view != null) showPhoto()
        }
    }
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && pendingCameraUri != null) {
            photoUri = pendingCameraUri.toString()
            if (view != null) showPhoto()
        } else {
            pendingCameraFile?.delete()
        }
        pendingCameraFile = null
        pendingCameraUri = null
    }
    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) loadLocation()
        else if (view != null) binding.tvLocationStatus.text =
            "Chưa cấp quyền vị trí. Chạm ‘Lấy lại vị trí’ để thử lại."
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val userId = appContainer().session?.id ?: "local"
        val id = savedInstanceState?.getString("savedMomentId") ?: arguments?.getString("momentId")
        original = id?.let { wanted ->
            appContainer().momentRepository.entries.value.firstOrNull {
                it.id == wanted && it.userId == userId && !it.isDeleted
            }
        }
        if (id != null && original == null) {
            showMessage("Không tìm thấy khoảnh khắc", "Ảnh có thể đã bị xóa.") {
                findNavController().popBackStack()
            }
            return
        }
        configureToolbar(binding.toolbar, if (original == null) "Thêm khoảnh khắc" else "Sửa khoảnh khắc")
        date = savedInstanceState?.getLong("date")?.takeIf { it > 0 }
            ?: original?.createdAt
                    ?: momentTimestamp(arguments?.getLong("day")?.takeIf { it > 0 })
        activityId = original?.activityId ?: arguments?.getString("activityId")
        photoUri = savedInstanceState?.getString("photoUri")
            ?: original?.photoUri ?: arguments?.getString("photoUri")
        mood = savedInstanceState?.getString("mood") ?: original?.mood ?: "Bình yên"
        latitude = if (savedInstanceState?.containsKey("latitude") == true)
            savedInstanceState.getDouble("latitude") else original?.latitude
        longitude = if (savedInstanceState?.containsKey("longitude") == true)
            savedInstanceState.getDouble("longitude") else original?.longitude
        accuracyMeters = if (savedInstanceState?.containsKey("accuracy") == true)
            savedInstanceState.getFloat("accuracy") else original?.accuracyMeters
        pendingCameraFile = savedInstanceState?.getString("cameraPath")?.let(::File)
        pendingCameraUri = savedInstanceState?.getString("cameraUri")?.let(Uri::parse)

        if (savedInstanceState == null) {
            binding.edtTitle.setText(original?.title.orEmpty())
            binding.edtNote.setText(original?.note.orEmpty())
            binding.edtPlace.setText(original?.place.orEmpty())
        }
        sharingPicker = com.example.nhom03_nhatkyso.feature.user.sharing.SharingDraftPicker(
            this, com.example.nhom03_nhatkyso.domain.model.SharedKind.MOMENT,
            original?.let { com.example.nhom03_nhatkyso.domain.model.SharedRef(
                com.example.nhom03_nhatkyso.domain.model.SharedKind.MOMENT, it.id) },
            savedInstanceState, binding.imgPhoto.parent.parent as android.widget.LinearLayout, 0)
        binding.tvDate.text = DateUtils.format(date, "HH:mm · dd/MM/yyyy")
        binding.btnSaveMoment.text = if (original == null) "Lưu khoảnh khắc" else "Lưu thay đổi"
        showPhoto()
        updateMood()
        showLocationStatus()
        binding.btnPickPhoto.setOnClickListener { showPhotoOptions() }
        binding.btnRefreshLocation.setOnClickListener { ensureLocationPermission() }
        listOf(binding.btnHappy, binding.btnCalm, binding.btnExcited,
            binding.btnTired, binding.btnSad, binding.btnAnxious).forEach { button ->
            button.setOnClickListener { mood = button.text.toString(); updateMood() }
        }
        if (original == null && latitude == null && savedInstanceState == null) ensureLocationPermission()
        ValidationUi.watch(binding.tilTitle, NksValidation.TITLE_MAX, NksValidation::title)
        binding.btnSaveMoment.setOnClickListener {
            if (saving) return@setOnClickListener
            val title = binding.edtTitle.text?.toString()?.trim().orEmpty()
            val photo = photoUri
            binding.tilTitle.error = NksValidation.title(title)
            if (binding.tilTitle.error != null) return@setOnClickListener
            val savedNote = binding.edtNote.text?.toString().orEmpty()
            val savedPlace = binding.edtPlace.text?.toString().orEmpty()
            val error = listOf(NksValidation.note(savedNote), NksValidation.place(savedPlace),
                NksValidation.day(date), NksValidation.mood(mood),
                NksValidation.location(latitude, longitude, accuracyMeters)).firstOrNull { it != null }
            if (error != null) { showMessage("Kiểm tra dữ liệu", error); return@setOnClickListener }
            if (photo.isNullOrBlank()) {
                showMessage("Chưa có ảnh", "Hãy chụp hoặc chọn một ảnh.")
                return@setOnClickListener
            }
            if (locationLoading) {
                showMessage("Đang lấy vị trí", "Chờ GPS hoàn tất hoặc thử lại khi chưa có tín hiệu.")
                return@setOnClickListener
            }
            val snapshotMood = mood
            val snapshotLat = latitude
            val snapshotLng = longitude
            val snapshotAccuracy = accuracyMeters
            val ctx = requireContext().applicationContext
            var contentSaved = false
            saving = true
            binding.btnSaveMoment.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    if (photo != original?.photoUri) ImageValidation.check(ctx, photo)
                    activityId?.let { linkedId ->
                        require(appContainer().activityRepository.entries.value.any {
                            it.id == linkedId && it.userId == userId && !it.isDeleted
                        }) { "Hoạt động liên kết không còn tồn tại hoặc không thuộc tài khoản này." }
                    }
                    val diaryId = original?.diaryId ?: appContainer().diaryRepository
                        .getOrCreateDailyDiary(userId, date).id
                    val saved = MomentEntry(
                        id = original?.id ?: UUID.randomUUID().toString(),
                        userId = userId,
                        diaryId = diaryId,
                        title = title,
                        note = savedNote.trim(),
                        photoUri = photo,
                        createdAt = date,
                        isDeleted = false,
                        mood = snapshotMood,
                        isFavorite = original?.isFavorite ?: false,
                        place = savedPlace.trim(),
                        activityId = activityId,
                        latitude = snapshotLat,
                        longitude = snapshotLng,
                        accuracyMeters = snapshotAccuracy
                    )
                    appContainer().momentRepository.save(saved)
                    contentSaved = true
                    original = saved
                    sharingPicker?.apply(com.example.nhom03_nhatkyso.domain.model.SharedRef(
                        com.example.nhom03_nhatkyso.domain.model.SharedKind.MOMENT, saved.id))
                    findNavController().popBackStack()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    binding.btnSaveMoment.isEnabled = true
                    showMessage(if (contentSaved) "Đã lưu ảnh; chưa cập nhật chia sẻ" else "Chưa lưu được", error.message ?: "Vui lòng thử lại.")
                } finally {
                    saving = false
                    if (this@MomentFormFragment.view != null) binding.btnSaveMoment.isEnabled = true
                }
            }
        }
        com.example.nhom03_nhatkyso.feature.user.ai.AiEntryPoints.moment(
            this, binding.edtNote, binding.edtTitle, binding.edtNote
        ) { photoUri }

    }

    private fun showPhotoOptions() {
        MomentPhotoSourceDialog.show(this,
            onCamera = {
                try {
                    val (file, uri) = MomentPhotoFile.create(requireContext())
                    pendingCameraFile = file
                    pendingCameraUri = uri
                    takePicture.launch(uri)
                } catch (error: Exception) {
                    pendingCameraFile?.delete()
                    showMessage("Không mở được camera", error.message ?: "Vui lòng thử lại.")
                }
            },
            onGallery = { chooseImage.launch(arrayOf("image/*")) }
        )
    }

    private fun ensureLocationPermission() {
        val context = requireContext()
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            loadLocation()
        } else {
            requestLocation.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        }
    }

    private fun loadLocation() {
        if (view == null) return
        locationLoading = true
        binding.tvLocationStatus.text = "Đang lấy vị trí hiện tại…"
        val client = LocationServices.getFusedLocationProviderClient(requireContext())
        locationToken?.cancel()
        val token = CancellationTokenSource()
        locationToken = token
        try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(10_000L)
                .setDurationMillis(15_000L)
                .build()
            client.getCurrentLocation(request, token.token)
                .addOnSuccessListener { fix ->
                    if (view == null || locationToken !== token) return@addOnSuccessListener
                    if (fix != null) acceptLocation(fix)
                    else client.lastLocation
                        .addOnSuccessListener { last ->
                            if (view == null || locationToken !== token) return@addOnSuccessListener
                            if (last != null && System.currentTimeMillis() - last.time < 60_000L)
                                acceptLocation(last)
                            else {
                                locationLoading = false
                                binding.tvLocationStatus.text =
                                    "Chưa có tín hiệu vị trí. Bật Vị trí trên điện thoại rồi thử lại."
                            }
                        }
                        .addOnFailureListener {
                            if (view == null || locationToken !== token) return@addOnFailureListener
                            locationLoading = false
                            binding.tvLocationStatus.text = "Chưa lấy được vị trí."
                        }
                }
                .addOnFailureListener {
                    if (view == null || locationToken !== token) return@addOnFailureListener
                    locationLoading = false
                    binding.tvLocationStatus.text =
                        "Không lấy được vị trí. Kiểm tra GPS và thử lại."
                }
        } catch (_: SecurityException) {
            locationLoading = false
            binding.tvLocationStatus.text = "Ứng dụng chưa được cấp quyền vị trí."
        }
    }

    private fun acceptLocation(fix: Location) {
        locationLoading = false
        val age = (android.os.SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000L
        val error = NksValidation.location(fix.latitude, fix.longitude, if (fix.hasAccuracy()) fix.accuracy else null)
        if (error != null || age !in 0L..60_000L) {
            binding.tvLocationStatus.text = error ?: "Vị trí đã cũ. Hãy lấy lại vị trí."
            return
        }
        latitude = fix.latitude
        longitude = fix.longitude
        accuracyMeters = fix.accuracy
        val coordinate = String.format(Locale.US, "%.6f, %.6f", fix.latitude, fix.longitude)
        val current = binding.edtPlace.text?.toString().orEmpty()
        if (current.isBlank() || current.startsWith("Tọa độ:")) {
            binding.edtPlace.setText("Tọa độ: $coordinate")
        }
        showLocationStatus()
    }

    private fun showLocationStatus() {
        binding.tvLocationStatus.text = if (latitude != null && longitude != null) {
            "Đã lấy GPS: ${String.format(Locale.US, "%.6f, %.6f", latitude, longitude)} · sai số ±${accuracyMeters?.toInt() ?: 0} m"
        } else "Chưa có vị trí · ứng dụng sẽ tự lấy GPS khi tạo khoảnh khắc."
    }

    private fun showPhoto() {
        binding.imgPhoto.isVisible = photoUri != null
        binding.tvPhotoHint.isVisible = photoUri == null
        binding.btnPickPhoto.text = if (photoUri == null) "Chụp hoặc chọn ảnh" else "Đổi ảnh"
        photoUri?.let { ImageValidation.preview(viewLifecycleOwner, binding.imgPhoto, it) }
    }

    private fun updateMood() {
        listOf(binding.btnHappy, binding.btnCalm, binding.btnExcited,
            binding.btnTired, binding.btnSad, binding.btnAnxious).forEach {
            MoodPalette.decorate(it, it.text.toString() == mood)
        }
    }

    private fun momentTimestamp(day: Long?): Long {
        val now = System.currentTimeMillis()
        if (day == null || DateUtils.sameDay(day, now)) return now
        val current = Calendar.getInstance()
        return Calendar.getInstance().apply {
            timeInMillis = day
            set(Calendar.HOUR_OF_DAY, current.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, current.get(Calendar.MINUTE))
            set(Calendar.SECOND, current.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    override fun onSaveInstanceState(outState: Bundle) {
        sharingPicker?.save(outState)
        original?.let { outState.putString("savedMomentId", it.id) }
        outState.putString("photoUri", photoUri)
        outState.putString("mood", mood)
        outState.putLong("date", date)
        latitude?.let { outState.putDouble("latitude", it) }
        longitude?.let { outState.putDouble("longitude", it) }
        accuracyMeters?.let { outState.putFloat("accuracy", it) }
        outState.putString("cameraPath", pendingCameraFile?.absolutePath)
        outState.putString("cameraUri", pendingCameraUri?.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        locationToken?.cancel()
        locationToken = null
        locationLoading = false
        super.onDestroyView()
    }
}