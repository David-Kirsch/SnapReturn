package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.repository.AssistantRepository
import com.davidkirsch.snapreturn.domain.model.AssistantDailyLimitException
import com.davidkirsch.snapreturn.domain.model.AssistantMessage
import com.davidkirsch.snapreturn.domain.model.AssistantReply
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.verify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val repository = mockk<AssistantRepository>(relaxed = true)
    private val preferences = mockk<PreferenceManager>(relaxed = true)
    private val analytics = mockk<AnalyticsManager>(relaxed = true)

    private val savedQuestion = AssistantMessage("q1", AssistantMessage.Role.USER, "Can I return my headphones?", 1L)
    private val answer = AssistantMessage("a1", AssistantMessage.Role.ASSISTANT, "Yes, until Oct 12.", 2L)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        coEvery { repository.loadHistory() } returns Result.success(emptyList())
        every { preferences.assistantAiNoticeAccepted } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sending a question shows the saved question and the reply`() = runTest {
        coEvery { repository.ask(any()) } returns Result.success(AssistantReply(savedQuestion, answer, 4, 5))
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.onInputChange("Can I return my headphones?")
        viewModel.send()
        assertTrue(viewModel.uiState.value.isThinking)
        assertEquals("", viewModel.uiState.value.inputText)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isThinking)
        assertEquals(listOf(savedQuestion, answer), state.messages)
        coVerify { repository.ask("Can I return my headphones?") }
    }

    @Test
    fun `hitting the daily limit restores the question and blocks sending`() = runTest {
        coEvery { repository.ask(any()) } returns Result.failure(AssistantDailyLimitException(5))
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.onInputChange("One more question")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.dailyLimitReached)
        assertEquals(5, state.dailyLimit)
        assertEquals("One more question", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertFalse(state.canSend)
    }

    @Test
    fun `a failed send shows an error and keeps the typed text`() = runTest {
        coEvery { repository.ask(any()) } returns Result.failure(RuntimeException("offline"))
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.onInputChange("Hello")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.error)
        assertEquals("Hello", state.inputText)
        assertTrue(state.messages.isEmpty())
    }

    @Test
    fun `tapping a starter question sends it without touching the input`() = runTest {
        coEvery { repository.ask(any()) } returns Result.success(AssistantReply(savedQuestion, answer, 4, 5))
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.onInputChange("draft")
        viewModel.send(suggestion = "How do I file a warranty claim?")
        advanceUntilIdle()

        assertEquals("draft", viewModel.uiState.value.inputText)
        coVerify { repository.ask("How do I file a warranty claim?") }
    }

    @Test
    fun `rating twice clears it, and a failed save rolls back`() = runTest {
        coEvery { repository.loadHistory() } returns Result.success(listOf(savedQuestion, answer))
        coEvery { repository.rate(any(), any()) } returns Result.success(Unit)
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.rate(answer, AssistantMessage.Rating.UP)
        advanceUntilIdle()
        val rated = viewModel.uiState.value.messages.last()
        assertEquals(AssistantMessage.Rating.UP, rated.rating)

        viewModel.rate(rated, AssistantMessage.Rating.UP)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.messages.last().rating)

        coEvery { repository.rate(any(), any()) } returns Result.failure(RuntimeException("offline"))
        viewModel.rate(viewModel.uiState.value.messages.last(), AssistantMessage.Rating.DOWN)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.messages.last().rating)
    }

    @Test
    fun `nothing is sent until the AI notice is accepted`() = runTest {
        every { preferences.assistantAiNoticeAccepted } returns false
        coEvery { repository.ask(any()) } returns Result.success(AssistantReply(savedQuestion, answer, 4, 5))
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.onInputChange("Can I return my headphones?")
        assertFalse(viewModel.uiState.value.aiNoticeAccepted)
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { repository.ask(any()) }

        viewModel.acceptAiNotice()
        verify { preferences.assistantAiNoticeAccepted = true }
        assertTrue(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify { repository.ask("Can I return my headphones?") }
    }

    @Test
    fun `reporting a reply flags it and a failure rolls it back`() = runTest {
        coEvery { repository.loadHistory() } returns Result.success(listOf(savedQuestion, answer))
        coEvery { repository.report("a1", AssistantMessage.ReportReason.INCORRECT, "Wrong date") } returns
            Result.success(Unit)
        val viewModel = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()

        viewModel.report(answer, AssistantMessage.ReportReason.INCORRECT, "Wrong date")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.messages.first { it.id == "a1" }.reported)
        assertNotNull(viewModel.uiState.value.transientMessage)
        viewModel.onNoticeShown()
        assertNull(viewModel.uiState.value.transientMessage)

        // User messages can't be reported.
        viewModel.report(savedQuestion, AssistantMessage.ReportReason.OTHER, null)
        advanceUntilIdle()
        coVerify(exactly = 0) { repository.report("q1", any(), any()) }

        coEvery { repository.report(any(), any(), any()) } returns Result.failure(RuntimeException("offline"))
        val other = AssistantMessage("a2", AssistantMessage.Role.ASSISTANT, "Another reply", 3L)
        coEvery { repository.loadHistory() } returns Result.success(listOf(other))
        val second = AssistantChatViewModel(repository, preferences, analytics)
        advanceUntilIdle()
        second.report(other, AssistantMessage.ReportReason.HARMFUL, null)
        advanceUntilIdle()
        assertFalse(second.uiState.value.messages.first { it.id == "a2" }.reported)
        assertEquals("Couldn't send the report. Try again.", second.uiState.value.transientMessage)
    }
}
