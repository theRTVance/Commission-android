package com.rtvance.commission.domain

import org.junit.Test
import org.junit.Assert.assertEquals

class TabsTest {
    private val base = listOf(Tab.CHORES, Tab.PROGRESS, Tab.BANK, Tab.HUB, Tab.USERS)

    @Test fun childTabs() = assertEquals(listOf(Tab.CHORES, Tab.PROGRESS, Tab.BANK), tabsFor("child"))
    @Test fun parentTabs() = assertEquals(base, tabsFor("parent"))
    @Test fun adminTabs() = assertEquals(base, tabsFor("admin"))
    @Test fun usersLivesInMenuNotBar() {
        assertEquals(listOf(Tab.CHORES, Tab.PROGRESS, Tab.BANK, Tab.HUB), barTabsFor("admin"))
        assertEquals(tabsFor("child"), barTabsFor("child"))
    }
    @Test fun kioskTabs() = assertEquals(listOf(Tab.CHORES), tabsFor("kiosk"))
    @Test fun unknownRoleGetsChildTabs() = assertEquals(tabsFor("child"), tabsFor("weird"))

    @Test fun adminTabNeedsAdminAndDeveloperMode() {
        assertEquals(base + Tab.ADMIN, tabsFor("admin", devMode = true))
        assertEquals(base, tabsFor("parent", devMode = true))
        assertEquals(tabsFor("child"), tabsFor("child", devMode = true))
        assertEquals(listOf(Tab.CHORES, Tab.PROGRESS, Tab.BANK, Tab.HUB, Tab.ADMIN), barTabsFor("admin", devMode = true))
    }
}
