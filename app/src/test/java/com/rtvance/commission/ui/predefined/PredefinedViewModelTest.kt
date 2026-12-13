package com.rtvance.commission.ui.predefined

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PredefinedViewModelTest {
    private class Fake : ChoreSource {
        val sent = mutableListOf<Triple<Int, String, Int>>()
        val items = listOf(
            PredefinedChore(1, "Wash car", roomCategory = "Outside", baseUnits = "2", advancedPay = false),
            PredefinedChore(2, "Mow", roomCategory = "Outside", baseUnits = "1", advancedPay = true),
            PredefinedChore(3, "Dust", roomCategory = "Living room", baseUnits = "1"),
        )
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        override suspend fun detail(id: Int): ApiResult<Chore> = error("unused")
        override suspend fun predefined() = ApiResult.Ok(items)
        override suspend fun submitPredefined(predefinedId: Int, units: String, images: List<PhotoFile>): ApiResult<Unit> {
            sent += Triple(predefinedId, units, images.size); return ApiResult.Ok(Unit)
        }
    }

    private lateinit var src: Fake

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()); src = Fake() }
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = PredefinedViewModel(src, ChoreChanges())

    @Test fun groupsByCategorySorted() {
        assertEquals(listOf("Living room", "Outside"), vm().state.value.grouped.keys.toList())
    }

    @Test fun submitBlockedWithoutPhoto() {
        val v = vm()
        v.select(src.items[0])
        v.submit()
        assertTrue(src.sent.isEmpty())
    }

    @Test fun unitsFixedWhenNotAdvancedPay() {
        val v = vm()
        v.select(src.items[0])
        v.setUnits(BigDecimal("9"))
        assertEquals(BigDecimal("2"), v.state.value.units)
    }

    @Test fun unitsEditableWhenAdvancedPayAndSubmitSendsThem() {
        val v = vm()
        v.select(src.items[1])
        v.setUnits(BigDecimal("3.5"))
        v.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        v.submit()
        assertEquals(listOf(Triple(2, "3.5", 1)), src.sent)
        assertTrue(v.state.value.submitted)
    }

    @Test fun changingSelectionClearsPhotos() {
        val v = vm()
        v.select(src.items[0])
        v.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        v.select(src.items[2])
        assertTrue(v.state.value.photos.isEmpty())
    }
}
