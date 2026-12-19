package com.example.ui.data

import com.example.platform.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * A small usage summary per account, so the admin can see how the app is used:
 * first and last day seen, days active, minutes in the last 7 days, letters learned,
 * and how often each game and video folder was opened.
 *
 * Stored in Firestore at usage/{uid}; only the account itself and admins can read it.
 * Counts are kept on the device and the summary is sent at most every few minutes.
 */
object UsageTracker {
    private const val PREFS = "UsageStats"
    private const val PUSH_EVERY_MS = 5 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastPush = 0L

    private fun prefs() = getSharedPreferences(PREFS)
    private fun uid(): String? = PlatformAuth.currentUser()?.uid

    private fun bumpIn(group: String, id: String) {
        val u = uid() ?: return
        val p = prefs()
        val idsKey = "${u}_${group}_ids"
        val ids = p.getStringSet(idsKey, emptySet()) ?: emptySet()
        val countKey = "${u}_${group}_$id"
        p.edit()
            .putStringSet(idsKey, ids + id)
            .putInt(countKey, p.getInt(countKey, 0) + 1)
            .apply()
    }

    private fun counts(u: String, group: String): Map<String, Long> {
        val p = prefs()
        val ids = p.getStringSet("${u}_${group}_ids", emptySet()) ?: emptySet()
        return ids.associateWith { p.getInt("${u}_${group}_$it", 0).toLong() }
    }

    /** Call when the app starts with someone signed in. */
    fun appOpened() = push(force = true)

    /** A game screen was opened. */
    fun gameOpened(gameId: Int) {
        bumpIn("game", gameId.toString())
        push()
    }

    /** A video folder was opened. */
    fun videoOpened(folder: String) {
        bumpIn("video", folder.take(40))
        push()
    }

    /** Sends the summary (at most every few minutes unless [force]). */
    fun push(force: Boolean = false) {
        val user = PlatformAuth.currentUser() ?: return
        val u = user.uid
        val now = currentTimeMillis()
        if (!force && now - lastPush < PUSH_EVERY_MS) return
        lastPush = now
        val p = prefs()
        val today = formatDate(now, "yyyyMMdd")
        val daysKey = "${u}_days"
        val days = (p.getStringSet(daysKey, emptySet()) ?: emptySet()) + today
        val firstKey = "${u}_first_seen"
        val first = p.getLong(firstKey, 0L).takeIf { it > 0 } ?: now
        p.edit().putStringSet(daysKey, days).putLong(firstKey, first).apply()

        val letters = listOf("vowels", "consonants", "numbers", "guninthakshari")
            .sumOf { runCatching { ActivityTracker.learned(it).size }.getOrDefault(0) }
        val fields = mapOf(
            "email" to (user.email ?: ""),
            "firstSeen" to first,
            "lastSeen" to now,
            "daysActive" to days.size.toLong(),
            "minutesLast7" to runCatching { ActivityTracker.lastSevenDays().sumOf { it.minutes } }.getOrDefault(0).toLong(),
            "streak" to runCatching { ActivityTracker.streakDays() }.getOrDefault(0).toLong(),
            "lettersLearned" to letters.toLong(),
            "accuracy" to (runCatching { ActivityTracker.accuracyPercent() }.getOrNull()?.toLong() ?: -1L),
            "games" to counts(u, "game"),
            "videos" to counts(u, "video"),
            "updatedAt" to now
        )
        scope.launch { runCatching { CloudStore.update("usage/$u", fields) } }
    }
}

/** One account's usage summary, as the admin screen shows it. */
data class UsageSummary(
    val uid: String,
    val email: String,
    val firstSeen: Long,
    val lastSeen: Long,
    val daysActive: Int,
    val minutesLast7: Int,
    val streak: Int,
    val lettersLearned: Int,
    val accuracy: Int,
    val games: Map<String, Int>,
    val videos: Map<String, Int>
) {
    companion object {
        @Suppress("UNCHECKED_CAST")
        private fun counts(v: Any?): Map<String, Int> =
            (v as? Map<String, Any?>).orEmpty().mapValues { (it.value as? Long)?.toInt() ?: 0 }

        fun from(uid: String, m: Map<String, Any?>) = UsageSummary(
            uid = uid,
            email = m.str("email") ?: "",
            firstSeen = m.long("firstSeen"),
            lastSeen = m.long("lastSeen"),
            daysActive = m.long("daysActive").toInt(),
            minutesLast7 = m.long("minutesLast7").toInt(),
            streak = m.long("streak").toInt(),
            lettersLearned = m.long("lettersLearned").toInt(),
            accuracy = (m["accuracy"] as? Long)?.toInt() ?: -1,
            games = counts(m["games"]),
            videos = counts(m["videos"])
        )
    }
}

suspend fun loadUsage(): List<UsageSummary> =
    CloudStore.list("usage").map { (id, m) -> UsageSummary.from(id, m) }.sortedByDescending { it.lastSeen }
