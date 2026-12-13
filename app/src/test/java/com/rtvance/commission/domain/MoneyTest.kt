package com.rtvance.commission.domain

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test fun keepsTrailingZero() = assertEquals("₢0.10", formatMoney(parseMoney("0.10")))
    @Test fun roundsHalfUp() = assertEquals("₢1.01", formatMoney(parseMoney("1.005")))
    @Test fun nullIsZero() = assertEquals(0, parseMoney(null).compareTo(BigDecimal.ZERO))
    @Test fun blankIsZero() = assertEquals(0, parseMoney("  ").compareTo(BigDecimal.ZERO))
    @Test fun garbageIsZero() = assertEquals(0, parseMoney("abc").compareTo(BigDecimal.ZERO))
    @Test fun wholeNumberShowsTwoDecimals() = assertEquals("₢3.00", formatMoney(parseMoney("3")))
}
