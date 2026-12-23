package com.example.ui.data

import com.example.platform.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Data model representing a registered user and their subscription plan details.
 */
data class AppUser(
    val email: String,
    val displayName: String,
    val plan: String, // e.g. "Gold (Annual)", "Silver (Annual)", "Gold (Lifetime Admin)", "Free Explorer"
    val expiryDate: String, // e.g. "17 Oct 2027", "Permanent (No Expiry)"
    val expiryTimestamp: Long, // timestamp in ms; 0 for lifetime free, Long.MAX_VALUE for permanent admin
    val role: String = "User", // "Admin" or "User"
    val joinedDate: String = "15 Jan 2026",
    val status: String = "Active" // "Active", "Expiring Soon", "Expired"
) {
    val isAdmin: Boolean
        get() = role.equals("Admin", ignoreCase = true) ||
                email.equals(UserManager.PRIMARY_ADMIN_EMAIL, ignoreCase = true)

    val isGold: Boolean
        get() = plan.contains("Gold", ignoreCase = true)

    val isSilver: Boolean
        get() = plan.contains("Silver", ignoreCase = true)

    val isExpired: Boolean
        get() = expiryTimestamp > 0 && expiryTimestamp != Long.MAX_VALUE && currentTimeMillis() > expiryTimestamp

    /**
     * Checks if the user has one of the allowed unlocked profiles: Admin, Gold, or Silver.
     * Expired users (unless Admin) are considered locked.
     */
    val hasAllowedProfile: Boolean
        get() = (isAdmin || isGold || isSilver) && (!isExpired || isAdmin)

    val daysRemaining: Long
        get() {
            if (expiryTimestamp == 0L || expiryTimestamp == Long.MAX_VALUE) return Long.MAX_VALUE
            val diff = expiryTimestamp - currentTimeMillis()
            return if (diff > 0) diff / (24 * 3600 * 1000) else 0L
        }
}

/**
 * Central repository managing app users, subscription plans, expiry dates, and administrative roles.
 */
object UserManager {
    const val PRIMARY_ADMIN_EMAIL = "ramesh.katru01@gmail.com"
    private const val PREFS_NAME = "UserManagerPrefs"
    private const val KEY_USERS_JSON = "key_users_json"

    private val _usersFlow = MutableStateFlow<List<AppUser>>(emptyList())
    val usersFlow: StateFlow<List<AppUser>> = _usersFlow.asStateFlow()

    /**
     * Checks if the given email corresponds to an assigned Administrator.
     * Assigns ramesh.katru01@gmail.com as the primary admin.
     */
    fun isAdmin(email: String?): Boolean {
        if (email.isNullOrBlank()) return false
        val clean = email.trim().lowercase()
        if (clean == PRIMARY_ADMIN_EMAIL.lowercase()) return true
        // Only the online admin list (Firestore admins/, protected by the rules). The local user
        // list's "role" is saved on the device and can be edited, so it doesn't make anyone admin.
        return clean in AdminRoles.cloudAdmins.value
    }

    /**
     * Checks if the user is logged in as a guest.
     */
    fun isGuest(email: String?): Boolean {
        // Locks in the app are based on "is this a guest?"; while everything is unlocked nobody is locked.
        if (FeatureFlags.UNLOCK_ALL) return false
        if (email.isNullOrBlank()) return true
        val clean = email.trim().lowercase()
        return clean == "guest" ||
                clean.startsWith("guest.") ||
                clean.contains("guest") ||
                clean.startsWith("guest_") ||
                clean == "guest.explorer@funbets.com"
    }

