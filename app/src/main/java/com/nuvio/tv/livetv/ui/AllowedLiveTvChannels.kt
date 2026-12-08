package com.nuvio.tv.livetv.ui

import com.nuvio.tv.livetv.model.ChannelSort
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.model.LiveUserState
import com.nuvio.tv.livetv.parental.ParentalControls
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The guide's own visibility rule (hidden channels, hidden groups, and parental-locked groups,
 * including custom groups), applied without building the guide's full [com.nuvio.tv.livetv.model.ChannelGroup]
 * list — multiview's channel picker needs the filtered, sorted list only, not the group metadata.
 *
 * This mirrors `LiveTvViewModel.buildUi`'s private `allVisibleChannels = sorted(visible)` formula
 * exactly (that function stays private and unchanged; duplicating this one small piece here is
 * lower risk than widening a 300-line method's visibility). If the guide's own hide/lock rule ever
 * changes, this needs the matching change — kept intentionally small so that's easy to spot.
 */
internal fun allowedLiveTvChannels(
    channels: List<LiveChannel>,
    user: LiveUserState,
    settings: LiveTvSettings,
): List<LiveChannel> {
    val shown = channels.filter { it.key !in user.hiddenChannels && it.groupId !in user.hiddenGroups }
    val lockedIds = HashSet<String>()
    shown.distinctBy { it.groupId }.forEach { c ->
        if (ParentalControls.isLocked(c.groupId, c.group, settings, user.lockedGroups)) lockedIds += c.groupId
    }
    user.customGroups.forEach { g ->
        if (ParentalControls.isLocked(g.id, g.name, settings, user.lockedGroups)) lockedIds += g.id
    }
    val visible = shown.filter { it.groupId !in lockedIds }
    return when (settings.channelSort) {
        ChannelSort.PLAYLIST -> visible
        ChannelSort.NUMBER -> visible.sortedBy { it.number }
        ChannelSort.NAME -> visible.sortedBy { it.name.lowercase() }
    }
}

/** The parts of [LiveUserState] and [LiveTvSettings] [allowedLiveTvChannels] actually reads. */
private data class AllowedChannelsInputs(
    val channels: List<LiveChannel>,
    val hiddenChannels: Set<String>,
    val hiddenGroups: Set<String>,
    val lockedGroups: Set<String>,
    val customGroups: List<com.nuvio.tv.livetv.model.CustomGroup>,
    val parentalPin: String,
    val lockAdultContent: Boolean,
    val channelSort: ChannelSort,
    val unlocked: Set<String>,
)

/**
 * A reactive [allowedLiveTvChannels], re-filtering only when a field it actually reads changes —
 * an unrelated settings or playback-state write (last channel, audio track, clock format…) emits
 * nothing new, even across a large channel list.
 */
internal fun allowedLiveTvChannelsFlow(
    channels: StateFlow<List<LiveChannel>>,
    user: StateFlow<LiveUserState>,
    settings: StateFlow<LiveTvSettings>,
) = kotlinx.coroutines.flow.combine(channels, user, settings, ParentalControls.unlocked) { c, u, s, unlocked ->
    AllowedChannelsInputs(c, u.hiddenChannels, u.hiddenGroups, u.lockedGroups, u.customGroups, s.parentalPin, s.lockAdultContent, s.channelSort, unlocked)
}.distinctUntilChanged().map { inputs ->
    allowedLiveTvChannels(
        inputs.channels,
        LiveUserState(hiddenChannels = inputs.hiddenChannels, hiddenGroups = inputs.hiddenGroups, lockedGroups = inputs.lockedGroups, customGroups = inputs.customGroups),
        LiveTvSettings(parentalPin = inputs.parentalPin, lockAdultContent = inputs.lockAdultContent, channelSort = inputs.channelSort),
    )
}
