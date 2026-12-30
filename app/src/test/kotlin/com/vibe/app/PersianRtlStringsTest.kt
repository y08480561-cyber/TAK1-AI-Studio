package com.vibe.app

import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.core.text.TextUtilsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersianRtlStringsTest {

    @Test
    fun persianLocale_usesRtlLayoutDirectionAndCompleteLocalizedStrings() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val faLocale = Locale.forLanguageTag("fa")
        assertEquals(View.LAYOUT_DIRECTION_RTL, TextUtilsCompat.getLayoutDirectionFromLocale(faLocale))

        val enConfig = Configuration(baseContext.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val faConfig = Configuration(baseContext.resources.configuration).apply { setLocale(faLocale) }

        val enContext = baseContext.createConfigurationContext(enConfig)
        val faContext = baseContext.createConfigurationContext(faConfig)

        // Brand name stays TAK1 AI Studio in both locales.
        assertEquals("TAK1 AI Studio", enContext.getString(R.string.app_name))
        assertEquals("TAK1 AI Studio", faContext.getString(R.string.app_name))

        val localizedKeys = listOf(
            R.string.nav_paste_build,
            R.string.paste_build_title,
            R.string.paste_build_apply,
            R.string.paste_build_undo,
            R.string.paste_build_validate,
            R.string.paste_build_help_validation,
            R.string.paste_build_help_zip,
            R.string.paste_build_help_apk,
            R.string.paste_build_offline_badge,
            R.string.gpl_license_notice
        )

        for (resId in localizedKeys) {
            val enText = enContext.getString(resId)
            val faText = faContext.getString(resId)
            assertTrue("Persian string missing for $resId", faText.isNotBlank())
            assertNotEquals("Persian string should differ from English for $resId", enText, faText)
        }
        assertTrue(faContext.getString(R.string.gpl_license_notice).contains("GPL-3.0"))
        assertTrue(faContext.getString(R.string.gpl_license_notice).contains("VibeApp"))
    }
}
