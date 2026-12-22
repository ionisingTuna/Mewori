package com.mewori.app.feature.dailypage

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyPageSelectionSavedStateTest {

    @Test
    fun `falls back to route epochDay and page slot 0 when saved state is empty`() {
        val handle = SavedStateHandle()

        val dayFlow = DailyPageViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_600L)
        val slotFlow = DailyPageViewModel.restorePageSlotFlow(handle)

        assertEquals(20_600L, dayFlow.value)
        assertEquals(0, slotFlow.value)
    }

    @Test
    fun `restores selected day and extra page slot after recreation`() {
        val handle = SavedStateHandle(
            mapOf<String, Any>(
                DailyPageViewModel.KEY_SELECTED_DAY to 20_615L,
                DailyPageViewModel.KEY_PAGE_SLOT to 2,
            ),
        )

        val dayFlow = DailyPageViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_600L)
        val slotFlow = DailyPageViewModel.restorePageSlotFlow(handle)

        assertEquals(20_615L, dayFlow.value)
        assertEquals(2, slotFlow.value)
    }

    @Test
    fun `writes navigated day and extra page slot back into SavedStateHandle`() {
        val handle = SavedStateHandle()
        val dayFlow = DailyPageViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_600L)
        val slotFlow = DailyPageViewModel.restorePageSlotFlow(handle)

        dayFlow.value = 20_608L
        slotFlow.value = 1

        assertEquals(20_608L, handle.get<Long>(DailyPageViewModel.KEY_SELECTED_DAY))
        assertEquals(1, handle.get<Int>(DailyPageViewModel.KEY_PAGE_SLOT))
    }
}
