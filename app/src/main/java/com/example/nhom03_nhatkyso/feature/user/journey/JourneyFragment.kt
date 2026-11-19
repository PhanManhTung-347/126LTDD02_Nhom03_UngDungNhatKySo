package com.example.nhom03_nhatkyso.feature.user.journey

import com.example.nhom03_nhatkyso.feature.user.activity.addActivitySummary
import com.example.nhom03_nhatkyso.feature.user.activity.displayCategory
import com.example.nhom03_nhatkyso.feature.user.activity.openActivityDetails
import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import android.Manifest
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.asLiveData
import androidx.navigation.fragment.findNavController
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserJourneyBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.textview.MaterialTextView
import java.util.Calendar
import java.util.Locale

class JourneyFragment : BaseBindingFragment<FragmentUserJourneyBinding>(
    R.layout.fragment_user_journey,
    FragmentUserJourneyBinding::bind
) {
    private var selectedDay = System.currentTimeMillis()
    private var selectedActivityId: String? = null
    private var pickedDate = false
    private var googleMap: GoogleMap? = null
    private var renderedMapKey: String? = null
    private var renderPending = false
    private var pointsIndexSource: List<ActivityLocationPoint>? = null
    private var pointsByActivity: Map<String, List<ActivityLocationPoint>> = emptyMap()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedDay = savedInstanceState?.getLong("selectedDay")?.takeIf { it > 0 }
            ?: arguments?.getLong("day")?.takeIf { it > 0 }
                    ?: System.currentTimeMillis()
        selectedActivityId = savedInstanceState?.getString("selectedActivityId")
            ?: arguments?.getString("activityId")
        pickedDate = savedInstanceState?.getBoolean("pickedDate")
            ?: (arguments?.containsKey("day") == true)
        configureToolbar(binding.toolbar, "Bản đồ", back = false, large = true,
            white = true, action = R.drawable.ic_nks_calendar,
            actionDescription = "Chọn ngày hành trình") { showDatePicker() }
        bindNotificationBell(binding.toolbar)
        binding.btnDate.setOnClickListener { showDatePicker() }
        if (hasMapsKey()) {
            prepareStreetMap()
        } else {
            binding.mapContainer.isVisible = false
            binding.mapLoading.isVisible = false
            binding.mapTitle.isVisible = false
            binding.btnRecenterMap.isVisible = false
            binding.routePreview.isVisible = true
        }
        binding.btnRecenterMap.setOnClickListener {
            currentSelected()?.let { activity -> focusRoute(pointsOf(activity)) }
        }
        binding.btnDiary.setOnClickListener {
            findNavController().navigate(R.id.userDiaryListFragment)
        }
        binding.btnOpenMap.setOnClickListener {
            val selected = currentSelected() ?: return@setOnClickListener
            val last = pointsOf(selected).lastOrNull() ?: return@setOnClickListener
            val coordinate = "${last.latitude},${last.longitude}"
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$coordinate")))
            } catch (_: ActivityNotFoundException) {
                showMessage("Không có ứng dụng bản đồ", "Điểm cuối: $coordinate")
            }
        }
        binding.btnAddMoment.setOnClickListener {
            val activity = currentSelected() ?: return@setOnClickListener
            rootNav().navigate(R.id.momentFormFragment, bundleOf(
                "activityId" to activity.id, "day" to selectedDay
            ))
        }
        appContainer().activityRepository.entries.asLiveData().observe(viewLifecycleOwner) { scheduleRender() }
        appContainer().activityLocationRepository.points.asLiveData().observe(viewLifecycleOwner) { scheduleRender() }
        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { scheduleRender() }
        appContainer().diaryRepository.entries.asLiveData().observe(viewLifecycleOwner) { scheduleRender() }
        scheduleRender()
    }

    private fun hasMapsKey(): Boolean {
        val context = requireContext()
        val metadata = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData
        val key = metadata?.getString("com.google.android.geo.API_KEY").orEmpty()
        return key.isNotBlank() && key != "DEFAULT_API_KEY"
    }

    private fun prepareStreetMap() {
        // Cho nội dung danh sách lên màn hình trước khi khởi tạo Google Map.
        binding.mapLoading.isVisible = true
        binding.mapContainer.post {
            if (this@JourneyFragment.view == null || childFragmentManager.isStateSaved) return@post
            val existing = childFragmentManager.findFragmentById(R.id.mapContainer)
                    as? SupportMapFragment
            if (existing != null) {
                attachMap(existing)
            } else {
                val fragment = SupportMapFragment.newInstance()
                childFragmentManager.beginTransaction()
                    .replace(R.id.mapContainer, fragment)
                    .runOnCommit { if (this@JourneyFragment.view != null) attachMap(fragment) }
                    .commit()
            }
        }
    }

    private fun attachMap(fragment: SupportMapFragment) {
        fragment.getMapAsync { map ->
            if (view == null) return@getMapAsync
            googleMap = map
            renderedMapKey = null
            // Tile có thể còn tải qua mạng; thao tác trên danh sách vẫn hoạt động.
            map.uiSettings.isMapToolbarEnabled = false
            map.uiSettings.isCompassEnabled = true
            map.uiSettings.isZoomControlsEnabled = false
            try {
                map.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(), R.raw.map_nks_light))
            } catch (_: Exception) { }
            map.setOnMarkerClickListener { marker ->
                val momentId = marker.tag as? String
                if (momentId != null) {
                    rootNav().navigate(R.id.momentDetailFragment, bundleOf("momentId" to momentId))
                    true
                } else false
            }
            binding.mapLoading.text = "Đang tải nền bản đồ…"
            map.setOnMapLoadedCallback {
                if (view != null && googleMap === map) binding.mapLoading.isVisible = false
            }
            // Tile lỗi mạng có thể không phát callback; không che bản đồ mãi.
            binding.mapLoading.postDelayed({
                if (view != null && googleMap === map) binding.mapLoading.isVisible = false
            }, 2500L)
            scheduleRender()
        }
    }

    private fun scheduleRender() {
        if (view == null || renderPending) return
        renderPending = true
        binding.root.post {
            renderPending = false
            if (view != null) render()
        }
    }

    private fun userId() = appContainer().session?.id ?: "local"
    private fun allPoints() = appContainer().activityLocationRepository.points.value
    private fun pointsOf(activity: ActivityEntry): List<ActivityLocationPoint> {
        val source = allPoints()
        if (pointsIndexSource !== source) {
            pointsIndexSource = source
            pointsByActivity = source.asSequence().filter {
                it.userId == userId() && it.accuracyMeters in 0f..100f &&
                        it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
            }.groupBy { it.activityId }.mapValues { (_, value) -> value.sortedBy { it.recordedAt } }
        }
        return pointsByActivity[activity.id].orEmpty()
    }

    private fun completedActivities(): List<ActivityEntry> =
        appContainer().activityRepository.entries.value.filter { activity ->
            activity.userId == userId() && !activity.isDeleted && activity.endedAt != null
        }.sortedByDescending { it.startedAt }

    private fun availableRoutes() = completedActivities().filter { DateUtils.sameDay(it.startedAt, selectedDay) }

    private fun currentSelected(): ActivityEntry? = availableRoutes().firstOrNull {
        it.id == selectedActivityId
    } ?: availableRoutes().firstOrNull()

    private fun render() {
        if (view == null) return
        val completed = completedActivities()
        if (!pickedDate) {
            completed.firstOrNull()?.let { latest ->
                if (!DateUtils.sameDay(selectedDay, latest.startedAt)) selectedActivityId = null
                selectedDay = latest.startedAt
            }
        }
        binding.tvDate.text = if (DateUtils.sameDay(selectedDay, System.currentTimeMillis())) {
            "Hôm nay · ${DateUtils.format(selectedDay, "dd/MM/yyyy")}"
        } else DateUtils.format(selectedDay, "EEEE · dd/MM/yyyy")
        val dayRoutes = completed.filter { DateUtils.sameDay(it.startedAt, selectedDay) }
        val selected = dayRoutes.firstOrNull { it.id == selectedActivityId } ?: dayRoutes.firstOrNull()
        binding.routeContent.isVisible = selected != null
        binding.emptyState.isVisible = selected == null
        if (selected == null) {
            googleMap?.clear()
            renderedMapKey = null
            renderEmpty()
            return
        }
        selectedActivityId = selected.id
        val route = pointsOf(selected)
        val photos = appContainer().momentRepository.entries.value
            .filter { it.userId == userId() && !it.isDeleted && it.activityId == selected.id }
            .sortedBy { it.createdAt }
        binding.mapCard.isVisible = route.isNotEmpty()
        binding.btnOpenMap.isVisible = route.isNotEmpty()
        if (binding.routePreview.isVisible) binding.routePreview.setRoute(route, emptyList())
        else if (route.isNotEmpty()) renderMap(selected, route, photos)
        renderCover(selected, photos)
        val distance = distanceMeters(route)
        val timeRange = "${DateUtils.format(selected.startedAt, "HH:mm")} – " +
                DateUtils.format(selected.endedAt ?: selected.startedAt, "HH:mm")
        val gpsSummary = when (route.size) {
            0 -> if (selected.gpsEnabled) "Chưa ghi được điểm GPS" else "Hoạt động không bật GPS"
            1 -> "1 điểm GPS · Cần thêm điểm để vẽ tuyến"
            else -> "${route.size} điểm GPS · ${String.format(Locale.ROOT, "%.2f", distance / 1000f)} km"
        }
        binding.tvRouteActivity.text = selected.title
        binding.tvRouteSummary.text = "$timeRange · $gpsSummary"
        renderRoutes(dayRoutes, selected.id)
        renderMoments(photos)
    }

    private fun renderMap(
        activity: ActivityEntry,
        route: List<ActivityLocationPoint>,
        moments: List<MomentEntry>
    ) {
        val map = googleMap ?: return
        val key = buildString {
            append(activity.id)
            route.forEach { append("|${it.latitude},${it.longitude},${it.recordedAt}") }
            moments.forEach { append("|${it.id},${it.latitude},${it.longitude},${it.photoUri}") }
        }
        if (key == renderedMapKey) return
        renderedMapKey = key
        map.clear()
        val coords = route.map { LatLng(it.latitude, it.longitude) }
        if (coords.isEmpty()) return
        if (coords.distinct().size >= 2) {
            map.addPolyline(PolylineOptions().addAll(coords)
                .width(dp(10).toFloat()).color(Color.WHITE).zIndex(1f))
            map.addPolyline(PolylineOptions().addAll(coords)
                .width(dp(5).toFloat())
                .color(ContextCompat.getColor(requireContext(), R.color.nks_accent))
                .zIndex(2f))
        }
        map.addMarker(MarkerOptions().position(coords.first())
            .title("Bắt đầu: ${activity.title}")
            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)))
        if (coords.distinct().size >= 2) {
            map.addMarker(MarkerOptions().position(coords.last())
                .title("Kết thúc: ${activity.title}")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)))
        }
        moments.filter { it.latitude != null && it.longitude != null &&
                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
            .forEach { moment ->
                val marker = MarkerOptions()
                    .position(LatLng(moment.latitude!!, moment.longitude!!))
                    .title(moment.title)
                    .anchor(0.5f, 1f)
                    .zIndex(10f)
                marker.icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET))
                val placed = map.addMarker(marker)
                placed?.tag = moment.id
                if (placed != null) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val thumbnail = decodeThumbnail(moment.photoUri, 160) ?: return@launch
                        try {
                            if (view != null && googleMap === map && renderedMapKey == key) {
                                placed.setIcon(photoMarkerIcon(thumbnail))
                            }
                        } finally { thumbnail.recycle() }
                    }
                }
            }
        focusRoute(route)
    }

    private fun focusRoute(route: List<ActivityLocationPoint>) {
        val map = googleMap ?: return
        val coords = route.map { LatLng(it.latitude, it.longitude) }
        if (coords.isEmpty()) return
        binding.mapContainer.post {
            if (view == null || googleMap !== map) return@post
            if (coords.distinct().size < 2) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(coords.first(), 16f))
            } else {
                val bounds = LatLngBounds.builder().apply {
                    coords.forEach { include(it) }
                }.build()
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, dp(48)))
            }
        }
    }

    private suspend fun decodeThumbnail(uriString: String, maxSize: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val resolver = requireContext().applicationContext.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sample = 1
                while (bounds.outWidth / sample > maxSize * 2 ||
                    bounds.outHeight / sample > maxSize * 2) sample *= 2
                resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null,
                        BitmapFactory.Options().apply { inSampleSize = sample })
                }
            } catch (_: Exception) { null }
        }

    private fun photoMarkerIcon(source: Bitmap): BitmapDescriptor {
        val size = dp(60)
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val border = RectF(0f, 0f, size.toFloat(), size.toFloat())
        paint.color = Color.WHITE
        canvas.drawRoundRect(border, dp(12).toFloat(), dp(12).toFloat(), paint)
        val inset = dp(3).toFloat()
        val imageBox = RectF(inset, inset, size - inset, size - inset)
        canvas.save()
        canvas.clipPath(Path().apply {
            addRoundRect(imageBox, dp(10).toFloat(), dp(10).toFloat(), Path.Direction.CW)
        })
        val side = minOf(source.width, source.height)
        val crop = Rect((source.width - side) / 2, (source.height - side) / 2,
            (source.width + side) / 2, (source.height + side) / 2)
        canvas.drawBitmap(source, crop, imageBox, paint)
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2).toFloat()
        paint.color = ContextCompat.getColor(requireContext(), R.color.nks_accent)
        canvas.drawRoundRect(border, dp(12).toFloat(), dp(12).toFloat(), paint)
        return BitmapDescriptorFactory.fromBitmap(result)
    }

    private fun renderCover(activity: ActivityEntry, photos: List<MomentEntry>) {
        val cover = photos.firstOrNull { it.isFavorite } ?: photos.lastOrNull()
        val diary = if (cover == null) appContainer().diaryRepository.entries.value
            .filter { it.userId == userId() && !it.isDeleted && !it.isDraft &&
                    DateUtils.sameDay(it.createdAt, activity.startedAt) && it.photoUris.isNotEmpty() }
            .maxByOrNull { it.updatedAt } else null
        val photoUri = cover?.photoUri ?: diary?.photoUris?.firstOrNull()
        binding.coverCard.isVisible = photoUri != null
        if (photoUri == null) {
            binding.imgCover.tag = null
            binding.imgCover.setImageDrawable(null)
            binding.coverCard.setOnClickListener(null)
            return
        }
        loadPhoto(binding.imgCover, photoUri)
        binding.tvCoverLabel.text = if (cover != null) "KHOẢNH KHẮC ĐẠI DIỆN"
        else "ẢNH NHẬT KÝ CÙNG NGÀY"
        binding.tvCoverTitle.text = cover?.title ?: diary?.title?.ifBlank {
            "Một ngày đáng nhớ"
        }.orEmpty()
        binding.tvCoverMeta.text =
            "${DateUtils.format(cover?.createdAt ?: diary?.createdAt ?: activity.startedAt, "HH:mm · dd/MM/yyyy")} · Chạm để xem ảnh"
        binding.imgCover.contentDescription = "Ảnh đại diện hành trình: ${binding.tvCoverTitle.text}"
        binding.coverCard.setOnClickListener {
            if (cover != null) rootNav().navigate(R.id.momentDetailFragment,
                bundleOf("momentId" to cover.id))
            else if (diary != null) rootNav().navigate(R.id.diaryDetailFragment,
                bundleOf("entryId" to diary.id))
        }
    }

    private fun loadPhoto(image: ImageView, uriString: String) {
        if (image.tag == uriString) return
        image.tag = uriString
        image.setImageResource(R.drawable.nks_lake)
        viewLifecycleOwner.lifecycleScope.launch {
            val thumbnail = decodeThumbnail(uriString, 600) ?: return@launch
            if (view != null && image.tag == uriString) image.setImageBitmap(thumbnail)
            else thumbnail.recycle()
        }
    }

    private fun renderEmpty() {
        val context = requireContext()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        binding.tvEmptyTitle.text = if (granted) "Chưa có hành trình" else "Chưa bật quyền vị trí"
        binding.tvEmptyBody.text = if (granted)
            "Bật GPS khi bắt đầu hoạt động. Lộ trình sẽ xuất hiện tại đây."
        else "Cho phép vị trí để ghi lại những nơi bạn đi qua trong hoạt động."
        binding.btnEmptyAction.text = if (granted) "Bắt đầu hoạt động" else "Mở cài đặt quyền"
        binding.btnEmptyAction.setOnClickListener {
            if (granted) {
                val active = appContainer().activityRepository.entries.value.firstOrNull {
                    it.userId == userId() && !it.isDeleted && it.endedAt == null
                }
                rootNav().navigate(if (active == null) R.id.activityCreateFragment
                else R.id.activityTrackingFragment)
            } else {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${requireContext().packageName}")))
            }
        }
    }

    private fun renderRoutes(routes: List<ActivityEntry>, selectedId: String) {
        val categories = appContainer().categoryRepository.categories.value.filter { it.userId == userId() }
        binding.journeyList.removeAllViews()
        routes.forEach { activity ->
            val category = activity.displayCategory(categories)
            val subtitle = "${DateUtils.format(activity.startedAt, "HH:mm")} · " +
                    "${pointsOf(activity).size} điểm GPS · ${category?.name ?: activity.category}"
            binding.journeyList.addActivitySummary(layoutInflater, activity, subtitle, category,
                selected = activity.id == selectedId, onDetail = { openActivityDetails(activity.id) }) {
                selectedActivityId = activity.id
                render()
            }
        }
    }

    private fun renderMoments(photos: List<MomentEntry>) {
        binding.tvNoMoments.isVisible = photos.isEmpty()
        binding.momentList.removeAllViews()
        photos.forEach { moment ->
            val context = requireContext()
            val card = MaterialCardView(context).apply {
                radius = dp(16).toFloat()
                strokeWidth = dp(1)
                strokeColor = ContextCompat.getColor(context, R.color.nks_line)
                cardElevation = 0f
                setCardBackgroundColor(ContextCompat.getColor(context, R.color.nks_white))
                isClickable = true
                setOnClickListener {
                    rootNav().navigate(R.id.momentDetailFragment,
                        bundleOf("momentId" to moment.id))
                }
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(8), dp(14), dp(8))
            }
            row.addView(ShapeableImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                shapeAppearanceModel = ShapeAppearanceModel.builder()
                    .setAllCornerSizes(dp(12).toFloat()).build()
                contentDescription = "Ảnh ${moment.title}"
                loadPhoto(this, moment.photoUri)
            }, LinearLayout.LayoutParams(dp(64), dp(64)))
            val text = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
            }
            text.addView(MaterialTextView(context).apply {
                this.text = moment.title
                setTextAppearance(R.style.TextAppearance_Nks_Label)
            })
            text.addView(MaterialTextView(context).apply {
                this.text = "${DateUtils.format(moment.createdAt, "HH:mm")} · ${moment.mood}"
                setTextAppearance(R.style.TextAppearance_Nks_Caption)
                setTextColor(ContextCompat.getColor(context, R.color.nks_secondary))
            })
            row.addView(text)
            card.addView(row)
            binding.momentList.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply { timeInMillis = selectedDay }
        DatePickerDialog(requireContext(), { _, year, month, day ->
            calendar.set(year, month, day, 12, 0, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            selectedDay = calendar.timeInMillis
            selectedActivityId = null
            pickedDate = true
            render()
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun distanceMeters(route: List<ActivityLocationPoint>): Float {
        val result = FloatArray(1)
        var total = 0f
        route.zipWithNext().forEach { (a, b) ->
            Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, result)
            total += result[0]
        }
        return total
    }

    override fun onResume() {
        super.onResume()
        if (view != null) render()
    }

    override fun onDestroyView() {
        googleMap = null
        renderedMapKey = null
        pointsIndexSource = null
        pointsByActivity = emptyMap()
        renderPending = false
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("selectedDay", selectedDay)
        outState.putString("selectedActivityId", selectedActivityId)
        outState.putBoolean("pickedDate", pickedDate)
        super.onSaveInstanceState(outState)
    }
}