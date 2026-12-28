package com.sdumsd11.easytracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sdumsd11.easytracker.R
import com.sdumsd11.easytracker.ui.components.AmountText
import com.sdumsd11.easytracker.ui.components.Avatar
import com.sdumsd11.easytracker.ui.components.EasyCard
import com.sdumsd11.easytracker.ui.components.EmptyState
import com.sdumsd11.easytracker.ui.components.ErrorState
import com.sdumsd11.easytracker.ui.components.LoadingState
import com.sdumsd11.easytracker.ui.components.SectionCard
import com.sdumsd11.easytracker.ui.theme.EasyTrackerTheme

/** Card-level summary; balances in minor units (positive = owed to you). */
data class GroupSummary(val id: String, val name: String, val balanceCents: Long)

/**
 * Groups overview. Data wiring lives with the VM owner — this layer renders
 * loading / error / empty states and never ships hardcoded mock rows.
 *
 * Tabs are hoisted ([selectedTab] null = managed internally for previews and the
 * no-VM graph). Tab 1 shows [settledGroups] once the domain lists land; until
 * then it derives from [groups] — the split always reflects props, never stubs.
 * [hasLoaded] is false until the first successful load: a cold cache renders
 * loading, never a false "no groups" empty.
 */
@Composable
fun GroupsOverviewScreen(
    modifier: Modifier = Modifier,
    onGroupClick: (String) -> Unit,
    onCreateGroup: () -> Unit,
    groups: List<GroupSummary> = emptyList(),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    onAccountClick: (() -> Unit)? = null,
    selectedTab: Int? = null,
    onTabSelected: (Int) -> Unit = {},
    settledGroups: List<GroupSummary>? = null,
    onRefresh: () -> Unit = {},
    hasLoaded: Boolean = true,
    invites: List<GroupSummary> = emptyList(),
    onAcceptInvite: (String) -> Unit = {},
    onDeclineInvite: (String) -> Unit = {},
    inviteError: String? = null,
    inviteBusy: Boolean = false,
    topBanner: @Composable ColumnScope.() -> Unit = {},
) {
    var internalTab by remember { mutableIntStateOf(0) }
    val tab = selectedTab ?: internalTab
    fun select(index: Int) {
        internalTab = index
        onTabSelected(index)
    }
    val settled = settledGroups ?: groups.filter { it.balanceCents == 0L }
    val shown = if (tab == 0) groups else settled
    ScreenScaffold(
        title = "Groups",
        modifier = modifier,
        actions = {
            TextButton(
                onClick = onRefresh,
                enabled = !isLoading || errorMessage != null,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Refresh") }
            if (onAccountClick != null) {
                TextButton(
                    onClick = onAccountClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Avatar(name = "Guest", size = 32, description = "Open account")
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateGroup,
                modifier = Modifier.semantics { contentDescription = "Create group" },
                content = {
                    Icon(
                        painter = painterResource(R.drawable.add),
                        contentDescription = null,
                    )
                },
            )
        },
        scrollable = false,
    ) {
        topBanner()
        InvitesSection(
            invites = invites,
            onAcceptInvite = onAcceptInvite,
            onDeclineInvite = onDeclineInvite,
            inviteError = inviteError,
            inviteBusy = inviteBusy,
        )
        PrimaryTabRow(selectedTabIndex = tab, modifier = Modifier.fillMaxWidth()) {
            Tab(selected = tab == 0, onClick = { select(0) }, text = { Text("Joined") })
            Tab(selected = tab == 1, onClick = { select(1) }, text = { Text("Settled up") })
        }
        when {
            // Error wins over the spinner: a stale Loading must never hide an
            // actionable failure (cold cache + hung/dead backend otherwise spins forever).
            errorMessage != null -> ErrorState(errorMessage, onRetry = onRetry)
            isLoading -> LoadingState("Loading groups…")
            !hasLoaded && groups.isEmpty() -> LoadingState("Loading groups…")
            shown.isEmpty() -> if (tab == 0) {
                EmptyState(
                    title = "No groups yet",
                    message = "Create your first group to start tracking shared expenses.",
                    actionLabel = "Create group",
                    onAction = onCreateGroup,
                )
            } else {
                EmptyState(
                    title = "Nothing settled up",
                    message = "Groups with no outstanding balance will show up here.",
                )
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(shown, key = { it.id }) { group ->
                    GroupCard(group.name, group.balanceCents, onOpen = { onGroupClick(group.id) })
                }
            }
        }
    }
}

/**
 * Pending invites sit ABOVE the Joined/Settled tabs (never the Free tab slice):
 * hidden entirely when there is nothing pending and no error to show.
 */
@Composable
private fun InvitesSection(
    invites: List<GroupSummary>,
    onAcceptInvite: (String) -> Unit,
    onDeclineInvite: (String) -> Unit,
    inviteError: String?,
    inviteBusy: Boolean,
    modifier: Modifier = Modifier,
) {
    if (invites.isEmpty() && inviteError == null) return
    SectionCard(title = "Invites", modifier = modifier.fillMaxWidth()) {
        // Repo message verbatim.
        inviteError?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        invites.forEach { invite ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(invite.name, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onAcceptInvite(invite.id) },
                        enabled = !inviteBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .semantics { contentDescription = "Accept invite to ${invite.name}" },
                    ) { Text("Accept") }
                    OutlinedButton(
                        onClick = { onDeclineInvite(invite.id) },
                        enabled = !inviteBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .semantics { contentDescription = "Decline invite to ${invite.name}" },
                    ) { Text("Decline") }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(name: String, balanceCents: Long, onOpen: () -> Unit) {
    val caption = when {
        balanceCents > 0 -> "You're owed"
        balanceCents < 0 -> "You owe"
        else -> "Settled up"
    }
    EasyCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.group),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Avatar(name = name, description = "Avatar for $name")
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AmountText(balanceCents)
        }
        FilledTonalButton(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Open") }
    }
}

@Preview(showBackground = true)
@Composable
private fun GroupsOverviewPreview() {
    EasyTrackerTheme {
        GroupsOverviewScreen(
            onGroupClick = {},
            onCreateGroup = {},
            groups = listOf(
                GroupSummary("flatmates", "Flatmates", 1250),
                GroupSummary("trip", "Summer trip", -800),
                GroupSummary("board-games", "Board games", 0),
            ),
            settledGroups = listOf(GroupSummary("board-games", "Board games", 0)),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GroupsOverviewEmptyPreview() {
    EasyTrackerTheme { GroupsOverviewScreen(onGroupClick = {}, onCreateGroup = {}) }
}

@Preview(showBackground = true)
@Composable
private fun GroupsOverviewInvitesPreview() {
    EasyTrackerTheme {
        GroupsOverviewScreen(
            onGroupClick = {},
            onCreateGroup = {},
            groups = listOf(GroupSummary("flatmates", "Flatmates", 1250)),
            invites = listOf(
                GroupSummary("trip", "Summer trip", 0),
                GroupSummary("board-games", "Board games", 0),
            ),
        )
    }
}
