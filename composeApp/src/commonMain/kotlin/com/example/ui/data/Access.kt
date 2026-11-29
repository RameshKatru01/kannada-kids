package com.example.ui.data

import com.example.data.LetterData
import com.example.platform.*
import com.example.ui.progress.GameInfo
import com.example.ui.progress.GameProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One place that decides what a child can open.
 *
 * Two kinds of lock, never shown together:
 *  - Progress (🔒): not reached yet. Letters open one by one; Consonants opens after all vowels,
 *    Ka-kaa after all consonants; a game level needs a star on the level before.
 *  - Plan (👑): not in the free plan. Free = learning the whole alphabet:
 *      · every vowel, consonant and number (they still open one by one as the child learns),
 *        plus a taster of Ka-kaa (the whole ಕ row) and Ottakshara (the first letter)
 *      · videos: Vowels, Consonants, Numbers, Animals, Fruits, Colours
 *      · games: Feed the Monster (vowels, consonants, numbers), Match the Letter and
 *        Listen & Choose levels 1–3; Tap & Learn, Memory Flip, Write My Name, Count with Me,
 *        Mouse Pop, Akshara Piano, Fruit Market 360° (some have Gold parts inside); 3 runs a day of Balloon Pop
 *        and Letter Dash
 *      · vowel worksheets and every section's cover and certificate
 *    Gold = Ka-kaa and Ottakshara, word games, the other videos, levels 4+, unlimited runs,
 *    car-ride chapters after Fruits, all worksheets. Free sections are the ones sponsors can put their name on.
 *
 * Premium (Gold) = an active store subscription, free time given in Admin, a Gold plan set by
 * an admin, or being an admin. Every family gets a 15-day free Gold trial with no card (see SubscriptionManager.FREE_TRIAL_DAYS).
 *
 * Admins never see either lock: every island, letter, game, level and video is open for them.
 *
 * Parents can change the order in Parent corner → Learning path.
 */
object Access {

    enum class State { Open, NeedsProgress, NeedsPremium }

    // ---- Who is this, and are they Gold? ----

    private fun prefs() = getSharedPreferences("AppProgress")
    private fun user(): String = prefs().getString("last_active_user", "guest") ?: "guest"

    /** Signed in as an admin (checked against both the saved user and the signed-in account). */
    fun isAdmin(): Boolean =
        UserManager.isAdmin(user()) || UserManager.isAdmin(PlatformAuth.currentUser()?.email)

    /**
     * Test accounts that always have Gold (for trying the full app without buying).
     * Remove an address here when it is no longer needed.
     */
    private val testGoldEmails = setOf("neeraja.katru@gmail.com")

    fun isTestGold(): Boolean {
        val signedIn = PlatformAuth.currentUser()?.email?.trim()?.lowercase()
        return signedIn != null && signedIn in testGoldEmails
    }

    fun isPremium(): Boolean {
        if (SubscriptionManager.state.value.hasPremium) return true
        if (isAdmin()) return true
        if (isTestGold()) return true
        val email = user().trim().lowercase()
        val p = prefs()
        return listOf("kn", "en", "hi").any { (p.getString("${it}_subscriptionPlan_$email", "") ?: "").equals("Gold", true) }
    }

    // ---- Parent settings (Parent corner → Learning path) ----

    private val _version = MutableStateFlow(0)
    /** Bumps when a parent setting changes, so screens redraw. */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** "Everything open": no progress locks at all (plan locks still apply). */
    var everythingOpen: Boolean
        get() = prefs().getBoolean("${user()}_path_open", false)
        set(v) { prefs().edit().putBoolean("${user()}_path_open", v).apply(); _version.value += 1 }

    /** 0 = from the beginning, 1 = from Consonants, 2 = from Ka-kaa, 3 = from Ottakshara (earlier islands open). */
    var startFrom: Int
        get() = prefs().getInt("${user()}_${com.example.data.Lang.keyPrefix}path_start", 0)
        set(v) { prefs().edit().putInt("${user()}_${com.example.data.Lang.keyPrefix}path_start", v.coerceIn(0, 3)).apply(); _version.value += 1 }

    /** Game levels need a star on the level before. */
    var levelsNeedStar: Boolean
        get() = prefs().getBoolean("${user()}_path_level_star", true)
        set(v) { prefs().edit().putBoolean("${user()}_path_level_star", v).apply(); _version.value += 1 }

    // ---- Islands and letters ----

