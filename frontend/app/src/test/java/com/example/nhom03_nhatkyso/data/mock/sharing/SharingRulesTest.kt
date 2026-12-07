package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class SharingRulesTest {
    private val owner = SharePerson("owner", "Người viết", "owner@example.com")
    private val first = SharePerson("first", "Thành viên", "first@example.com")
    private val newMember = SharePerson("new", "Người được mời", "new@example.com")
    private val group = ShareGroup("group", "Gia đình", ShareGroupType.FAMILY, owner, listOf(first))
    private val ref = SharedRef(SharedKind.DIARY, "diary")
    private val diary = DiaryEntry("diary", owner.id, "Một ngày bình yên", "Nội dung gốc", null, 1000L, 1000L)
    private val moment = MomentEntry("moment", owner.id, diary.id, "Khoảnh khắc", "Ghi chú", "file:///photo.jpg",
        1000L, place = "Địa chỉ riêng", latitude = 16.0, longitude = 108.0)
    private val initial = SharingStore(groups = listOf(group))

    private fun SharingStore.run(person: SharePerson, action: SharingAction) =
        applyAction(person, action, listOf(diary), listOf(moment))

    private fun SharingStore.forUser(person: SharePerson) = snapshot(person, listOf(diary), listOf(moment))

    @Test fun joiningDoesNotExposeOldPostsAndRemovalRevokesAccess() {
        val share = SharingAction.Apply(ref, setOf(group.id), SharePermission.INTERACT)
        val shared = initial.run(owner, share).run(owner, SharingAction.Invite(group.id, " NEW@example.com "))
        assertThrows(IllegalArgumentException::class.java) {
            shared.run(owner, SharingAction.Invite(group.id, newMember.email))
        }
        val invitation = shared.forUser(newMember).invitations.single().invitation
        val accepted = shared.run(newMember, SharingAction.Reply(invitation.id, true))
        assertTrue(accepted.forUser(newMember).received.isEmpty())
        assertEquals(1, accepted.forUser(first).received.size)
        val granted = accepted.run(owner, share)
        assertEquals(1, granted.forUser(newMember).received.size)
        val removed = granted.run(owner, SharingAction.RemoveMember(group.id, first.id))
        assertTrue(removed.forUser(first).received.isEmpty())
        assertEquals(1, removed.forUser(newMember).received.size)
        val invitedAgain = removed.run(owner, SharingAction.Invite(group.id, first.email))
        val reply = invitedAgain.forUser(first).invitations.single().invitation
        assertTrue(invitedAgain.run(first, SharingAction.Reply(reply.id, true)).forUser(first).received.isEmpty())
    }

    @Test fun permissionsAreEnforcedForReadReactAndWrite() {
        val read = initial.run(owner, SharingAction.Apply(ref, setOf(group.id), SharePermission.VIEW))
        assertEquals(diary.content, read.forUser(first).received.single().body.body)
        assertThrows(IllegalArgumentException::class.java) { read.run(first, SharingAction.ToggleHeart(ref)) }
        assertThrows(IllegalArgumentException::class.java) {
            read.run(first, SharingAction.SendMessage(ref, "Một bình luận", false))
        }
        assertThrows(IllegalArgumentException::class.java) {
            initial.run(first, SharingAction.Apply(ref, setOf(group.id), SharePermission.VIEW))
        }
        val interact = read.run(owner, SharingAction.Apply(ref, setOf(group.id), SharePermission.INTERACT))
        assertThrows(IllegalArgumentException::class.java) {
            interact.run(first, SharingAction.SendMessage(ref, "Đoạn viết", true))
        }
        val reacted = interact.run(first, SharingAction.ToggleHeart(ref))
            .run(first, SharingAction.SendMessage(ref, "  Một bình luận ", false))
        assertTrue(reacted.forUser(first).received.single().liked)
        assertEquals(0, reacted.run(first, SharingAction.ToggleHeart(ref)).forUser(first).received.single().hearts)
        assertEquals("Một bình luận", reacted.forUser(owner).sent.single().comments.single().text)
    }

    @Test fun stoppingShareKeepsOriginalAndHistoryForOwner() {
        val shared = initial.run(owner, SharingAction.Apply(ref, setOf(group.id), SharePermission.WRITE_TOGETHER))
        val written = shared.run(first, SharingAction.SendMessage(ref, "Đoạn viết mới", true))
        val stopped = written.run(owner, SharingAction.Revoke(ref))
        assertTrue(stopped.forUser(first).received.isEmpty())
        assertTrue(stopped.forUser(first).archived.isEmpty())
        val history = stopped.forUser(owner).archived.single()
        assertEquals(diary.content, history.body.body)
        assertEquals(first, history.contributions.single().author)
        assertEquals("Đoạn viết mới", history.contributions.single().text)
    }

    @Test fun momentSharesOnlyItsOwnContentAndCannotBeCoauthored() {
        val momentRef = SharedRef(SharedKind.MOMENT, moment.id)
        assertThrows(IllegalArgumentException::class.java) {
            initial.run(owner, SharingAction.Apply(momentRef, setOf(group.id), SharePermission.WRITE_TOGETHER))
        }
        val shared = initial.run(owner, SharingAction.Apply(momentRef, setOf(group.id), SharePermission.INTERACT))
        val post = shared.forUser(first).received.single()
        assertEquals(SharedBody(moment.title, moment.note, moment.createdAt, moment.mood, listOf(moment.photoUri)), post.body)
        assertEquals(emptyMap<String, Set<String>>(), post.access.recipientsByGroup)
        assertTrue(shared.snapshot(first, listOf(diary), listOf(moment.copy(isDeleted = true))).received.isEmpty())
    }

    @Test fun storeRoundTripAndInvalidInputs() {
        val shared = initial.run(owner, SharingAction.Apply(ref, setOf(group.id), SharePermission.INTERACT))
            .run(first, SharingAction.ToggleHeart(ref))
            .run(owner, SharingAction.Invite(group.id, newMember.email))
        assertEquals(shared, SharingStore.decode(shared.encode()))
        assertThrows(IllegalArgumentException::class.java) {
            shared.run(owner, SharingAction.CreateGroup("  gia đình  ", ShareGroupType.FAMILY))
        }
        assertThrows(IllegalArgumentException::class.java) {
            shared.run(owner, SharingAction.CreateGroup("Tên\nnhóm", ShareGroupType.FAMILY))
        }
        assertThrows(IllegalArgumentException::class.java) {
            shared.run(owner, SharingAction.Invite(group.id, owner.email))
        }
        assertThrows(IllegalArgumentException::class.java) {
            shared.run(first, SharingAction.SendMessage(ref, "  ", false))
        }
    }
}
