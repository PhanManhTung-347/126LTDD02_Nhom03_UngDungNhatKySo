package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class SharingNotificationTest {
    private val owner = SharePerson("one", "Hà", "ha@example.com")
    private val reader = SharePerson("two", "An", "an@example.com")
    private val stranger = SharePerson("three", "Mai", "mai@example.com")
    private val group = ShareGroup("friends", "Bạn bè", ShareGroupType.FRIENDS, owner, listOf(reader))
    private val diary = DiaryEntry("diary", owner.id, "Một ngày vui", "Nội dung riêng", null, 1000, 1000)
    private val ref = SharedRef(SharedKind.DIARY, diary.id)
    private val share = SharingAction.Apply(ref, setOf(group.id), SharePermission.WRITE_TOGETHER)
    private val initial = SharingStore(groups = listOf(group))

    private fun SharingStore.run(person: SharePerson, action: SharingAction) =
        applyAction(person, action, listOf(diary), emptyList())

    private fun SharingStore.feed(person: SharePerson) =
        snapshot(person, listOf(diary), emptyList()).notifications

    @Test fun newRecipientGetsOneNoticeAndReadIsScoped() {
        val shared = initial.run(owner, share).run(owner, share)
        val notice = shared.feed(reader).single()
        assertEquals(ShareNotificationKind.SHARED, notice.kind)
        assertEquals(diary.title, notice.subject)
        assertTrue(shared.feed(owner).isEmpty())
        assertTrue(shared.feed(stranger).isEmpty())
        val action = SharingAction.ReadNotifications(setOf(notice.id))
        assertTrue(shared.run(stranger, action).feed(reader).single().unread)
        val read = shared.run(reader, action)
        assertFalse(read.feed(reader).single().unread)
        assertEquals(read, SharingStore.decode(read.encode()))
        assertTrue(read.run(owner, SharingAction.Revoke(ref)).feed(reader).isEmpty())
    }

    @Test fun ownerGetsInteractionAndCoauthorNoticesWithoutSelfOrDuplicateHeart() {
        val shared = initial.run(owner, share)
        val reacted = shared.run(reader, SharingAction.ToggleHeart(ref))
            .run(reader, SharingAction.ToggleHeart(ref))
            .run(reader, SharingAction.ToggleHeart(ref))
            .run(owner, SharingAction.ToggleHeart(ref))
            .run(reader, SharingAction.SendMessage(ref, "Hay quá", false))
            .run(reader, SharingAction.SendMessage(ref, "Nhớ buổi sáng đó", true))
        val feed = reacted.feed(owner)
        assertEquals(3, feed.size)
        assertEquals(setOf(ShareNotificationKind.HEART, ShareNotificationKind.COMMENT, ShareNotificationKind.CONTRIBUTION),
            feed.map { it.kind }.toSet())
        assertTrue(feed.all { it.actorName == reader.name && it.unread })
    }

    @Test fun invitationAppearsOnlyForMatchingAccountWhilePending() {
        val invited = initial.run(owner, SharingAction.Invite(group.id, stranger.email))
        assertTrue(invited.feed(reader).isEmpty())
        val invitation = invited.invitations.single()
        val notification = invited.feed(stranger).single()
        assertEquals(ShareNotificationKind.INVITATION, notification.kind)
        assertEquals(group.name, notification.subject)
        assertTrue(invited.run(stranger, SharingAction.Reply(invitation.id, true)).feed(stranger).isEmpty())
    }
}
