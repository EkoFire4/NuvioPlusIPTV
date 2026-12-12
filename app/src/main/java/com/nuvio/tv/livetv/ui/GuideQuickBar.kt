package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.sports.ChannelMatch
import com.nuvio.tv.livetv.sports.EventSource
import com.nuvio.tv.livetv.sports.GameState
import com.nuvio.tv.livetv.sports.SportsCatalog
import com.nuvio.tv.livetv.sports.SportsEvent
import com.nuvio.tv.livetv.sports.SportsFollows
import com.nuvio.tv.ui.theme.NuvioTheme

/** A quick filter above the guide: opens a channel group (null id = every channel). */
internal data class GuideChip(val label: String, val groupId: String, val star: Boolean = false)

/**
 * The chips: All, Favorites, then Sports, Movies, News and Kids where a group of that kind
 * exists in the playlist (found by its name; the biggest one wins). Chips with no group are left out.
 */
internal fun guideChips(groups: List<ChannelGroup>): List<GuideChip> {
    val usable = groups.filter { !it.special && !it.locked && it.count > 0 }
    fun find(vararg words: String): ChannelGroup? =
        usable.filter { g -> words.any { g.title.lowercase().contains(it) } }.maxByOrNull { it.count }
    return buildList {
        add(GuideChip("All", ChannelGroup.ALL))
        if (groups.any { it.id == ChannelGroup.FAVORITES }) add(GuideChip("Favorites", ChannelGroup.FAVORITES, star = true))
        find("sport")?.let { add(GuideChip("Sports", it.id)) }
        find("movie", "film", "cinema")?.let { add(GuideChip("Movies", it.id)) }
        find("news")?.let { add(GuideChip("News", it.id)) }
        find("kid", "child", "cartoon")?.let { add(GuideChip("Kids", it.id)) }
    }
}

/** One card in the Now on strip: a game, and the channel to open it on. */
internal data class NowCard(
    val id: String,
    val channel: LiveChannel,
    val tag: String,
    val mine: Boolean,
    val live: Boolean,
    val title: String,
    val sub: String,
    val progress: Float?
)

/**
 * Up to [max] games worth a card: live games and ones starting within the hour, each only when a
 * channel is a sure match carrying it right now (the same certainty as the score in the info
 * panel). Games with a team you follow come first, then live ones, then the next to start.
 */
internal fun nowOnCards(
    now: Long,
    events: List<SportsEvent>,
    matches: Map<String, List<ChannelMatch>>,
    follows: SportsFollows,
    hideScores: Boolean,
    use24Hour: Boolean,
    max: Int = 4
): List<NowCard> {
    val soon = now + 60 * 60_000L
    return events.asSequence()
        .filter { it.source == EventSource.ESPN && it.sides.size == 2 }
        .filter { (it.state == GameState.LIVE) || (it.state == GameState.PRE && it.startMs in now..soon) }
        .mapNotNull { ev ->
            val m = matches[ev.id].orEmpty().firstOrNull { c ->
                val p = c.program
                c.sure && p != null && now < p.stopMs &&
                    (if (ev.state == GameState.LIVE) now >= p.startMs else kotlin.math.abs(p.startMs - ev.startMs) < 15 * 60_000L)
            } ?: return@mapNotNull null
            val sport = SportsCatalog.league(ev.leagueId)?.sport
            val sides = if (sport != null) ev.ordered(sport) else ev.sides
            if (sides.size < 2) return@mapNotNull null
            val mine = sides.any { follows.followsTeam(ev.leagueId, it.team.id) }
            val live = ev.state == GameState.LIVE
            val title = if (live && !hideScores && ev.hasScore) {
                "${sides[0].team.name} ${sides[0].score}–${sides[1].score} ${sides[1].team.name}"
            } else "${sides[0].team.name} v ${sides[1].team.name}"
            val when_ = if (live) (ev.status.takeIf { !hideScores && !it.isNullOrBlank() } ?: "Live")
                else "Starts " + formatClock(ev.startMs, use24Hour)
            NowCard(
                id = ev.id, channel = m.channel,
                tag = when { mine -> "YOUR TEAM"; live -> "LIVE"; else -> "SOON" },
                mine = mine, live = live, title = title,
                sub = m.channel.name + " · " + when_,
                progress = ev.progress.takeIf { live }
            ) to ev.startMs
        }
        .sortedWith(compareByDescending<Pair<NowCard, Long>> { it.first.mine }.thenByDescending { it.first.live }.thenBy { it.second })
        .map { it.first }
        .distinctBy { it.channel.key }
        .take(max)
        .toList()
}

