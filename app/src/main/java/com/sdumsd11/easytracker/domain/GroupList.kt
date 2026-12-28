package com.sdumsd11.easytracker.domain

import com.sdumsd11.easytracker.domain.model.Expense
import com.sdumsd11.easytracker.domain.model.Group
import com.sdumsd11.easytracker.domain.model.InviteStatus
import com.sdumsd11.easytracker.domain.model.UserId

/** One group with the current user's net (positive = owed to them), in minor units. */
data class GroupWithNet(val group: Group, val netCents: Long)

/** Joined (member) vs Free (neither member nor pending invitee) slice. */
data class GroupSplit(val joined: List<GroupWithNet>, val free: List<GroupWithNet>)

/** Per-group nets for [myId] derived from cached expenses via [DebtCalculator]. Pure. */
fun groupNets(groups: List<Group>, expenses: List<Expense>, myId: UserId): List<GroupWithNet> {
    val byGroup = expenses.groupBy(Expense::groupId)
    return groups.map { g ->
        GroupWithNet(g, DebtCalculator.calculateBalances(byGroup[g.id].orEmpty())[myId] ?: 0L)
    }
}

/** Joined = accepted member. Blank [myId] (no session) counts as not-joined. */
fun isJoined(group: Group, myId: UserId): Boolean = myId.isNotBlank() && myId in group.memberIds

/** Groups where [myId] holds a PENDING invite (the invites-tab slice). Blank [myId] matches nothing. Pure. */
fun pendingInvites(groups: List<Group>, myId: UserId): List<Group> =
    if (myId.isBlank()) emptyList() else groups.filter { it.invites[myId] == InviteStatus.PENDING }

/**
 * Tab split: joined members go to Joined, everything else to Free — except PENDING
 * invites, which live in the invites slice (never Free, so a Free-tab tap can never
 * land on a GroupDetail the user hasn't joined). Every group lands in exactly one of
 * joined / invites / free. Pure.
 */
fun splitGroups(summaries: List<GroupWithNet>, myId: UserId): GroupSplit {
    val (joined, rest) = summaries.partition { isJoined(it.group, myId) }
    val free = rest.filterNot { myId.isNotBlank() && it.group.invites[myId] == InviteStatus.PENDING }
    return GroupSplit(joined, free)
}
