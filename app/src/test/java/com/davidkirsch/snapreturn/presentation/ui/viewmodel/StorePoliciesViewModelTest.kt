package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import app.cash.turbine.test
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorePoliciesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    
    private val repository = mockk<StorePolicyRepository>(relaxed = true)
    private val analyticsManager = mockk<AnalyticsManager>(relaxed = true)

    private lateinit var viewModel: StorePoliciesViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        
        val policiesFlow = MutableStateFlow(
            listOf(
                StorePolicy(
                    id = "1",
                    storeName = "Best Buy",
                    category = "Electronics",
                    returnWindowDays = 15,
                    windowDisplay = "15 Days",
                    receiptRequired = true,
                    keyRules = listOf("Must be in original packaging")
                ),
                StorePolicy(
                    id = "2",
                    storeName = "Target",
                    category = "Department Store",
                    returnWindowDays = 90,
                    windowDisplay = "90 Days",
                    receiptRequired = true,
                    keyRules = listOf("Unopened items only")
                )
            )
        )
        
        every { repository.policies } returns policiesFlow
        every { repository.isSyncing } returns MutableStateFlow(false)
        coEvery { repository.syncPolicies(any()) } returns Unit
        
        viewModel = StorePoliciesViewModel(repository, analyticsManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial categories includes All and maps distinct categories`() = runTest {
        viewModel.categories.test {
            awaitItem()
            testScheduler.advanceUntilIdle()
            val categories = expectMostRecentItem()
            assertEquals(listOf("All", "Department Store", "Electronics"), categories)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `searchQuery filters policies correctly`() = runTest {
        viewModel.filteredPolicies.test {
            // Initial emit (empty or full depending on timing, Turbine catches the first state)
            awaitItem()
            
            // Advance until combine emits
            testScheduler.advanceUntilIdle()
            val initialList = expectMostRecentItem()
            assertEquals(2, initialList.size)
            
            // Apply search
            viewModel.onSearchQueryChanged("Best")
            testScheduler.advanceUntilIdle()
            
            val filtered = expectMostRecentItem()
            assertEquals(1, filtered.size)
            assertEquals("Best Buy", filtered[0].storeName)
        }
    }

    @Test
    fun `category filter works correctly`() = runTest {
        viewModel.filteredPolicies.test {
            awaitItem()
            testScheduler.advanceUntilIdle()
            
            viewModel.onCategorySelected("Electronics")
            testScheduler.advanceUntilIdle()
            
            val filtered = expectMostRecentItem()
            assertEquals(1, filtered.size)
            assertEquals("Best Buy", filtered[0].storeName)
        }
    }

    @Test
    fun `refreshPolicies triggers repository sync`() = runTest {
        viewModel.refreshPolicies()
        testScheduler.advanceUntilIdle()
        
        coVerify(exactly = 1) { repository.syncPolicies(force = true) }
    }
}
