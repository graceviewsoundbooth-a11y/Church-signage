package org.graceview.tv.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Where ProPresenter is in its Planning Center-linked playlist: the playlist's name, the live item's
 * place among the playlist's Planning Center items (0-based, null when the live item is one
 * ProPresenter added itself), and how many Planning Center items the playlist holds.
 */
data class ProPosition(val playlistName: String, val pcoIndex: Int?, val pcoCount: Int)

/**
 * Finding the plan item ProPresenter is on (BACKLOG.md, "NOW follows ProPresenter more often"):
 * first by its place in the linked playlist, then by looser names. The clock comes last, in
 * GreenRoomLogic.
 */
object ProMatch {
    private val planDate = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US)

    /**
     * The plan item at the live item's place in the playlist, but only when the playlist is this
     * plan's (its name ends with the plan's date, e.g. "December 24, 2026") and it holds exactly as
     * many Planning Center items as the plan. An outdated playlist (items added to the plan since)
     * fails the count check and falls through to names.
     */
    fun byPosition(items: List<PlanItem>, date: LocalDate?, pos: ProPosition?): Int? {
        if (pos == null || date == null) return null
        val idx = pos.pcoIndex ?: return null
        if (!pos.playlistName.trim().endsWith(date.format(planDate), ignoreCase = true)) return null
        if (pos.pcoCount != items.size || idx !in items.indices) return null
        return idx.takeIf { items[it].type != "header" }
    }

    private val synonyms = mapOf("oh" to "o", "sermon" to "message", "giving" to "offering", "dismissal" to "goodbye")
    private val filler = setOf("slide", "slides", "video", "videos", "the", "a", "an", "to", "of", "and", "for", "in", "on")

    /**
     * A title's words for loose matching: lowercase, without the "- [ arrangement ]" tag or anything
     * in brackets or parentheses, apostrophes and underscores joined ("You_ve" = "You've" = "youve"),
     * other punctuation as spaces, a few built-in pairs made the same (Oh = O, Sermon = Message,
     * Giving = Offering, Dismissal = Goodbye), and filler words (Slides, Video, the, to...) left out
     * unless nothing else is left.
     */
    fun words(title: String): List<String> {
        val s = title.lowercase(Locale.US)
            .replace(Regex("\\[[^\\]]*]|\\([^)]*\\)"), " ")
            .replace(Regex("['’_]"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (s.isEmpty()) return emptyList()
        val all = s.split(' ').map { synonyms[it] ?: it }
        return all.filter { it !in filler }.ifEmpty { all }
    }

    /**
     * True when most words agree: 60% of the longer title's words are in the other. A one-word title
     * only has to appear in the other, so "Message" matches "Sermon - Christmas Eve 2026", but
     * "Christmas Eve Offering" doesn't match "Christmas Eve Countdown-1".
     */
    fun looseMatch(a: String, b: String): Boolean {
        val wa = words(a).toSet()
        val wb = words(b).toSet()
        if (wa.isEmpty() || wb.isEmpty()) return false
        val shared = wa.count { it in wb }
        if (minOf(wa.size, wb.size) == 1) return shared == 1
        return shared * 10 >= 6 * maxOf(wa.size, wb.size)
    }
}
