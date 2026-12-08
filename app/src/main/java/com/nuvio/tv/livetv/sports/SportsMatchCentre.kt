package com.nuvio.tv.livetv.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.ui.LiveText
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The football match centre: a big scoreline in the two teams' colours, then the match's
 * timeline (goals, cards, substitutions) and the team statistics, from ESPN's match summary.
 */

internal enum class MatchMoment { GOAL, YELLOW, RED, SUB }

internal data class MatchEvent(
    val clock: String,
    val kind: MatchMoment,
    val teamId: String?,
    val player: String,
    /** Substitutions: who went off. */
    val off: String?,
    val ownGoal: Boolean = false,
    val penalty: Boolean = false
)

/** One statistic, home and away, as ESPN writes them ("53.9", "23"). */
internal data class MatchStat(val label: String, val home: String, val away: String, val percent: Boolean)

internal data class MatchCentre(val events: List<MatchEvent>, val stats: List<MatchStat>, val fetchedMs: Long)

private val STATS = listOf(
    "possessionPct" to "Possession",
    "totalShots" to "Shots",
    "shotsOnTarget" to "On target",
    "wonCorners" to "Corners",
    "foulsCommitted" to "Fouls",
    "offsides" to "Offsides"
)

private fun JSONObject.text(name: String): String? = optString(name, "").takeIf { it.isNotBlank() && it != "null" }

internal fun parseMatchCentre(root: JSONObject, nowMs: Long): MatchCentre {
    val events = ArrayList<MatchEvent>()
    root.optJSONArray("keyEvents")?.let { a ->
        for (i in 0 until a.length()) {
            val e = a.optJSONObject(i) ?: continue
            if (e.optBoolean("shootout", false)) continue
            val type = e.optJSONObject("type")?.text("type").orEmpty()
            val kind = when {
                e.optBoolean("scoringPlay", false) -> MatchMoment.GOAL
                type.startsWith("yellow-card") -> MatchMoment.YELLOW
                type.startsWith("red-card") -> MatchMoment.RED
                type.startsWith("substitution") -> MatchMoment.SUB
                else -> continue
            }
            val people = e.optJSONArray("participants")
            fun person(n: Int) = people?.optJSONObject(n)?.optJSONObject("athlete")?.text("displayName")
            events += MatchEvent(
                clock = e.optJSONObject("clock")?.text("displayValue").orEmpty(),
                kind = kind,
                teamId = e.optJSONObject("team")?.text("id"),
                player = person(0) ?: e.text("shortText") ?: e.optJSONObject("type")?.text("text").orEmpty(),
                off = if (kind == MatchMoment.SUB) person(1) else null,
                ownGoal = type.contains("own"),
                penalty = kind == MatchMoment.GOAL && type.contains("penalty")
            )
        }
    }

    val teams = root.optJSONObject("boxscore")?.optJSONArray("teams")
    fun statsOf(homeAway: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (i in 0 until (teams?.length() ?: 0)) {
            val t = teams?.optJSONObject(i) ?: continue
            if (t.optString("homeAway") != homeAway) continue
            val list = t.optJSONArray("statistics") ?: continue
            for (j in 0 until list.length()) {
                val s = list.optJSONObject(j) ?: continue
                out[s.optString("name")] = s.text("displayValue") ?: continue
            }
        }
        return out
    }
    val home = statsOf("home")
    val away = statsOf("away")
    val stats = STATS.mapNotNull { (name, label) ->
        val h = home[name] ?: return@mapNotNull null
        val w = away[name] ?: return@mapNotNull null
        MatchStat(label, h, w, percent = name == "possessionPct")
    }
    return MatchCentre(events, stats, nowMs)
}

/** The match centre's data, asked for again every 20 seconds while the match is on. */
@Composable
internal fun rememberMatchCentre(ev: SportsEvent, enabled: Boolean, viewModel: SportsViewModel): MatchCentre? {
    var centre by remember(ev.id) { mutableStateOf<MatchCentre?>(null) }
    val latest = rememberUpdatedState(ev)
    LaunchedEffect(ev.id, ev.state, ev.away?.score, ev.home?.score, enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            val e = latest.value
            if (e.state == GameState.PRE) break
            viewModel.matchCentre(e)?.let { centre = it }
            if (e.state != GameState.LIVE) break
            delay(20_000)
        }
    }
    return centre
}

/** A team colour darkened enough that white text always reads on it. */
private fun deep(c: Color): Color = lerp(c, Color.Black, 0.38f)

