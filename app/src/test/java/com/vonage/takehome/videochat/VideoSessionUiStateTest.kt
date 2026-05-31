package com.vonage.takehome.videochat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class VideoSessionUiStateTest {

    @Test
    fun defaultsKeepTokenEmptyAndAdvancedConfigurationCollapsed() {
        val state = VideoSessionUiState()

        assertEquals("", state.token)
        assertFalse(state.isAdvancedConfigurationExpanded)
        assertNull(state.toastMessage)
        assertEquals(0L, state.toastMessageNonce)
    }
}
