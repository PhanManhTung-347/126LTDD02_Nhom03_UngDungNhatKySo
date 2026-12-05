package com.example.nhom03_nhatkyso.domain.repository
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import kotlinx.coroutines.flow.StateFlow
interface DiaryRepository {
    val entries: StateFlow<List<DiaryEntry>>
    suspend fun saveDiary(entry: DiaryEntry)
    suspend fun deleteDiary(id: String, userId: String)
    suspend fun getOrCreateDailyDiaryAtomic(userId: String, timestamp: Long): DiaryEntry
}
suspend fun DiaryRepository.getOrCreateDailyDiary(userId: String, timestamp: Long): DiaryEntry =
    getOrCreateDailyDiaryAtomic(userId, timestamp)