/** The big scoreline, [home] on the left. [action] is the Watch button, when there's a channel. */
@Composable
internal fun MatchHero(
    ev: SportsEvent,
    home: Side,
    away: Side,
    centre: MatchCentre?,
    hideScores: Boolean,
    use24h: Boolean,
    action: (@Composable () -> Unit)?
) {
    val showScore = ev.hasScore && !hideScores
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    0f to deep(teamColor(home.team)),
                    0.42f to SportsLook.Ink,
                    0.58f to SportsLook.Ink,
                    1f to deep(teamColor(away.team))
                )
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeroTeam(home, centre, hideScores, Modifier.weight(1f))
            Column(Modifier.width(230.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LiveText(
                    when {
                        showScore -> "${home.score}  :  ${away.score}"
                        ev.state == GameState.PRE && ev.hasTime -> clock(ev.startMs, use24h)
                        else -> "v"
                    },
                    size = 54.sp, weight = FontWeight.Black
                )
                val status = when (ev.state) {
                    GameState.LIVE -> if (hideScores) "LIVE" else "LIVE  ${ev.status.orEmpty()}".trim()
                    GameState.POST -> "FULL TIME"
                    GameState.PRE -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(ev.startMs))
                    GameState.OFF -> ev.status ?: "OFF"
                }
                SportsBadge(status, if (ev.state == GameState.LIVE) SportsLook.Live else Color.White.copy(alpha = 0.16f), Color.White)
            }
            HeroTeam(away, centre, hideScores, Modifier.weight(1f))
        }
        if (action != null) {
            Spacer(Modifier.height(8.dp))
            action()
        }
    }
}

@Composable
private fun HeroTeam(side: Side, centre: MatchCentre?, hideScores: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TeamLogo(side.team, 62.dp)
        Spacer(Modifier.height(4.dp))
        OneLine(side.team.name, Color.White, 19.sp, FontWeight.Black)
        val scorers = if (hideScores) "" else centre?.events.orEmpty()
            .filter { it.kind == MatchMoment.GOAL && it.teamId == side.team.id }
            .joinToString("  ·  ") { g ->
                val surname = g.player.substringAfterLast(' ')
                "$surname ${g.clock}" + if (g.ownGoal) " (OG)" else if (g.penalty) " (P)" else ""
            }
        OneLine(scorers, Color.White.copy(alpha = 0.8f), 11.sp)
    }
}

/** Timeline (newest first) beside the statistics. */
@Composable
internal fun MatchDetails(centre: MatchCentre, home: Side, away: Side, use24h: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(panel(Modifier.weight(1.15f))) {
                PanelTitle("TIMELINE")
                if (centre.events.isEmpty()) LiveText("Nothing to show yet", color = SportsLook.Dim, size = 11.sp)
                centre.events.asReversed().take(8).forEach { e ->
                    val side = when (e.teamId) { home.team.id -> home; away.team.id -> away; else -> null }
                    EventLine(e, side)
                }
            }
            if (centre.stats.isNotEmpty()) Column(panel(Modifier.weight(1f))) {
                PanelTitle("STATS")
                centre.stats.forEach { StatLine(it, teamColor(home.team), teamColor(away.team)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        LiveText(
            "ESPN · updated " + SimpleDateFormat(if (use24h) "HH:mm:ss" else "h:mm:ss a", Locale.getDefault()).format(Date(centre.fetchedMs)),
            color = SportsLook.Faint, size = 9.sp
        )
    }
}

private fun panel(modifier: Modifier): Modifier =
    modifier.clip(RoundedCornerShape(14.dp)).background(SportsLook.Card).padding(horizontal = 10.dp, vertical = 8.dp)

@Composable
private fun PanelTitle(text: String) {
    LiveText(text, color = SportsLook.Dim, size = 9.sp, weight = FontWeight.Black)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun EventLine(e: MatchEvent, side: Side?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(14.dp).background(side?.let { teamColor(it.team) } ?: SportsLook.Faint))
        Spacer(Modifier.width(5.dp))
        LiveText(e.clock, color = SportsLook.Dim, size = 10.sp, weight = FontWeight.Bold, modifier = Modifier.width(38.dp))
        when (e.kind) {
            MatchMoment.YELLOW, MatchMoment.RED -> Box(
                Modifier.width(7.dp).height(10.dp).background(if (e.kind == MatchMoment.RED) SportsLook.Live else SportsLook.Flash)
            )
            MatchMoment.GOAL -> LiveText("⚽", size = 9.sp)
            MatchMoment.SUB -> LiveText("⇄", color = SportsLook.Dim, size = 10.sp)
        }
        Spacer(Modifier.width(5.dp))
        val note = if (e.ownGoal) " (own goal)" else if (e.penalty) " (penalty)" else e.off?.let { " for ${it.substringAfterLast(' ')}" }.orEmpty()
        OneLine(
            e.player + note,
            if (e.kind == MatchMoment.SUB) SportsLook.Dim else Color.White,
            11.sp,
            if (e.kind == MatchMoment.GOAL) FontWeight.Black else FontWeight.Normal,
            Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatLine(s: MatchStat, homeColor: Color, awayColor: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            LiveText(if (s.percent) "${s.home}%" else s.home, size = 11.sp, weight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            LiveText(s.label, color = SportsLook.Dim, size = 10.sp)
            Spacer(Modifier.weight(1f))
            LiveText(if (s.percent) "${s.away}%" else s.away, size = 11.sp, weight = FontWeight.Black)
        }
        val h = s.home.toFloatOrNull() ?: 0f
        val a = s.away.toFloatOrNull() ?: 0f
        val share = if (h + a > 0f) (h / (h + a)).coerceIn(0.02f, 0.98f) else 0.5f
        Row(Modifier.fillMaxWidth().height(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.weight(share).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(homeColor))
            Box(Modifier.weight(1f - share).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(awayColor))
        }
    }
}