private val RING = Color(0xFFF2F4F8)
private val GOLD = Color(0xFFC9A227)

@Composable
private fun QuickItem(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    content: @Composable (Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .then(if (focused) Modifier.border(BorderStroke(3.dp, RING), shape) else Modifier)
            .clickable(onClick = onClick)
    ) { content(focused) }
}

/**
 * Modern guide only: chips and a "Jump to now" button, and under them the Now on strip. Up from
 * the first channel row lands here; Down goes back to the channels.
 */
@Composable
internal fun GuideQuickBar(
    chips: List<GuideChip>,
    selectedGroupId: String,
    cards: List<NowCard>,
    now: Long,
    use24Hour: Boolean,
    firstFocus: FocusRequester,
    onChip: (GuideChip) -> Unit,
    onJump: () -> Unit,
    onCard: (NowCard) -> Unit,
    onDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardsFocus = remember { FocusRequester() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 56.dp, end = 24.dp, top = 2.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                    if (cards.isEmpty() || !runCatching { cardsFocus.requestFocus() }.isSuccess) onDown()
                    true
                } else false
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEachIndexed { i, chip ->
                val on = chip.groupId == selectedGroupId
                QuickItem(
                    modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    shape = RoundedCornerShape(17.dp),
                    onClick = { onChip(chip) }
                ) {
                    Box(
                        Modifier.height(34.dp).background(if (on) RING else Color.White.copy(alpha = 0.09f)).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiveText(
                            (if (chip.star) "★ " else "") + chip.label,
                            color = if (on) Color(0xFF0B0F1A) else Color.White.copy(alpha = 0.85f),
                            size = 13.sp, weight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            QuickItem(Modifier, RoundedCornerShape(17.dp), onJump) {
                Row(
                    Modifier.height(34.dp).border(2.dp, LIVE_RED, RoundedCornerShape(17.dp)).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(LIVE_RED))
                    LiveText("Jump to now · " + formatClock(now, use24Hour), size = 13.sp, weight = FontWeight.Bold)
                }
            }
        }
        if (cards.isNotEmpty()) {
            LiveText("NOW ON", color = Color.White.copy(alpha = 0.55f), size = 11.sp, weight = FontWeight.Bold)
            Row(
                modifier = Modifier.onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.DirectionDown -> { onDown(); true }
                        Key.DirectionUp -> { runCatching { firstFocus.requestFocus() }.isSuccess }
                        else -> false
                    }
                },
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                cards.forEachIndexed { i, c ->
                    QuickItem(Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(cardsFocus) else Modifier), RoundedCornerShape(14.dp), { onCard(c) }) {
                        val tint = if (c.mine) GOLD.copy(alpha = 0.22f) else Color(0xFF4F8CFF).copy(alpha = 0.20f)
                        Column(
                            Modifier.fillMaxWidth().height(76.dp)
                                .background(Brush.linearGradient(listOf(tint, Color.White.copy(alpha = 0.06f))))
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            LiveTag(c.tag, if (c.mine) GOLD else if (c.live) LIVE_RED else Color(0xFF3A4A6B), Color.White)
                            LiveText(c.title, size = 15.sp, weight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                            LiveText(c.sub, color = Color.White.copy(alpha = 0.65f), size = 11.sp)
                            c.progress?.let { p ->
                                Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.14f))) {
                                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(Color.White))
                                }
                            }
                        }
                    }
                }
                // Keep cards the same width when fewer than four are shown.
                repeat((4 - cards.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
