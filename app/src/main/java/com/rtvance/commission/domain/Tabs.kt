package com.rtvance.commission.domain

enum class Tab(val label: String, val emoji: String) {
    CHORES("Chores", "📋"),
    PROGRESS("Progress", "📊"),
    BANK("Bank", "💰"),
    HUB("Parent Hub", "👪"),
    USERS("Users", "👥"),
    ADMIN("Admin", "🛠️"),
}

/** The Admin tab only exists for an admin who switched Developer Mode on (ParentApp.jsx TABS). */
fun tabsFor(role: String, devMode: Boolean = false): List<Tab> = when (role) {
    "parent", "admin" -> Tab.entries.filter { it != Tab.ADMIN || (devMode && role == "admin") }
    "kiosk" -> listOf(Tab.CHORES)
    else -> listOf(Tab.CHORES, Tab.PROGRESS, Tab.BANK)
}

/** Tabs shown in the bottom bar; Users lives in the header menu instead. */
fun barTabsFor(role: String, devMode: Boolean = false): List<Tab> = tabsFor(role, devMode).filter { it != Tab.USERS }