    val islandOrder = listOf("vowels", "consonants", "guninthakshari", "numbers", "ottakshara")

    fun total(type: String): Int = when (type) {
        "vowels" -> LetterData.vowels.size
        "consonants", "guninthakshari" -> LetterData.consonants.size
        "numbers" -> LetterData.numbers.size
        "ottakshara" -> com.example.data.OttaksharaData.letters.size
        else -> 0
    }

    private fun allLearned(type: String): Boolean {
        val n = total(type)
        val done = ActivityTracker.learned(type)
        return n > 0 && (0 until n).all { it in done }
    }

    /** Whole island skipped by "Start from" (all its letters count as open). */
    private fun skipped(type: String): Boolean = when (type) {
        "vowels" -> startFrom >= 1
        "consonants" -> startFrom >= 2
        "guninthakshari" -> startFrom >= 3
        else -> false
    }

    /** Progress only (ignores the plan). */
    fun islandReached(type: String): Boolean = everythingOpen || when (type) {
        "vowels", "numbers" -> true
        "consonants" -> startFrom >= 1 || allLearned("vowels")
        "guninthakshari" -> startFrom >= 2 || allLearned("consonants")
        "ottakshara" -> startFrom >= 3 || allLearned("guninthakshari")
        else -> true
    }

    /** What the island needs before it opens, for the "locked" bubble. */
    fun islandHint(type: String): String = when (type) {
        "consonants" -> {
            val left = total("vowels") - ActivityTracker.learned("vowels").count { it < total("vowels") }
            "Learn $left more ${if (left == 1) "vowel" else "vowels"} to open Consonants!"
        }
        "guninthakshari" -> {
            val left = total("consonants") - ActivityTracker.learned("consonants").count { it < total("consonants") }
            "Learn $left more ${if (left == 1) "consonant" else "consonants"} to open ${com.example.data.Lang.islandName("guninthakshari")}!"
        }
        "ottakshara" -> {
            val left = total("guninthakshari") - ActivityTracker.learned("guninthakshari").count { it < total("guninthakshari") }
            "Finish $left more ${com.example.data.Lang.islandName("guninthakshari")} ${if (left == 1) "row" else "rows"} to open ${com.example.data.Lang.islandName("ottakshara")}!"
        }
        else -> ""
    }

    /**
     * Vowels, consonants and numbers follow the learning order for everyone. Free users can always
     * open Ka-kaa and Ottakshara to try the taster (the rest shows the crown).
     */
    fun island(type: String): State = when {
        isAdmin() -> State.Open
        // Ka-kaa and Ottakshara: free users can always open the island to try the taster
        !isPremium() && type !in freeIslands -> State.Open
        islandReached(type) -> State.Open
        else -> State.NeedsProgress
    }

    /** Islands that are free in full (letters still open one by one). */
    val freeIslands = setOf("vowels", "consonants", "numbers")

    /** First letter of [type] not learned yet (where "Next" goes). */
    fun nextIndex(type: String): Int {
        val done = ActivityTracker.learned(type)
        return (0 until total(type)).firstOrNull { it !in done } ?: 0
    }

    /** Progress only: letters open one by one (every letter before it is learned). */
    fun letterReached(type: String, index: Int): Boolean {
        if (everythingOpen || skipped(type)) return true
        if (!islandReached(type)) return false
        val done = ActivityTracker.learned(type)
        return index in done || index <= nextIndex(type)
    }

    fun letter(type: String, index: Int): State {
        if (isAdmin()) return State.Open
        if (!isPremium() && type !in freeIslands) return if (index == 0) State.Open else State.NeedsPremium
        return if (letterReached(type, index)) State.Open else State.NeedsProgress
    }

    /** In Ka-kaa, the whole ಕ row is free (ಕ ಕಾ ಕಿ …); the other rows need Gold. */
    fun kaKaaSign(consonantIndex: Int, signIndex: Int): State {
        val base = letter("guninthakshari", consonantIndex)
        if (base != State.Open) return base
        return if (isPremium() || consonantIndex == 0) State.Open else State.NeedsPremium
    }

    // ---- Games ----

