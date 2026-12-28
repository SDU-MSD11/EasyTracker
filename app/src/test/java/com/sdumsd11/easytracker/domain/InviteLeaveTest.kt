package com.sdumsd11.easytracker.domain

import com.sdumsd11.easytracker.domain.model.Expense
import com.sdumsd11.easytracker.domain.model.Group
import com.sdumsd11.easytracker.domain.model.InviteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for invite selection + active-member debt display (no Android/VM). */
class InviteLeaveTest {

    private val me = "me"
    private val other = "other"
    private val pending = Group(
        id = "g1",
        name = "Trip",
        ownerId = other,
        memberIds = listOf(other),
        invites = mapOf(me to InviteStatus.PENDING),
    )
    private val accepted = Group(
        id = "g2",
        name = "Flat",
        ownerId = me,
        memberIds = listOf(me, other),
        invites = mapOf(me to InviteStatus.ACCEPTED),
    )
    private val declined = Group(
        id = "g3",
        name = "Gym",
        ownerId = other,
        memberIds = listOf(other),
        invites = mapOf(me to InviteStatus.DECLINED),
    )

    private fun expense(
        id: String,
        payer: String,
        cents: Long,
        split: List<String>,
    ) = Expense(
        id = id,
        groupId = "g",
        payerId = payer,
        amountCents = cents,
        description = "d",
        splitAmong = split,
    )

    @Test
    fun `pendingInvites keeps pending only`() {
        val all = listOf(pending, accepted, declined)
        assertEquals(listOf("g1"), pendingInvites(all, me).map(Group::id))
    }

    @Test
    fun `pendingInvites ignores blank id and unknown invitees`() {
        val all = listOf(pending, accepted)
        assertTrue(pendingInvites(all, "").isEmpty())
        assertTrue(pendingInvites(all, "stranger").isEmpty())
    }

    @Test
    fun `splitGroups keeps pending invites out of free`() {
        val all = groupNets(listOf(pending, accepted, declined), emptyList(), me)
        val split = splitGroups(all, me)
        assertEquals(listOf("g2"), split.joined.map { it.group.id })
        // g1 is pending (invites slice owns it); declined g3 is neither joined nor invited.
        assertEquals(listOf("g3"), split.free.map { it.group.id })
        val seen = split.joined.map { it.group.id } + split.free.map { it.group.id } +
            pendingInvites(listOf(pending, accepted, declined), me).map(Group::id)
        assertEquals(listOf("g1", "g2", "g3"), seen.sorted())
    }

    @Test
    fun `all-active matches plain summarize`() {
        val expenses = listOf(expense("e1", "a", 900L, listOf("a", "b", "c")))
        assertEquals(
            DebtCalculator.summarize(expenses),
            DebtCalculator.summarizeForActiveMembers(expenses, listOf("a", "b", "c")),
        )
    }

    @Test
    fun `departed member is re-split out and untouched expenses dropped`() {
        val expenses = listOf(
            expense("e1", "a", 90L, listOf("a", "b", "d")),
            expense("e2", "d", 60L, listOf("d")),
        )
        val summary = DebtCalculator.summarizeForActiveMembers(expenses, listOf("a", "b"))
        assertEquals(mapOf("a" to 45L, "b" to -45L), summary.balances.associate { it.userId to it.netCents })
        // e2 touches no active member: excluded from the shown total.
        assertEquals(90L, summary.totalCents)
    }

    @Test
    fun `departed creditor residual is forgiven across actives`() {
        // d paid 90 for a+b+d, then left: a/b owe a ghost; display nets to zero.
        val summary = DebtCalculator.summarizeForActiveMembers(
            listOf(expense("e1", "d", 90L, listOf("a", "b", "d"))),
            listOf("a", "b"),
        )
        assertTrue(summary.balances.isEmpty())
        assertTrue(summary.settlements.isEmpty())
        assertEquals(90L, summary.totalCents)
    }

    @Test
    fun `residual remainder goes to earliest sorted id and nets sum to zero`() {
        val expenses = listOf(
            expense("e1", "d", 90L, listOf("a", "b", "c")),
            expense("e2", "d", 10L, listOf("a")),
        )
        val summary = DebtCalculator.summarizeForActiveMembers(expenses, listOf("a", "b", "c"))
        val nets = summary.balances.associate { it.userId to it.netCents }
        assertEquals(mapOf("a" to -6L, "b" to 3L, "c" to 3L), nets)
        assertEquals(0L, nets.values.sum())
        assertEquals(100L, summary.totalCents)
    }

    @Test
    fun `empty active set is an empty summary`() {
        val summary = DebtCalculator.summarizeForActiveMembers(
            listOf(expense("e1", "a", 90L, listOf("a", "b"))),
            emptyList(),
        )
        assertTrue(summary.balances.isEmpty())
        assertTrue(summary.settlements.isEmpty())
        assertEquals(0L, summary.totalCents)
    }
}