    /**
     * Initializes the user database. If empty, seeds initial users and assigns ramesh.katru01@gmail.com as Admin.
     */
    fun init(context: Context) {
        val prefs = getSharedPreferences(PREFS_NAME)
        val jsonStr = prefs.getString(KEY_USERS_JSON, null)
        if (jsonStr.isNullOrBlank()) {
            // No made-up demo users: start with the owner only
            val seeded = listOf(createPrimaryAdmin())
            saveUsers(prefs, seeded)
            _usersFlow.value = seeded
        } else {
            val list = parseUsersJson(jsonStr)
            // Ensure primary admin is always present and marked as Admin
            val hasPrimaryAdmin = list.any { it.email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true) }
            val finalList = if (!hasPrimaryAdmin) {
                listOf(createPrimaryAdmin()) + list
            } else {
                list.map {
                    if (it.email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)) {
                        it.copy(role = "Admin", plan = "Gold (Lifetime Admin)", expiryDate = "Permanent (No Expiry)", expiryTimestamp = Long.MAX_VALUE)
                    } else it
                }
            }
            saveUsers(prefs, finalList)
            _usersFlow.value = finalList
        }
    }

    /**
     * Called whenever a user logs in. If they are a new user, register them; if existing, update active details.
     */
    fun onUserLoggedIn(context: Context, email: String, displayName: String?) {
        init(context)
        val cleanEmail = email.trim()
        val name = displayName?.takeIf { it.isNotBlank() } ?: cleanEmail.substringBefore("@")
            .replace(".", " ")
            .split(" ")
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.toMutableList()
        val existingIndex = currentList.indexOfFirst { it.email.equals(cleanEmail, ignoreCase = true) }

        if (existingIndex >= 0) {
            val existing = currentList[existingIndex]
            val isPrimaryAdmin = cleanEmail.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
            val updated = existing.copy(
                displayName = if (existing.displayName.isNotBlank()) existing.displayName else name,
                role = if (isPrimaryAdmin) "Admin" else existing.role
            )
            currentList[existingIndex] = updated
        } else {
            val isPrimaryAdmin = cleanEmail.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
            val expiryCal = addToDate(currentTimeMillis(), years = 1)
            val expiryStr = if (isPrimaryAdmin) "Permanent (No Expiry)" else "Unlimited Free"
            val expiryTimestamp = if (isPrimaryAdmin) Long.MAX_VALUE else 0L
            val newUser = AppUser(
                email = cleanEmail,
                displayName = name,
                plan = if (isPrimaryAdmin) "Gold (Lifetime Admin)" else "Free Explorer",
                expiryDate = expiryStr,
                expiryTimestamp = expiryTimestamp,
                role = if (isPrimaryAdmin) "Admin" else "User",
                joinedDate = formatDate(currentTimeMillis()),
                status = "Active"
            )
            currentList.add(0, newUser)
        }

        saveUsers(prefs, currentList)
        _usersFlow.value = currentList
    }

    /**
     * Updates an existing user's subscription plan and expiry date.
     */
    fun updateUserPlan(context: Context, email: String, newPlan: String, durationDays: Int = 365) {
        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.email.equals(email, ignoreCase = true) }

        val expiryCal = addToDate(currentTimeMillis(), days = durationDays)
        val expiryStr = if (durationDays <= 0 || newPlan.contains("Free", ignoreCase = true)) {
            "Unlimited Free"
        } else if (newPlan.contains("Lifetime", ignoreCase = true)) {
            "Permanent (No Expiry)"
        } else {
            formatDate(expiryCal)
        }
        val expiryTimestamp = if (durationDays <= 0 || newPlan.contains("Free", ignoreCase = true)) {
            0L
        } else if (newPlan.contains("Lifetime", ignoreCase = true)) {
            Long.MAX_VALUE
        } else {
            expiryCal
        }

        if (index >= 0) {
            val existing = currentList[index]
            val updated = existing.copy(
                plan = newPlan,
                expiryDate = expiryStr,
                expiryTimestamp = expiryTimestamp,
                status = "Active"
            )
            currentList[index] = updated
        } else {
            val newUser = AppUser(
                email = email,
                displayName = email.substringBefore("@"),
                plan = newPlan,
                expiryDate = expiryStr,
                expiryTimestamp = expiryTimestamp,
                role = if (email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)) "Admin" else "User",
                joinedDate = formatDate(currentTimeMillis()),
                status = "Active"
            )
            currentList.add(newUser)
        }

        saveUsers(prefs, currentList)
        _usersFlow.value = currentList

        // Synchronize with AppProgress SharedPreferences so the app features react immediately
        try {
            val appProgress = getSharedPreferences("AppProgress")
            val langCode = "kn"
            val shortPlan = when {
                newPlan.contains("Gold", ignoreCase = true) -> "Gold"
                newPlan.contains("Silver", ignoreCase = true) -> "Silver"
                newPlan.contains("Admin", ignoreCase = true) -> "Admin"
                else -> "Free"
            }
            appProgress.edit().putString("${langCode}_subscriptionPlan_$email", shortPlan).apply()
        } catch (e: Exception) {
            Log.e("UserManager", "Failed to sync with AppProgress", e)
        }
    }

    /**
     * Updates a user with explicit custom expiry date string and timestamp.
     */
    fun updateUserCustomExpiry(
        context: Context,
        email: String,
        newPlan: String,
        expiryDateStr: String,
        expiryTimestamp: Long,
        role: String = "User"
    ) {
        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.email.equals(email, ignoreCase = true) }

        val isPrimaryAdmin = email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
        val finalRole = if (isPrimaryAdmin) "Admin" else role

        if (index >= 0) {
            val existing = currentList[index]
            val updated = existing.copy(
                plan = newPlan,
                expiryDate = expiryDateStr,
                expiryTimestamp = expiryTimestamp,
                role = finalRole,
                status = if (expiryTimestamp > 0 && expiryTimestamp != Long.MAX_VALUE && currentTimeMillis() > expiryTimestamp) "Expired" else "Active"
            )
            currentList[index] = updated
        } else {
            val newUser = AppUser(
                email = email,
                displayName = email.substringBefore("@"),
                plan = newPlan,
                expiryDate = expiryDateStr,
                expiryTimestamp = expiryTimestamp,
                role = finalRole,
                joinedDate = formatDate(currentTimeMillis()),
                status = "Active"
            )
            currentList.add(newUser)
        }

        saveUsers(prefs, currentList)
        _usersFlow.value = currentList
    }

    /**
     * Adds a brand new user to the system.
     */
    fun addNewUser(
        context: Context,
        email: String,
        displayName: String,
        plan: String,
        durationMonths: Int
    ): Boolean {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isEmpty()) return false

        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.toMutableList()

        if (currentList.any { it.email.equals(cleanEmail, ignoreCase = true) }) {
            return false // User already exists
        }

        val expiryCal = addToDate(currentTimeMillis(), months = durationMonths)
        val expiryStr = if (plan.contains("Free", ignoreCase = true)) {
            "Unlimited Free"
        } else {
            formatDate(expiryCal)
        }
        val expiryTs = if (plan.contains("Free", ignoreCase = true)) 0L else expiryCal
        val isPrimaryAdmin = cleanEmail == PRIMARY_ADMIN_EMAIL.lowercase()

        val newUser = AppUser(
            email = cleanEmail,
            displayName = displayName.ifBlank { cleanEmail.substringBefore("@") },
            plan = plan,
            expiryDate = if (isPrimaryAdmin) "Permanent (No Expiry)" else expiryStr,
            expiryTimestamp = if (isPrimaryAdmin) Long.MAX_VALUE else expiryTs,
            role = if (isPrimaryAdmin) "Admin" else "User",
            joinedDate = formatDate(currentTimeMillis()),
            status = "Active"
        )
        currentList.add(0, newUser)
        saveUsers(prefs, currentList)
        _usersFlow.value = currentList
        return true
    }

    /**
     * Toggles administrative privileges for a user.
     * Note: Primary admin ramesh.katru01@gmail.com cannot be downgraded.
     */
    fun toggleAdminRole(context: Context, email: String) {
        if (email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)) return

        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.toMutableList()
        val index = currentList.indexOfFirst { it.email.equals(email, ignoreCase = true) }
        if (index >= 0) {
            val user = currentList[index]
            val newRole = if (user.role.equals("Admin", ignoreCase = true)) "User" else "Admin"
            currentList[index] = user.copy(role = newRole)
            saveUsers(prefs, currentList)
            _usersFlow.value = currentList
        }
    }

    /**
     * Removes a user from the directory.
     */
    fun deleteUser(context: Context, email: String) {
        if (email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)) return
        val prefs = getSharedPreferences(PREFS_NAME)
        val currentList = _usersFlow.value.filterNot { it.email.equals(email, ignoreCase = true) }
        saveUsers(prefs, currentList)
        _usersFlow.value = currentList
    }

    private fun createPrimaryAdmin(): AppUser {
        return AppUser(
            email = PRIMARY_ADMIN_EMAIL,
            displayName = "Ramesh Kartru",
            plan = "Gold (Lifetime Admin)",
            expiryDate = "Permanent (No Expiry)",
            expiryTimestamp = Long.MAX_VALUE,
            role = "Admin",
            joinedDate = "01 Jan 2026",
            status = "Active"
        )
    }

    private fun saveUsers(prefs: SharedPreferences, users: List<AppUser>) {
        val array = buildJsonArray {
            users.forEach { user ->
                add(buildJsonObject {
                    put("email", user.email)
                    put("displayName", user.displayName)
                    put("plan", user.plan)
                    put("expiryDate", user.expiryDate)
                    put("expiryTimestamp", user.expiryTimestamp)
                    put("role", user.role)
                    put("joinedDate", user.joinedDate)
                    put("status", user.status)
                })
            }
        }
        prefs.edit().putString(KEY_USERS_JSON, array.toString()).apply()
    }

    private fun JsonObject.optString(key: String, fallback: String = ""): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: fallback

    private fun JsonObject.optLong(key: String, fallback: Long = 0L): Long =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: fallback

    private fun parseUsersJson(jsonStr: String): List<AppUser> {
        val list = mutableListOf<AppUser>()
        try {
            val array = Json.parseToJsonElement(jsonStr).jsonArray
            for (element in array) {
                val obj = element as? JsonObject ?: continue
                list.add(
                    AppUser(
                        email = obj.optString("email"),
                        displayName = obj.optString("displayName"),
                        plan = obj.optString("plan", "Free Explorer"),
                        expiryDate = obj.optString("expiryDate", "Unlimited Free"),
                        expiryTimestamp = obj.optLong("expiryTimestamp", 0L),
                        role = obj.optString("role", "User"),
                        joinedDate = obj.optString("joinedDate", "15 Jan 2026"),
                        status = obj.optString("status", "Active")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("UserManager", "Error parsing users JSON", e)
        }
        return list
    }
}
