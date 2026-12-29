package com.example.service

import java.util.Collections

/**
 * Process-wide state shared between MainActivity/FriendBookViewModel and
 * FriendBookRealtimeService so background alerts and foreground UI never
 * duplicate ringtones or notifications.
 */
object RealtimeNotificationCoordinator {
    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var openConversationId: String? = null

    @Volatile
    var activeCallId: String? = null

    @Volatile
    var activeUserId: String? = null

    private val shownLock = Any()
    private val shownNotifIds: MutableSet<String> = Collections.newSetFromMap(
        object : LinkedHashMap<String, Boolean>(256, 0.75f, false) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > 500
        }
    )

    fun markNotificationAlreadySeen(id: String) {
        if (id.isBlank()) return
        synchronized(shownLock) {
            shownNotifIds.add(id)
        }
    }

    /** Returns true if this caller is the first to claim showing [id]. */
    fun tryMarkNotificationShown(id: String): Boolean {
        if (id.isBlank()) return false
        synchronized(shownLock) {
            return shownNotifIds.add(id)
        }
    }

    fun clear() {
        isAppInForeground = false
        openConversationId = null
        activeCallId = null
        activeUserId = null
        synchronized(shownLock) {
            shownNotifIds.clear()
        }
    }
}
