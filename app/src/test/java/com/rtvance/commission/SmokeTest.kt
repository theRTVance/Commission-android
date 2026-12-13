package com.rtvance.commission

import androidx.compose.ui.graphics.Color
import com.rtvance.commission.ui.theme.CommissionColors
import org.junit.Assert.assertEquals
import org.junit.Test

class SmokeTest {
    @Test
    fun themePrimaryIsAccent() {
        assertEquals(Color(0xFF7C3AED), CommissionColors.Accent)
    }
}
