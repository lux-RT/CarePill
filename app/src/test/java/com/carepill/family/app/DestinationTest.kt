package com.carepill.family.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationTest {
    @Test
    fun bottomDestinations_haveStableRoutesAndLabels() {
        assertEquals("home", Destination.Home.route)
        assertEquals("首页", Destination.Home.label)
        assertEquals("records", Destination.Records.route)
        assertEquals("记录", Destination.Records.label)
        assertEquals("settings", Destination.Settings.route)
        assertEquals("设置", Destination.Settings.label)
    }

    @Test
    fun planEditor_routeCarriesOptionalPlanIdAndHidesBottomBar() {
        assertEquals("plan_editor", Destination.PlanEditor().route)
        assertEquals("plan_editor?planId=42", Destination.PlanEditor(42L).route)
        assertFalse(Destination.Home.hidesBottomBar)
        assertTrue(Destination.PlanEditor().hidesBottomBar)
    }
}
