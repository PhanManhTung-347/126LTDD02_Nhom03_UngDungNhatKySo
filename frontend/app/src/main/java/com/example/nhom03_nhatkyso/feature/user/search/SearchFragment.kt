package com.example.nhom03_nhatkyso.feature.user.search

import com.example.nhom03_nhatkyso.core.validation.NksValidation

import android.app.DatePickerDialog
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.asLiveData
import com.example.nhom03_nhatkyso.R
import androidx.appcompat.content.res.AppCompatResources
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.DialogSearchFilterBinding
import com.example.nhom03_nhatkyso.databinding.FragmentUserSearchBinding
import com.example.nhom03_nhatkyso.databinding.ViewSearchResultBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import org.json.JSONArray
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

class SearchFragment : BaseBindingFragment<FragmentUserSearchBinding>(
    R.layout.fragment_user_search, FragmentUserSearchBinding::bind
) {
    private enum class Kind { DIARY, ACTIVITY, MOMENT }
    private enum class Period { ALL, TODAY, WEEK, MONTH, CUSTOM }

    private data class Hit(
        val id: String, val kind: Kind, val title: String,
        val subtitle: String, val terms: String, val time: Long,
        val photo: String? = null, val mood: String? = null,
        val category: String? = null
    )

    private var selectedKind: Kind? = null
    private var period = Period.ALL
    private var startDate = 0L
    private var endDate = 0L
    private var selectedMood: String? = null
    private var selectedCategory: String? = null
    private var currentHits: List<Hit> = emptyList()
    private var filterDialog: BottomSheetDialog? = null

    private val userId get() = appContainer().session?.id ?: "local"
    private val prefs get() = requireContext().getSharedPreferences("search_$userId", 0)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Tìm kiếm", action = R.drawable.ic_nks_filter,
            actionDescription = "Bộ lọc tìm kiếm") { showFilters() }
        binding.toolbar.root.setBackgroundResource(R.color.nks_search_background)

        if (savedInstanceState != null) {
            selectedKind = savedInstanceState.getString("kind")?.let { runCatching { Kind.valueOf(it) }.getOrNull() }
            period = savedInstanceState.getString("period")?.let { runCatching { Period.valueOf(it) }.getOrDefault(Period.ALL) } ?: Period.ALL
            startDate = savedInstanceState.getLong("start")
            endDate = savedInstanceState.getLong("end")
            selectedMood = savedInstanceState.getString("mood")
            selectedCategory = savedInstanceState.getString("category")
            binding.edtSearch.setText(savedInstanceState.getString("query").orEmpty())
        }
        binding.btnOpenFilters.setOnClickListener { showFilters() }
        binding.btnClearHistory.setOnClickListener {
            prefs.edit().remove("recent").apply()
            render()
        }
        binding.edtSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = render()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        binding.edtSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                remember(binding.edtSearch.text?.toString().orEmpty())
                render()
                true
            } else false
        }
        val chips = mapOf(
            binding.chipAll to null, binding.chipDiary to Kind.DIARY,
            binding.chipActivity to Kind.ACTIVITY, binding.chipMoment to Kind.MOMENT
        )
        chips.forEach { (chip, kind) ->
            chip.setOnClickListener { selectedKind = kind; render() }
        }
        appContainer().diaryRepository.entries.asLiveData().observe(viewLifecycleOwner) { render() }
        appContainer().activityRepository.entries.asLiveData().observe(viewLifecycleOwner) { render() }
        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { render() }
        appContainer().categoryRepository.categories.asLiveData().observe(viewLifecycleOwner) { render() }
        render()
    }

    private fun allHits(): List<Hit> {
        val container = appContainer()
        val diaries = container.diaryRepository.entries.value.asSequence()
            .filter { it.userId == userId && !it.isDeleted && !it.isDraft }
            .map { Hit(it.id, Kind.DIARY, it.title, "Nhật ký · ${DateUtils.format(it.createdAt, "dd/MM/yyyy")}",
                "${it.title} ${it.content} ${it.mood.orEmpty()}", it.createdAt,
                it.photoUris.firstOrNull(), it.mood) }
        val activities = container.activityRepository.entries.value.asSequence()
            .filter { it.userId == userId && !it.isDeleted && it.endedAt != null }
            .map { Hit(it.id, Kind.ACTIVITY, it.title,
                "Hoạt động · ${DateUtils.format(it.startedAt, "dd/MM/yyyy · HH:mm")}",
                "${it.title} ${it.note} ${it.category}", it.startedAt, category = it.category) }
        val moments = container.momentRepository.entries.value.asSequence()
            .filter { it.userId == userId && !it.isDeleted }
            .map { Hit(it.id, Kind.MOMENT, it.title,
                "Khoảnh khắc · ${DateUtils.format(it.createdAt, "dd/MM/yyyy · HH:mm")}" +
                        it.place.takeIf(String::isNotBlank)?.let { place -> " · $place" }.orEmpty(),
                "${it.title} ${it.note} ${it.place} ${it.mood}", it.createdAt, it.photoUri, it.mood) }
        return (diaries + activities + moments).sortedByDescending { it.time }.toList()
    }

    private fun categoryNames(): List<String> = appContainer().categoryRepository.categories.value
        .filter { it.userId == userId }.map { it.name }.ifEmpty {
            com.example.nhom03_nhatkyso.domain.model.CategoryRules.defaults(userId).map { it.name }
        }

    private fun render() {
        if (!isAdded || view == null) return
        if (selectedCategory != null && selectedCategory !in categoryNames()) selectedCategory = null
        val query = binding.edtSearch.text?.toString()?.trim().orEmpty()
        val queryError = NksValidation.text(query, "Từ khóa", 200)
        binding.edtSearch.error = queryError
        if (queryError != null) {
            currentHits = emptyList()
            binding.resultList.removeAllViews()
            binding.historySection.isVisible = false
            binding.resultsSection.isVisible = true
            binding.tvResultCount.text = queryError
            binding.tvEmpty.isVisible = false
            return
        }
        val hasFilter = selectedKind != null || period != Period.ALL ||
                selectedMood != null || selectedCategory != null
        val showResults = query.isNotEmpty() || hasFilter
        binding.historySection.isVisible = !showResults
        binding.resultsSection.isVisible = showResults
        binding.chipAll.isChecked = selectedKind == null
        binding.chipDiary.isChecked = selectedKind == Kind.DIARY
        binding.chipActivity.isChecked = selectedKind == Kind.ACTIVITY
        binding.chipMoment.isChecked = selectedKind == Kind.MOMENT
        binding.tvFilterCount.isVisible = hasFilter
        binding.tvFilterCount.text = "Đang lọc"
        if (!showResults) {
            renderHistory()
            return
        }
        val normalizedQuery = normalize(query)
        currentHits = allHits().filter { hit ->
            (selectedKind == null || hit.kind == selectedKind) &&
                    (normalizedQuery.isEmpty() || normalize(hit.terms).contains(normalizedQuery)) &&
                    withinPeriod(hit.time) &&
                    (selectedMood == null || hit.kind == Kind.ACTIVITY || hit.mood == selectedMood) &&
                    (selectedCategory == null || hit.kind != Kind.ACTIVITY || hit.category == selectedCategory)
        }
        binding.tvResultCount.text = if (query.isEmpty()) "${currentHits.size} kết quả"
        else "${currentHits.size} kết quả cho “$query”"
        binding.tvEmpty.isVisible = currentHits.isEmpty()
        binding.resultList.removeAllViews()
        currentHits.forEach { hit ->
            val row = ViewSearchResultBinding.inflate(layoutInflater, binding.resultList, false)
            row.tvType.text = when (hit.kind) {
                Kind.DIARY -> "NHẬT KÝ"
                Kind.ACTIVITY -> "HOẠT ĐỘNG"
                Kind.MOMENT -> "KHOẢNH KHẮC"
            }
            row.tvTitle.text = hit.title
            row.tvSubtitle.text = hit.subtitle
            row.imgCover.isVisible = hit.photo != null
            if (hit.photo != null) {
                try {
                    row.imgCover.setImageURI(Uri.parse(hit.photo))
                } catch (_: SecurityException) {
                    row.imgCover.isVisible = false
                }
                row.imgCover.contentDescription = "Ảnh ${hit.title}"
            }
            row.root.setOnClickListener { openHit(hit) }
            binding.resultList.addView(row.root, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(12)
            })
        }
    }

    private fun renderHistory() {
        val terms = recentTerms()
        binding.tvHistoryEmpty.isVisible = terms.isEmpty()
        binding.btnClearHistory.isVisible = terms.isNotEmpty()
        binding.historyList.removeAllViews()
        terms.forEach { term ->
            val row = ViewSearchResultBinding.inflate(layoutInflater, binding.historyList, false)
            row.tvType.text = "TÌM KIẾM GẦN ĐÂY"
            row.tvTitle.text = term
            row.tvSubtitle.text = "Chạm để tìm lại"
            row.imgCover.isVisible = false
            row.root.setOnClickListener { binding.edtSearch.setText(term); binding.edtSearch.setSelection(term.length) }
            binding.historyList.addView(row.root, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(12)
            })
        }
    }

    private fun openHit(hit: Hit) {
        remember(binding.edtSearch.text?.toString().orEmpty())
        val (destination, key) = when (hit.kind) {
            Kind.DIARY -> R.id.diaryDetailFragment to "entryId"
            Kind.ACTIVITY -> R.id.activityDetailFragment to "activityId"
            Kind.MOMENT -> R.id.momentDetailFragment to "momentId"
        }
        rootNav().navigate(destination, bundleOf(key to hit.id))
    }

    private fun recentTerms(): List<String> = runCatching {
        val array = JSONArray(prefs.getString("recent", "[]"))
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())

    private fun remember(raw: String) {
        val term = raw.trim()
        if (term.isEmpty() || NksValidation.text(term, "Từ khóa", 200) != null) return
        val list = (listOf(term) + recentTerms().filterNot { normalize(it) == normalize(term) }).take(8)
        prefs.edit().putString("recent", JSONArray(list).toString()).apply()
    }

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace('đ', 'd').replace('Đ', 'D')
        .lowercase(Locale.ROOT)

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun withinPeriod(time: Long): Boolean {
        val today = startOfDay(System.currentTimeMillis())
        return when (period) {
            Period.ALL -> true
            Period.TODAY -> time >= today
            Period.WEEK -> time >= Calendar.getInstance().apply {
                timeInMillis = today; add(Calendar.DAY_OF_YEAR, -6)
            }.timeInMillis
            Period.MONTH -> time >= Calendar.getInstance().apply {
                timeInMillis = today; add(Calendar.DAY_OF_YEAR, -29)
            }.timeInMillis
            Period.CUSTOM -> time >= startDate && time < Calendar.getInstance().apply {
                timeInMillis = endDate; add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
        }
    }

    private fun showFilters() {
        val ui = DialogSearchFilterBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(requireContext())
        filterDialog = dialog
        dialog.setContentView(ui.root)
        // BottomSheetDialog gắn root vào một FrameLayout. Giữ đúng loại LayoutParams
        // do parent tạo ra; thay bằng ViewGroup.LayoutParams sẽ crash khi đo layout.
        ui.root.layoutParams?.let { params ->
            params.height = (resources.displayMetrics.heightPixels * 0.82f).toInt()
            ui.root.layoutParams = params
        }
        var draftPeriod = period
        var draftStart = startDate
        var draftEnd = endDate
        var draftMood = selectedMood
        var draftCategory = selectedCategory

        val periodChips = mapOf(
            ui.periodAll to Period.ALL, ui.periodToday to Period.TODAY,
            ui.periodWeek to Period.WEEK, ui.periodMonth to Period.MONTH,
            ui.periodCustom to Period.CUSTOM
        )
        fun updatePeriod() {
            periodChips.forEach { (chip, value) -> chip.isChecked = value == draftPeriod }
            ui.btnDateRange.isVisible = draftPeriod == Period.CUSTOM
            ui.btnDateRange.text = if (draftStart > 0 && draftEnd >= draftStart)
                "${DateUtils.format(draftStart, "dd/MM/yyyy")} – ${DateUtils.format(draftEnd, "dd/MM/yyyy")}"
            else "Chọn ngày bắt đầu và kết thúc"
        }
        periodChips.forEach { (chip, value) -> chip.setOnClickListener {
            draftPeriod = value; updatePeriod()
        } }
        updatePeriod()
        ui.btnDateRange.setOnClickListener {
            val today = Calendar.getInstance()
            val from = Calendar.getInstance().apply { timeInMillis = draftStart.takeIf { it > 0 } ?: today.timeInMillis }
            DatePickerDialog(requireContext(), { _, y, m, d ->
                from.set(y, m, d); draftStart = startOfDay(from.timeInMillis)
                val to = Calendar.getInstance().apply { timeInMillis = draftEnd.takeIf { it >= draftStart } ?: draftStart }
                DatePickerDialog(requireContext(), { _, ey, em, ed ->
                    to.set(ey, em, ed); draftEnd = startOfDay(to.timeInMillis)
                    ui.btnDateRange.error = NksValidation.dateRange(draftStart, draftEnd)
                    updatePeriod()
                }, to.get(Calendar.YEAR), to.get(Calendar.MONTH), to.get(Calendar.DAY_OF_MONTH)).show()
            }, from.get(Calendar.YEAR), from.get(Calendar.MONTH), from.get(Calendar.DAY_OF_MONTH)).show()
        }

        val moods = listOf("Vui vẻ", "Bình yên", "Hào hứng", "Mệt mỏi", "Buồn", "Lo lắng")
        fun buildChoices(group: com.google.android.material.chip.ChipGroup,
                         values: List<String>, selected: String?, onSelect: (String?) -> Unit) {
            group.removeAllViews()
            var current = selected
            values.forEach { label ->
                val chip = Chip(requireContext()).apply {
                    text = label
                    isCheckable = true
                    if (label in moods) {
                        chipIcon = AppCompatResources.getDrawable(requireContext(), MoodPalette.icon(label))
                        isChipIconVisible = true
                        chipIconTint = android.content.res.ColorStateList.valueOf(
                            androidx.core.content.ContextCompat.getColor(requireContext(), MoodPalette.color(label)))
                        chipIconSize = dp(18).toFloat()
                    }
                    isChecked = selected == label
                    setTextAppearance(R.style.TextAppearance_Nks_Label)
                    chipBackgroundColor = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.nks_search_chip_bg)
                    setTextColor(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.nks_search_chip_text))
                    chipMinHeight = dp(44).toFloat()
                    isCloseIconVisible = false
                }
                chip.setOnClickListener {
                    val next = label.takeUnless { it == current }
                    current = next
                    onSelect(next)
                    group.childrenChips().forEach { it.isChecked = next == it.text.toString() }
                }
                group.addView(chip)
            }
        }
        buildChoices(ui.moodChoices, moods, draftMood) { draftMood = it }
        buildChoices(ui.categoryChoices,
            categoryNames(),
            draftCategory) { draftCategory = it }

        ui.btnReset.setOnClickListener {
            draftPeriod = Period.ALL; draftStart = 0; draftEnd = 0
            draftMood = null; draftCategory = null
            updatePeriod()
            buildChoices(ui.moodChoices, moods, null) { draftMood = it }
            buildChoices(ui.categoryChoices,
                categoryNames(),
                null) { draftCategory = it }
        }
        ui.btnApply.setOnClickListener {
            val dateError = if (draftPeriod == Period.CUSTOM) NksValidation.dateRange(draftStart, draftEnd) else null
            ui.btnDateRange.error = dateError
            if (dateError != null) return@setOnClickListener
            period = draftPeriod; startDate = draftStart; endDate = draftEnd
            selectedMood = draftMood; selectedCategory = draftCategory
            dialog.dismiss(); render()
        }
        dialog.setOnDismissListener { if (filterDialog === dialog) filterDialog = null }
        dialog.show()
        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    private fun com.google.android.material.chip.ChipGroup.childrenChips(): List<Chip> =
        (0 until childCount).mapNotNull { getChildAt(it) as? Chip }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("kind", selectedKind?.name)
        outState.putString("period", period.name)
        outState.putLong("start", startDate); outState.putLong("end", endDate)
        outState.putString("mood", selectedMood); outState.putString("category", selectedCategory)
        outState.putString("query", binding.edtSearch.text?.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        filterDialog?.dismiss(); filterDialog = null
        super.onDestroyView()
    }
}