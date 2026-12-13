package com.rtvance.commission.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PushRulesTest {
    @Test fun noTitleMeansNothingToShow() {
        assertNull(alertFromPush(emptyMap()))
        assertNull(alertFromPush(mapOf("title" to "  ", "body" to "x")))
    }

    @Test fun titleAndBodyBecomeTheAlert() {
        val a = alertFromPush(mapOf("title" to "Chore done", "body" to "Dishes", "tag" to "chore-5"))!!
        assertEquals("Chore done", a.title); assertEquals("Dishes", a.text)
    }

    @Test fun sameTagReplacesTheEarlierNotification() {
        val a = alertFromPush(mapOf("title" to "One waiting", "tag" to "review"))!!
        val b = alertFromPush(mapOf("title" to "Two waiting", "tag" to "review"))!!
        assertEquals(a.id, b.id)
        assertNotNull(alertFromPush(mapOf("title" to "No tag")))
    }

    @Test fun typeAndChoreIdComeThroughSoANagIsLoudAndTapOpensTheChore() {
        val a = alertFromPush(mapOf("title" to "Dishes", "type" to "nag", "choreId" to "42"))!!
        assertEquals("nag", a.type); assertEquals(42, a.choreId)
        val b = alertFromPush(mapOf("title" to "Hi", "choreId" to "oops"))!!
        assertNull(b.type); assertNull(b.choreId)
    }
}
