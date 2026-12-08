package com.example.nhom03_nhatkyso.data.mock

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.example.nhom03_nhatkyso.AppContainer
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.core.validation.ImageValidation
import com.example.nhom03_nhatkyso.data.local.room.entity.LocalMetadata
import com.example.nhom03_nhatkyso.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

object PresentationDemo {

    const val ENABLED = true

    private const val MARK = "presentation_demo_v1"

    private val gate = Mutex()

    val nam = UserSession(
        id = FakeAuthRepository.USER_EMAIL,
        displayName = "Nguyễn Hoài Nam",
        email = FakeAuthRepository.USER_EMAIL
    )

    val lan = UserSession(
        id = FakeAuthRepository.USER2_EMAIL,
        displayName = "Lan Anh",
        email = FakeAuthRepository.USER2_EMAIL
    )

    suspend fun ensure(
        c: AppContainer,
        signedIn: UserSession,
        context: Context
    ) {
        if (!ENABLED || signedIn.id !in setOf(nam.id, lan.id)) {
            return
        }

        gate.withLock {
            c.personalStore.prepare()

            val metadata = c.personalStore.db.metadata()

            if (metadata.get(MARK) != null) {
                return
            }

            /*
             * NksValidation chỉ chấp nhận content:// hoặc file:///.
             * Vì vậy cần sao chép ảnh resource thành file nội bộ.
             */
            val photo = withContext(Dispatchers.IO) {
                val app = context.applicationContext

                val directory = File(
                    app.filesDir,
                    "presentation_demo"
                )

                check(directory.isDirectory || directory.mkdirs()) {
                    "Không tạo được thư mục ảnh demo."
                }

                val target = File(
                    directory,
                    "nks_lake.jpg"
                )

                if (!target.isFile || target.length() == 0L) {
                    val atomic = AtomicFile(target)
                    val output = atomic.startWrite()

                    try {
                        app.resources
                            .openRawResource(R.drawable.nks_lake)
                            .use { input ->
                                input.copyTo(output)
                            }

                        atomic.finishWrite(output)
                    } catch (failure: Throwable) {
                        atomic.failWrite(output)
                        throw failure
                    }
                }

                Uri.fromFile(target).toString()
            }

            ImageValidation.check(
                context.applicationContext,
                photo
            )

            val titles = listOf(
                "Một ngày thật bình yên",
                "Bình minh bên hồ",
                "Một bước tiến nhỏ",
                "Cà phê và những câu chuyện",
                "Chuyến đi đáng nhớ",
                "Dành thời gian cho bản thân",
                "Điều mình biết ơn"
            )

            val moods = listOf(
                "Bình yên",
                "Vui vẻ",
                "Hào hứng",
                "Bình yên",
                "Vui vẻ",
                "Mệt mỏi",
                "Bình yên"
            )

            val primary = mutableMapOf<String, SharedRef>()

            for (user in listOf(nam, lan)) {
                c.profileRepository.getOrCreate(user)
                c.categoryRepository.ensureCategories(user.id)

                val category = c.categoryRepository.categories.value
                    .first {
                        it.userId == user.id
                    }

                for (index in titles.indices) {
                    val at = Calendar.getInstance().apply {
                        add(
                            Calendar.DAY_OF_YEAR,
                            -(index + 1)
                        )

                        set(Calendar.HOUR_OF_DAY, 7)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis

                    // Giữ nhật ký đã tồn tại trong ngày của tài khoản.
                    val diary = c.diaryRepository.entries.value
                        .firstOrNull {
                            it.userId == user.id &&
                                    !it.isDeleted &&
                                    DateUtils.sameDay(it.createdAt, at)
                        }
                        ?: DiaryEntry(
                            id = "presentation:${user.id}:diary:$index",
                            userId = user.id,
                            title = if (user == nam) {
                                titles[index]
                            } else {
                                "Góc nhỏ của Lan · ${titles[index]}"
                            },
                            content =
                                "Hôm nay mình dành thời gian đi dạo bên hồ " +
                                        "và trò chuyện cùng những người thân yêu. " +
                                        "${titles[index]}. " +
                                        "Mình muốn lưu lại cảm giác này để khi " +
                                        "nhìn lại vẫn thấy thật ấm áp.",
                            mood = moods[index],
                            createdAt = at,
                            updatedAt = at + 3_600_000,
                            photoUris = listOf(photo)
                        ).also {
                            c.diaryRepository.saveDiary(it)
                        }

                    if (index == 0) {
                        primary[user.id] = SharedRef(
                            SharedKind.DIARY,
                            diary.id
                        )
                    }

                    val activityId =
                        "presentation:${user.id}:activity:$index"

                    if (
                        c.activityRepository.entries.value.none {
                            it.id == activityId
                        }
                    ) {
                        var activity = ActivityEntry(
                            id = activityId,
                            userId = user.id,
                            title = "Dạo bước bên hồ",
                            category = category.name,
                            note = "Hành trình mẫu phục vụ báo cáo",
                            startedAt = at,
                            diaryId = diary.id,
                            gpsEnabled = true,
                            categoryId = category.id
                        )

                        c.activityRepository.saveActivity(activity)

                        /*
                         * Repository chỉ nhận điểm GPS khi hoạt động
                         * đang chạy, nên thêm điểm trước khi kết thúc.
                         */
                        val route = listOf(
                            21.0574 to 105.8214,
                            21.0580 to 105.8221,
                            21.0587 to 105.8230,
                            21.0594 to 105.8237,
                            21.0601 to 105.8244,
                            21.0608 to 105.8250
                        )

                        route.forEachIndexed { i, point ->
                            c.activityLocationRepository.savePoint(
                                ActivityLocationPoint(
                                    activityId = activityId,
                                    userId = user.id,
                                    latitude = point.first,
                                    longitude = point.second,
                                    accuracyMeters = 8f,
                                    recordedAt = at + i * 300_000L
                                )
                            )
                        }

                        activity = activity.copy(
                            endedAt = at + 1_800_000,
                            durationMillis = 1_800_000
                        )

                        c.activityRepository.saveActivity(activity)
                    }

                    if (index < 4) {
                        val momentId =
                            "presentation:${user.id}:moment:$index"

                        if (
                            c.momentRepository.entries.value.none {
                                it.id == momentId
                            }
                        ) {
                            c.momentRepository.save(
                                MomentEntry(
                                    id = momentId,
                                    userId = user.id,
                                    diaryId = diary.id,
                                    title = "Bình minh bên hồ · ${index + 1}",
                                    note =
                                        "Một khoảnh khắc nhẹ nhàng " +
                                                "và đáng nhớ.",
                                    photoUri = photo,
                                    createdAt = at + 600_000,
                                    mood = moods[index],
                                    isFavorite = index == 0,
                                    place = "Hồ Tây, Hà Nội",
                                    activityId = activityId,
                                    latitude = 21.0587,
                                    longitude = 105.8230,
                                    accuracyMeters = 8f
                                )
                            )
                        }
                    }
                }
            }

            val repo = c.sharingRepository

            var state = repo.observe(nam).first()

            var group = state.groups.firstOrNull {
                it.owner.id == nam.id &&
                        it.name == "Bạn đồng hành demo"
            }

            if (group == null) {
                repo.execute(
                    nam,
                    SharingAction.CreateGroup(
                        "Bạn đồng hành demo",
                        ShareGroupType.FRIENDS
                    )
                )

                group = repo.observe(nam).first()
                    .groups.first {
                        it.owner.id == nam.id &&
                                it.name == "Bạn đồng hành demo"
                    }
            }

            val activeGroup = checkNotNull(group)

            if (
                activeGroup.members.none {
                    it.id == lan.id
                }
            ) {
                state = repo.observe(nam).first()

                val alreadyInvited = state.pending.any {
                    it.groupId == activeGroup.id &&
                            it.email == lan.email
                }

                if (!alreadyInvited) {
                    repo.execute(
                        nam,
                        SharingAction.Invite(
                            activeGroup.id,
                            lan.email
                        )
                    )
                }

                val invite = repo.observe(lan).first()
                    .invitations.first {
                        it.invitation.groupId == activeGroup.id
                    }

                repo.execute(
                    lan,
                    SharingAction.Reply(
                        invite.invitation.id,
                        true
                    )
                )
            }

            val diaryRef = checkNotNull(primary[nam.id])

            val momentRef = SharedRef(
                SharedKind.MOMENT,
                "presentation:${nam.id}:moment:0"
            )

            val sharedItems = listOf(
                diaryRef to SharePermission.WRITE_TOGETHER,
                momentRef to SharePermission.INTERACT
            )

            for ((target, permission) in sharedItems) {
                val alreadyShared = repo.observe(nam).first()
                    .sent.any {
                        it.access.ref == target
                    }

                if (!alreadyShared) {
                    repo.execute(
                        nam,
                        SharingAction.Apply(
                            target,
                            setOf(activeGroup.id),
                            permission
                        )
                    )
                }

                val post = repo.observe(lan).first()
                    .received.first {
                        it.access.ref == target
                    }

                if (!post.liked) {
                    repo.execute(
                        lan,
                        SharingAction.ToggleHeart(target)
                    )
                }

                val comment =
                    "Nhìn lại vẫn thấy thật vui. " +
                            "Lần sau mình cùng đi nữa nhé!"

                val alreadyCommented = post.comments.any {
                    it.author.id == lan.id &&
                            it.text == comment
                }

                if (!alreadyCommented) {
                    repo.execute(
                        lan,
                        SharingAction.SendMessage(
                            target,
                            comment,
                            false
                        )
                    )
                }

                val alreadyContributed = post.contributions.any {
                    it.author.id == lan.id
                }

                if (
                    target.kind == SharedKind.DIARY &&
                    !alreadyContributed
                ) {
                    repo.execute(
                        lan,
                        SharingAction.SendMessage(
                            target,
                            "Lan Anh: Mình nhớ nhất lúc cả hai cùng " +
                                    "ngắm bình minh. Cảm ơn một ngày thật đẹp!",
                            true
                        )
                    )
                }
            }
            metadata.put(
                LocalMetadata(
                    MARK,
                    "1"
                )
            )
        }
    }
}