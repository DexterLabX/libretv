package io.github.libretv.libretv.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every shipped `assets/i18n/<tag>.json` must parse and keep the key's `%s`/`%d` placeholders
 * (positional `%1$s` included; `%%` is a literal percent). The tags are taken from the assets
 * themselves, so adding a language needs no test change. English has no file: it is the keys.
 */
@RunWith(AndroidJUnit4::class)
class I18nFilesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** The placeholders of a format string, in order: `%%` removed, `%1$s` kept as `%1$s`. */
    private fun placeholders(s: String): List<String> =
        Regex("%(\\d+\\\$)?[sd]").findAll(s.replace("%%", "")).map { it.value }.toList()

    @Test
    fun everyLocaleFileIsValidJsonWithMatchingPlaceholders() {
        val files = context.assets.list("i18n")?.filter { it.endsWith(".json") }?.sorted().orEmpty()
        assertTrue("no locale files found", files.isNotEmpty())
        for (file in files) {
            val json = context.assets.open("i18n/$file").bufferedReader().use { it.readText() }
            val obj = JSONObject(json)
            for (key in obj.keys()) {
                val value = obj.getString(key)
                assertEquals(
                    "$file: placeholders of \"$key\"",
                    placeholders(key).sorted(),
                    placeholders(value).sorted(),
                )
            }
        }
    }

    /** Only offered languages have a file, and every offered language but English has one. */
    @Test
    fun localeFilesMatchOfferedLanguages() {
        val files = context.assets.list("i18n")?.filter { it.endsWith(".json") }?.map { it.removeSuffix(".json") }?.toSet().orEmpty()
        val offered = I18n.LANGUAGES.map { it.first }.toSet() - "en"
        assertEquals(offered, files)
    }
}
