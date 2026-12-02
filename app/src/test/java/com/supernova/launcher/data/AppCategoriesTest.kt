package com.supernova.launcher.data

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppCategoriesTest {

    private fun of(pkg: String) = AppCategories.categoryOf(pkg, ApplicationInfo.CATEGORY_UNDEFINED)

    // The three categories Nova's default folders have and Supernova lacked.
    @Test
    fun foodShoppingAndTravelAreFound() {
        assertEquals(SmartCategory.FOOD, of("com.application.zomato"))
        assertEquals(SmartCategory.FOOD, of("in.swiggy.android"))
        assertEquals(SmartCategory.SHOPPING, of("com.amazon.mShop.android.shopping"))
        assertEquals(SmartCategory.SHOPPING, of("com.flipkart.android"))
        assertEquals(SmartCategory.TRAVEL, of("com.booking"))
        assertEquals(SmartCategory.TRAVEL, of("com.airbnb.android"))
    }

    // Uber Eats is food while Uber itself stays with the ride apps under maps.
    @Test
    fun uberEatsIsFoodAndUberStaysMaps() {
        assertEquals(SmartCategory.FOOD, of("com.ubercab.eats"))
        assertEquals(SmartCategory.MAPS, of("com.ubercab"))
    }

    // What was sorted before is sorted the same.
    @Test
    fun existingCategoriesAreUnchanged() {
        assertEquals(SmartCategory.SOCIAL, of("com.whatsapp"))
        assertEquals(SmartCategory.ENTERTAINMENT, of("com.netflix"))
        assertEquals(SmartCategory.FINANCE, of("com.paypal"))
        assertEquals(SmartCategory.MAPS, of("com.google.android.apps.maps"))
        assertEquals(SmartCategory.PRODUCTIVITY, of("com.google.android.calendar"))
        assertEquals(SmartCategory.GAMES, AppCategories.categoryOf("com.some.game", ApplicationInfo.CATEGORY_GAME))
    }

    // An app that fits nowhere stays out of every folder.
    @Test
    fun anUnknownAppFitsNowhere() {
        assertNull(of("org.example.notes"))
    }
}
