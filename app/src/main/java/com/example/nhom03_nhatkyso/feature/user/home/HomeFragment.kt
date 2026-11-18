package com.example.nhom03_nhatkyso.feature.user.home

import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.asLiveData
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import androidx.core.content.ContextCompat
import androidx.appcompat.content.res.AppCompatResources
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserHomeBinding
import com.example.nhom03_nhatkyso.feature.user.diary.DiaryViewModel
import com.example.nhom03_nhatkyso.feature.user.tracking.ActivityViewModel

class HomeFragment : BaseBindingFragment<FragmentUserHomeBinding>(
    R.layout.fragment_user_home,
    FragmentUserHomeBinding::bind
) {
    private val vm: DiaryViewModel by viewModels {
        viewModelFactory {
            DiaryViewModel(appContainer().diaryRepository)
        }
    }

    // Dùng activityViewModels để Home và màn theo dõi chia sẻ cùng một ViewModel.
    private val activityVm: ActivityViewModel by activityViewModels {
        viewModelFactory {
            ActivityViewModel(
                appContainer().activityRepository,
                appContainer().diaryRepository,
                appContainer().activityLocationRepository
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activityVm.bindUser(appContainer().session?.id ?: "local")

        configureToolbar(
            bar = binding.toolbar,
            title = getString(R.string.home),
            back = false,
            large = true,
            white = true,
            action = R.drawable.ic_nks_search,
            actionDescription = getString(R.string.search),
            onAction = {
                rootNav().navigate(R.id.searchFragment)
            }
        )

        bindNotificationBell(binding.toolbar)
        binding.tvGreeting.text =
            "Chào ${appContainer().session?.displayName ?: "bạn"},"

        binding.tvDate.text = DateUtils.format(
            System.currentTimeMillis(),
            "EEEE, dd 'tháng' M"
        )

        binding.statActivity.tvLabel.text = "Hoạt động"
        binding.statActivity.tvValue.text = "0"

        binding.statMoment.tvLabel.text = "Khoảnh khắc"
        binding.statMoment.tvValue.text = "0"

        binding.statDuration.tvLabel.text = "Thời gian"
        binding.statDuration.tvValue.text = "0p"
        binding.statActivity.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_accent))
        binding.statMoment.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_mood_excited))
        binding.statDuration.tvValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_mood_calm))

        binding.itemRecent.root.setBackgroundResource(
            R.drawable.bg_nks_card_line
        )
        binding.itemRecent.root.elevation = dp(2).toFloat()

        binding.btnWriteDiary.setOnClickListener {
            rootNav().navigate(R.id.diaryFormFragment)
        }

        binding.btnViewAll.setOnClickListener {
            findNavController().navigate(R.id.userDiaryListFragment)
        }

        binding.btnStartActivity.setOnClickListener {
            val userId = appContainer().session?.id ?: "local"
            val active = appContainer().activityRepository.entries.value.firstOrNull {
                it.userId == userId && !it.isDeleted && it.endedAt == null
            }
            val destination = if (active == null) {
                R.id.activityCreateFragment
            } else {
                R.id.activityTrackingFragment
            }

            rootNav().navigate(destination)
        }

        binding.btnMoments.setOnClickListener {
            rootNav().navigate(R.id.momentListFragment)
        }

        binding.btnJourney.setOnClickListener {
            findNavController().navigate(R.id.userMap)
        }

        binding.btnActivities.setOnClickListener {
            rootNav().navigate(R.id.activityListFragment)
        }

        vm.entries.observe(viewLifecycleOwner) { allEntries ->
            val currentUserId = appContainer().session?.id ?: "local"

            val recentEntry = allEntries
                .filter { entry ->
                    entry.userId == currentUserId &&
                            !entry.isDeleted &&
                            !entry.isDraft
                }
                .maxByOrNull { it.updatedAt }

            if (recentEntry == null) {
                showEmptyRecentDiary()
            } else {
                binding.itemRecent.tvTitle.text = recentEntry.title

                binding.itemRecent.tvSubtitle.text = listOfNotNull(
                    DateUtils.format(
                        recentEntry.createdAt,
                        "dd/MM/yyyy · HH:mm"
                    ),
                    recentEntry.mood?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")

                val moodName = recentEntry.mood?.takeIf { it.isNotBlank() }
                val icon = moodName?.let { AppCompatResources.getDrawable(requireContext(), MoodPalette.icon(it)) }
                icon?.setTint(ContextCompat.getColor(requireContext(), MoodPalette.color(moodName.orEmpty())))
                binding.itemRecent.tvSubtitle.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
                binding.itemRecent.tvSubtitle.compoundDrawablePadding = dp(6)
                binding.itemRecent.root.setOnClickListener {
                    rootNav().navigate(
                        R.id.diaryDetailFragment,
                        bundleOf("entryId" to recentEntry.id)
                    )
                }
            }
        }

        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { moments ->
            val userId = appContainer().session?.id ?: "local"
            val now = System.currentTimeMillis()
            binding.statMoment.tvValue.text = moments.count {
                it.userId == userId && !it.isDeleted && DateUtils.sameDay(it.createdAt, now)
            }.toString()
        }

        activityVm.entries.observe(viewLifecycleOwner) { allActivities ->
            val userId = appContainer().session?.id ?: "local"
            val now = System.currentTimeMillis()
            val active = allActivities.firstOrNull {
                it.userId == userId && !it.isDeleted && it.endedAt == null
            }
            binding.tvActivityHeading.text = if (active == null) "Một ngày đáng nhớ bắt đầu từ đây" else active.title
            binding.tvActivityBody.text = when {
                active == null -> "Ghi thời gian và hành trình của bạn, rồi xem lại trong nhật ký."
                active.isPaused -> "Hoạt động đang tạm dừng · chạm để tiếp tục theo dõi"
                active.gpsEnabled -> "Đang ghi thời gian và vị trí GPS của bạn"
                else -> "Đang ghi thời gian hoạt động của bạn"
            }
            binding.btnStartActivity.text = if (active == null) "Bắt đầu hoạt động" else "Xem hoạt động đang ghi"

            val todayActivities = allActivities.filter { activity ->
                activity.userId == userId &&
                        !activity.isDeleted &&
                        activity.endedAt != null &&
                        DateUtils.sameDay(activity.startedAt, now)
            }

            val totalMinutes = todayActivities.sumOf { activity ->
                activity.durationMillis / 60_000L
            }

            binding.statActivity.tvValue.text =
                todayActivities.size.toString()

            binding.statDuration.tvValue.text = when {
                totalMinutes >= 60L ->
                    "${totalMinutes / 60}h${totalMinutes % 60}p"

                else ->
                    "${totalMinutes}p"
            }
        }
        com.example.nhom03_nhatkyso.feature.user.ai.AiEntryPoints.week(
            this, binding.tvRecent.parent as View
        )

    }

    override fun onResume() {
        super.onResume()
        if (view != null) {
            binding.tvGreeting.text = "Chào ${appContainer().session?.displayName ?: "bạn"},"
        }

    }

    private fun showEmptyRecentDiary() {
        binding.itemRecent.tvSubtitle.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
        binding.itemRecent.tvTitle.text = "Chưa có nhật ký"
        binding.itemRecent.tvSubtitle.text =
            "Nhấn “Viết nhật ký” để lưu lại ngày đầu tiên."

        binding.itemRecent.root.setOnClickListener {
            rootNav().navigate(R.id.diaryFormFragment)
        }
    }
}