package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.domain.model.*

internal fun SharingStore.seedSharing(person: SharePerson): SharingStore {
    val family = SharePerson("demo:lan-anh", "Lan Anh", "lan.anh@example.com")
    val friend = SharePerson("demo:minh-khang", "Minh Khang", "minh.khang@example.com")
    val partner = SharePerson("demo:minh-anh", "Minh Anh", "minh.anh@example.com")
    val relative = SharePerson("demo:hoai-nam", "Nguyễn Hoài Nam", "hoai.nam@example.com")
    val ownGroups = listOf(
        ShareGroup("family:${person.id}", "Gia đình", ShareGroupType.FAMILY, person, listOf(relative, family)),
        ShareGroup("friends:${person.id}", "Bạn bè", ShareGroupType.FRIENDS, person, listOf(friend,
            SharePerson("demo:bao-ngoc", "Bảo Ngọc", "bao.ngoc@example.com"),
            SharePerson("demo:quoc-bao", "Quốc Bảo", "quoc.bao@example.com"))),
        ShareGroup("partner:${person.id}", "Người yêu", ShareGroupType.PARTNER, person, listOf(partner))
    )
    val sharedFamily = ShareGroup("demo-family:${person.id}", "Gia đình", ShareGroupType.FAMILY, family, listOf(person))
    val sharedFriends = ShareGroup("demo-friends:${person.id}", "Bạn bè", ShareGroupType.FRIENDS, friend, listOf(person))
    val invitedGroup = ShareGroup("demo-invite:${person.id}", "Nhóm cuối tuần", ShareGroupType.FRIENDS, family, listOf(friend))
    val diary = SharedRef(SharedKind.DIARY, "demo-diary:${person.id}")
    val moment = SharedRef(SharedKind.MOMENT, "demo-moment:${person.id}")
    val viewOnly = SharedRef(SharedKind.DIARY, "demo-view:${person.id}")
    val date = DateUtils.demoDate()
    val photo = "android.resource://com.example.nhom03_nhatkyso/drawable/nks_lake"
    return copy(
        seeded = seeded + person.id,
        groups = groups + ownGroups + listOf(sharedFamily, sharedFriends, invitedGroup),
        invitations = invitations + ShareInvitation(invitedGroup.id, invitedGroup.id, person.email),
        grants = grants + listOf(
            ShareAccess(diary, family, setOf(sharedFamily.id), SharePermission.WRITE_TOGETHER, mapOf(sharedFamily.id to setOf(person.id))),
            ShareAccess(moment, friend, setOf(sharedFriends.id), SharePermission.INTERACT, mapOf(sharedFriends.id to setOf(person.id))),
            ShareAccess(viewOnly, family, setOf(sharedFamily.id), SharePermission.VIEW, mapOf(sharedFamily.id to setOf(person.id)))
        ),
        messages = messages + listOf(
            SharedMessage(diary, family, "Mình cũng thích buổi sáng này lắm.", date, false),
            SharedMessage(diary, friend, "Lần sau cùng đi dạo nữa nhé!", date + 900_000, false),
            SharedMessage(diary, family, "Cảm ơn vì luôn dành thời gian cho những buổi sáng bình yên như thế.", date, true)
        ),
        demoBodies = demoBodies + mapOf(
            diary to SharedBody("Cuối tuần bên nhau",
                "Buổi sáng bên hồ thật dịu. Chúng mình cùng đi dạo, uống cà phê và kể cho nhau nghe những chuyện nhỏ. Một ngày giản dị nhưng thật đáng nhớ.",
                date, "Bình yên", listOf(photo)),
            moment to SharedBody("Bình minh bên hồ", "Ánh nắng đầu ngày lấp lánh trên mặt nước.",
                date - 86_400_000, "Bình yên", listOf(photo)),
            viewOnly to SharedBody("Lời chúc đầu ngày", "Chúc cả nhà một ngày nhẹ nhàng và nhiều niềm vui.",
                date - 172_800_000, "Vui vẻ", emptyList())
        )
    )
}
