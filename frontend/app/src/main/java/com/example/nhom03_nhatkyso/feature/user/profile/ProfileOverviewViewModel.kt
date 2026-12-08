package com.example.nhom03_nhatkyso.feature.user.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

class ProfileOverviewViewModel(
    userId: String,
    diaries: DiaryRepository,
    moments: MomentRepository,
    activities: ActivityRepository
) : ViewModel() {
    // Khi để màn hình qua nửa đêm, chuỗi ngày vẫn được cập nhật. asLiveData dừng thu thập khi màn không còn hoạt động.
    private val clock = flow {
        while (currentCoroutineContext().isActive) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    val overview = combine(diaries.entries, moments.entries, activities.entries, clock) { d, m, a, now ->
        ProfileOverviewCalculator.calculate(userId, d, m, a, now)
    }.distinctUntilChanged().flowOn(Dispatchers.Default).asLiveData()
}