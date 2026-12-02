package org.graceview.tv.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.coroutineContext

/**
 * A command the app is allowed to send to a Shure wireless receiver. Read only, like the Avantis:
 * the constructor is private, the only factory builds a "get battery bars" request, and every
 * instance is checked against the whitelist when it's created, so a SET can't exist. ShureGetTest
 * proves it.
 *
 * Protocol: Shure's third-party command strings on TCP port 2202 (QLX-D, ULX-D, Axient Digital, SLX-D),
 * e.g. "< GET 1 BATT_BARS >", answered with "< REP 1 BATT_BARS 004 >" (255 = no transmitter).
 */
class ShureGet private constructor(text: String) {
    val text: String = text

    init {
        check(isReadOnly(text)) { "Refusing to build a Shure command that isn't a read-only get" }
    }

    companion object {
        /** Every parameter the app may ask for. Only reads. */
        val ALLOWED = setOf("BATT_BARS")
        private val SHAPE = Regex("^< GET ([1-4]) ([A-Z_]+) >$")

        /** Battery bars on receiver channel [channel] (1-4). */
        fun batteryBars(channel: Int): ShureGet {
            require(channel in 1..4) { "Receiver channel must be 1-4" }
            return ShureGet("< GET $channel BATT_BARS >")
        }

        /** True only for "< GET n PARAM >" with PARAM in the whitelist. SET, REP, METER_RATE, anything else is false. */
        fun isReadOnly(s: String): Boolean {
            val m = SHAPE.matchEntire(s) ?: return false
            return m.groupValues[2] in ALLOWED
        }
    }
}

/** A Mic Map "Shure Receiver" cell: "192.168.32.26" (channel 1) or "192.168.32.26:2" for channel 2 of a multi-channel receiver. */
data class ShureAddress(val host: String, val channel: Int) {
    companion object {
        fun parse(cell: String): ShureAddress? {
            val s = cell.trim()
            if (s.isEmpty()) return null
            val host = s.substringBefore(':').trim()
            val ch = if (':' in s) s.substringAfter(':').trim().toIntOrNull() ?: return null else 1
            if (host.isEmpty() || ch !in 1..4 || !Regex("^[A-Za-z0-9.-]+$").matches(host)) return null
            return ShureAddress(host, ch)
        }
    }
}

data class ShureState(
    /** Mic Map cell (trimmed) -> battery bars 0-5. Missing = transmitter off or receiver not answering. */
    val bars: Map<String, Int> = emptyMap(),
    /** Receivers that answered on the last pass. */
    val answering: Int = 0,
    val updatedAt: Long = 0L,
)

/**
 * Reads the battery bars of every receiver in the Mic Map every 10 seconds. One short connection
 * per receiver per pass, all receivers at once; a receiver that doesn't answer just has no bars.
 */
class ShureClient(private val cells: List<String>) {
    private val _state = MutableStateFlow(ShureState())
    val state: StateFlow<ShureState> = _state

    suspend fun run() {
        val targets = cells.map { it.trim() }.distinct().mapNotNull { c -> ShureAddress.parse(c)?.let { c to it } }
        if (targets.isEmpty()) return
        var logged = false
        while (coroutineContext.isActive) {
            val results = coroutineScope {
                targets.map { (cell, addr) -> async(Dispatchers.IO) { cell to runCatching { readBars(addr) }.getOrNull() } }.awaitAll()
            }
            val answered = results.filter { it.second != null }
            if (!logged && answered.size < targets.size) {
                Log.i(TAG, "${answered.size} of ${targets.size} Shure receivers answered")
                logged = true
            }
            _state.value = ShureState(
                bars = answered.mapNotNull { (cell, bars) -> bars?.takeIf { it in 0..5 }?.let { cell to it } }.toMap(),
                answering = answered.size,
                updatedAt = if (answered.isNotEmpty()) System.currentTimeMillis() else _state.value.updatedAt,
            )
            delay(POLL_MS)
        }
    }

    /** Battery bars as the receiver reports them (255 = no transmitter), or an exception if it doesn't answer. */
    private suspend fun readBars(addr: ShureAddress): Int = withContext(Dispatchers.IO) {
        Socket().use { s ->
            // The receivers may be on another subnet behind a router, like the Avantis.
            s.connect(InetSocketAddress(addr.host, PORT), 5_000)
            s.soTimeout = 3_000
            send(s.getOutputStream(), ShureGet.batteryBars(addr.channel))
            val input = s.getInputStream()
            val buf = ByteArray(1024)
            val text = StringBuilder()
            val deadline = System.currentTimeMillis() + 3_000
            while (System.currentTimeMillis() < deadline) {
                val n = try { input.read(buf) } catch (_: java.net.SocketTimeoutException) { break }
                if (n < 0) break
                text.append(String(buf, 0, n, Charsets.US_ASCII))
                parseBars(text.toString(), addr.channel)?.let { return@withContext it }
            }
            throw java.io.IOException("No battery reply from ${addr.host}")
        }
    }

    /** The only write path. It takes a ShureGet, which can only be a read-only request. */
    private fun send(out: OutputStream, cmd: ShureGet) {
        out.write(cmd.text.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    companion object {
        const val PORT = 2202
        const val POLL_MS = 10_000L
        private const val TAG = "Shure"

        /** "< REP 1 BATT_BARS 004 >" -> 4 for channel 1; null when the reply isn't there. */
        fun parseBars(text: String, channel: Int): Int? =
            Regex("<\\s*REP\\s+$channel\\s+BATT_BARS\\s+(\\d+)\\s*>").find(text)?.groupValues?.get(1)?.toIntOrNull()
    }
}
