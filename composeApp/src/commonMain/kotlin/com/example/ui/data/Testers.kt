package com.example.ui.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which accounts are testers, so the admin lists can show real families only.
 *
 * A tester is: anyone who joined before the public launch (testers, family, Google's reviewers),
 * Google's automatic test accounts, or anyone the admin marked as a tester.
 * The admin can also mark an early account as a real family.
 * Manual choices are kept in Firestore at config/testers (admins write, the app only reads).
 */
object Testers {
    /** 11 Dec 2026, 00:00 India time: the day after the app went public. */
    const val PUBLIC_LAUNCH = 1796927400000L

    private val _marked = MutableStateFlow<Set<String>>(emptySet())
    private val _real = MutableStateFlow<Set<String>>(emptySet())
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    @Suppress("UNCHECKED_CAST")
    private fun ids(v: Any?): Set<String> = (v as? List<Any?>).orEmpty().mapNotNull { it as? String }.toSet()

    suspend fun load() {
        val d = runCatching { CloudStore.get("config/testers") }.getOrNull()
        _marked.value = ids(d?.get("testers"))
        _real.value = ids(d?.get("real"))
        _version.value += 1
    }

    fun isTester(uid: String, email: String, joinedAt: Long): Boolean = when {
        uid in _real.value -> false
        uid in _marked.value -> true
        email.endsWith("cloudtestlabaccounts.com", ignoreCase = true) -> true
        joinedAt in 1 until PUBLIC_LAUNCH -> true
        else -> false
    }

    fun isTester(s: SubscriptionManager.Subscriber): Boolean = isTester(s.uid, s.email, s.joinedAt)

    /** Mark an account as a tester (true) or a real family (false). */
    suspend fun mark(uid: String, tester: Boolean) {
        val marked = if (tester) _marked.value + uid else _marked.value - uid
        val real = if (tester) _real.value - uid else _real.value + uid
        CloudStore.update("config/testers", mapOf("testers" to marked.toList(), "real" to real.toList()))
        _marked.value = marked
        _real.value = real
        _version.value += 1
    }
}
