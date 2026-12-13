package com.rtvance.commission.ui.chores

import com.rtvance.commission.domain.parseAiReview
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.ChoreNote
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChoreDetailViewModelTest {
    private class Fake(var result: ApiResult<Chore>) : ChoreSource {
        var detailCalls = 0
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        override suspend fun detail(id: Int): ApiResult<Chore> { detailCalls++; return result }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun imageUrlSplitsStoredPath() {
        val img = ChoreImage(id = 1, choreId = 12, imagePath = "12/proof/a.webp", imageType = "proof")
        assertEquals("http://h:3001/api/chores/image/12/proof/a.webp", choreImageUrl("http://h:3001/api/", img))
    }

    @Test fun nullImagesAndNotesStillShowContent() {
        val v = ChoreDetailViewModel(5, Fake(ApiResult.Ok(Chore(id = 5, taskName = "x", images = null, notes = null))))
        assertTrue(v.state.value is ChoreDetailUiState.Content)
    }

    @Test fun notFoundIsError() {
        val v = ChoreDetailViewModel(9, Fake(ApiResult.Failure(ApiException(404, "Chore not found"))))
        assertEquals(ChoreDetailUiState.Error("Chore not found"), v.state.value)
    }

    @Test fun unreachableIsError() {
        val v = ChoreDetailViewModel(9, Fake(ApiResult.Unreachable))
        assertEquals(ChoreDetailUiState.Error("Can't reach server"), v.state.value)
    }

    @Test fun fetchesOnceOnOpenAndOnlyAgainOnExplicitRefresh() {
        val f = Fake(ApiResult.Ok(Chore(id = 1)))
        val v = ChoreDetailViewModel(1, f)
        assertEquals(1, f.detailCalls) // each fetch writes a server audit row (T11)
        v.refresh()
        assertEquals(2, f.detailCalls)
    }

    @Test fun aiReviewJsonIsParsed() {
        val n = ChoreNote(noteType = "ai_review", noteText = """{"verdict":"done","speech":"Nice work"}""")
        val r = parseAiReview(n)!!
        assertEquals("done", r.verdict)
        assertEquals("Nice work", r.speech)
    }

    @Test fun malformedAiReviewIsNullNotCrash() {
        assertNull(parseAiReview(ChoreNote(noteType = "ai_review", noteText = "not json")))
        assertNull(parseAiReview(ChoreNote(noteType = "comment", noteText = """{"verdict":"done"}""")))
    }
}
