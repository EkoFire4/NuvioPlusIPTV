package com.nuvio.tv.livetv.sports

import com.nuvio.tv.livetv.model.LiveChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Finds out whether a channel's link answers, for the channels listed under a game. Only a
 * quick look (the first bytes of the stream, closed straight away), a few at a time, and the
 * answer is kept for a while, so a provider that allows few connections isn't hammered.
 * "Answers" means probably works: a link can answer and still show a frozen picture.
 */
internal class SportsLinkCheck {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(3)
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private class Seen(val ok: Boolean, val at: Long)

    private val seen = HashMap<String, Seen>()
    private val inFlight = HashSet<String>()

    /** Channel key -> true (answers) / false (doesn't). Missing: not checked yet. */
    private val _status = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val status: StateFlow<Map<String, Boolean>> = _status.asStateFlow()

    /** [skipKey]: the channel being watched, left alone so a probe can't take its connection. */
    fun check(channels: List<LiveChannel>, skipKey: String?) {
        val now = System.currentTimeMillis()
        for (ch in channels) {
            if (ch.key == skipKey || ch.drm != null) continue
            val url = ch.url
            if (!url.startsWith("http", ignoreCase = true)) continue
            val fresh = synchronized(this) {
                val s = seen[ch.key]
                if (s != null && now - s.at < TTL_MS) {
                    _status.update { it + (ch.key to s.ok) }
                    false
                } else inFlight.add(ch.key)
            }
            if (!fresh) continue
            scope.launch {
                val ok = gate.withPermit { probe(ch) }
                synchronized(this@SportsLinkCheck) {
                    inFlight.remove(ch.key)
                    seen[ch.key] = Seen(ok, System.currentTimeMillis())
                }
                _status.update { it + (ch.key to ok) }
            }
        }
    }

    private fun probe(ch: LiveChannel): Boolean = try {
        val req = Request.Builder().url(ch.url).get().apply {
            header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36")
            ch.headers.forEach { (k, v) -> header(k, v) }
        }.build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) false
            else {
                // Playlists (HLS) are text and end; streams keep going: ask for a byte, then stop.
                resp.body?.source()?.request(1L) ?: false
            }
        }
    } catch (_: Exception) {
        false
    }

    companion object {
        private const val TTL_MS = 10 * 60_000L
    }
}
