package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

// B26: an app's widgets go with their own profile's copy of the app.
class PackageRemovalWidgetsTest {

    private fun widget(id: String, serial: Long) = LauncherItem(
        id = id, itemType = ItemType.WIDGET, widgetProvider = "com.mail/.Widget", userSerial = serial
    )

    private val model = LauncherModel(
        version = CURRENT_MODEL_VERSION,
        items = listOf(widget("personal", 0L), widget("work", 10L))
    )

    @Test
    fun theWorkCopyGoingTakesOnlyTheWorkWidget() {
        val after = PackageRemoval.applied(model, "com.mail", userSerial = 10L, ownUserSerial = 0L)
        assertEquals(listOf("personal"), after.items.map { it.id })
    }

    @Test
    fun thePersonalCopyGoingTakesOnlyThePersonalWidget() {
        val after = PackageRemoval.applied(model, "com.mail", userSerial = 0L, ownUserSerial = 0L)
        assertEquals(listOf("work"), after.items.map { it.id })
    }
}