    private val endless = setOf(12, 23)          // Musical Balloon Pop, Letter Dash
    private val freeMonsters = setOf(1, 2, 4)    // Feed the Monster: vowels, consonants, numbers (Ka-kaa is Gold)
    /** Games with levels whose first [FREE_LEVELS] levels are free. */
    private val freeLevelGames = freeMonsters + setOf(11, 19)   // + Match the Letter, Listen & Choose
    /** Games without levels that open for everyone (some keep Gold parts inside). */
    private val openGames = setOf(24, 25, 26, 27, 28, 29, 30)
    const val FREE_LEVELS = 3
    /** Runs a day of each endless game for free users. */
    const val FREE_RUNS_PER_DAY = 3

    /** Can this game be opened at all (its level map, or the game itself for games without levels)? */
    fun game(game: GameInfo): State = when {
        isPremium() -> State.Open
        game.id in freeLevelGames || game.id in endless -> State.Open
        // Tap & Learn: fruit market free, other scenes Gold. Memory Flip: Easy free, Medium / Hard Gold.
        // Mouse Pop: Vowels free, Consonants / Mixed Gold. Write My Name, Count with Me, Akshara Piano: free.
        game.id in openGames -> State.Open
        else -> State.NeedsPremium
    }

    fun level(game: GameInfo, level: Int): State {
        if (isAdmin()) return State.Open
        if (level > 1 && levelsNeedStar && !everythingOpen && GameProgress.stars(game, level - 1) == 0) return State.NeedsProgress
        if (isPremium()) return State.Open
        return if (game.id in freeLevelGames && level <= FREE_LEVELS) State.Open else State.NeedsPremium
    }

    private fun runKey(gameId: Int) = "${user()}_free_runs_${gameId}_${formatDate(currentTimeMillis(), "yyyyMMdd")}"

    /** Free users get [FREE_RUNS_PER_DAY] runs a day of the endless games. */
    fun endlessRunLeft(gameId: Int): Boolean =
        gameId !in endless || isPremium() || prefs().getInt(runKey(gameId), 0) < FREE_RUNS_PER_DAY

    fun useEndlessRun(gameId: Int) {
        if (gameId in endless && !isPremium()) {
            val used = prefs().getInt(runKey(gameId), 0)
            prefs().edit().putInt(runKey(gameId), used + 1).apply()
        }
    }

    fun isEndless(gameId: Int) = gameId in endless

    // ---- Videos ----

    /** Free video folders (also the ones sponsors can put their name on). */
    private val freeFolders = setOf("vowels", "consonants", "numbers", "animals", "fruits", "colours")

    fun videoFolder(folder: String): State =
        if (isPremium() || folder.trim().lowercase() in freeFolders) State.Open else State.NeedsPremium

    // ---- Printable worksheets ----

    /**
     * A worksheet file covering the letters at [itemIndexes] of one section. Free: the cover /
     * starter kit and every section's cover and certificate (no letters), plus the vowel sheets
     * (the caller says so with [freeSection]).
     */
    fun worksheet(itemIndexes: List<Int>, freeSection: Boolean = false): State =
        if (isPremium() || freeSection || itemIndexes.isEmpty()) State.Open else State.NeedsPremium

    // ---- Asking for things (shown by AppNavigation) ----

    data class Prompt(val title: String, val message: String, val premium: Boolean)

    private val _prompt = MutableStateFlow<Prompt?>(null)
    val prompt: StateFlow<Prompt?> = _prompt.asStateFlow()

    /** Crown tapped: "This is in the Gold pack. Ask a grown-up!" */
    fun askGrownUp(message: String = "Ka-kaa, word games and lots more videos are waiting!") {
        _prompt.value = Prompt("This is in the Gold pack", message, premium = true)
    }

    /** Padlock tapped: say what to do next. */
    fun showHint(message: String) {
        _prompt.value = Prompt("Not yet!", message, premium = false)
    }

    fun dismissPrompt() { _prompt.value = null }

    // ---- "New island opened!" ----

    /** An island the child has just opened by learning (shown once). */
    fun newlyOpenedIsland(): String? {
        if (isAdmin() || everythingOpen) return null
        val before = mapOf("consonants" to "vowels", "guninthakshari" to "consonants", "ottakshara" to "guninthakshari")
        return before.keys.firstOrNull { type ->
            !skipped(before.getValue(type)) &&
                islandReached(type) && !prefs().getBoolean("${user()}_celebrated_${com.example.data.Lang.keyPrefix}$type", false)
        }
    }

    fun markCelebrated(type: String) {
        prefs().edit().putBoolean("${user()}_celebrated_${com.example.data.Lang.keyPrefix}$type", true).apply()
        _version.value += 1
    }
}
