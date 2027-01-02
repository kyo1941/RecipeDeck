package com.example.recipedeck.app

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledOpenSourceLibraryCatalogTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun Androidのアプリに同梱した一覧からAndroidだけのライブラリも読める() = runTest {
        val libraries = BundledOpenSourceLibraryCatalog(BundledOpenSourceLibraryCatalog.ANDROID).libraries()

        assertTrue(libraries.any { it.id == "androidx.activity:activity-compose" })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun iOSのアプリに同梱した一覧からiOSだけのライブラリも読める() = runTest {
        val libraries = BundledOpenSourceLibraryCatalog(BundledOpenSourceLibraryCatalog.IOS).libraries()

        assertTrue(libraries.any { it.id == "org.jetbrains.compose.ui:ui-uikit" })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun iOSの一覧にはAndroidだけのライブラリを出さない() = runTest {
        val libraries = BundledOpenSourceLibraryCatalog(BundledOpenSourceLibraryCatalog.IOS).libraries()

        assertTrue(libraries.none { it.id == "androidx.activity:activity-compose" })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun どのライブラリにもライセンスの全文がある() = runTest {
        val libraries = listOf(BundledOpenSourceLibraryCatalog.ANDROID, BundledOpenSourceLibraryCatalog.IOS)
            .flatMap { BundledOpenSourceLibraryCatalog(it).libraries() }

        assertEquals(emptyList(), libraries.filter { library -> library.licenses.isEmpty() || library.licenses.any { it.text.isBlank() } }.map { it.id })
    }
}
