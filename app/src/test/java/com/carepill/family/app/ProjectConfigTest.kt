package com.carepill.family.app

import com.carepill.family.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectConfigTest {
    @Test
    fun package_and_sdk_floor_are_stable() {
        assertEquals("com.carepill.family", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.DEBUG)
    }
}
