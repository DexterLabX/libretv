package io.github.libretv.libretv.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class I18nTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun backToEnglish() = I18n.use(context, "en")

    /** Only English and European Portuguese are offered; every device language resolves to one of them. */
    @Test
    fun onlyEnglishAndEuropeanPortugueseAreOffered() {
        assertEquals(listOf("en", "pt-PT"), I18n.LANGUAGES.map { it.first })
    }

    @Test
    fun anyPortugueseDeviceIsEuropeanPortuguese() {
        assertEquals("pt-PT", I18n.tagFor(Locale("pt", "PT")))
        assertEquals("pt-PT", I18n.tagFor(Locale("pt")))
        assertEquals("pt-PT", I18n.tagFor(Locale("pt", "BR")))
    }

    @Test
    fun unsupportedDeviceLanguageIsEnglish() {
        assertEquals("en", I18n.tagFor(Locale.GERMANY))
        assertEquals("en", I18n.tagFor(Locale.FRANCE))
        assertEquals("en", I18n.tagFor(Locale.US))
        assertEquals("en", I18n.tagFor(Locale.UK))
        assertEquals("en", I18n.tagFor(Locale.ENGLISH))
    }

    /** A stored tag for a removed language must not be used as-is: `current` stays an offered language. */
    @Test
    fun removedStoredLanguageFallsBackWithoutCrash() {
        for (tag in listOf("de", "pt-BR", "en-US", "fr")) {
            I18n.use(context, tag)
            assertTrue("$tag -> ${I18n.current}", I18n.LANGUAGES.any { it.first == I18n.current })
        }
    }

    @Test
    fun europeanPortugueseLoads() {
        I18n.use(context, "pt-PT")
        assertEquals("pt-PT", I18n.current)
        assertEquals("Prima Voltar novamente para sair", t("Press Back again to exit"))
    }
}
