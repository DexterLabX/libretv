package io.github.libretv.libretv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import org.json.JSONObject

/**
 * LibreTV's menus in the viewer's language. Texts are looked up by their English wording in
 * `assets/i18n/<language>.json`; anything without a translation shows in English.
 */
object I18n {
    /**
     * Languages offered in Settings → General → Language (tag → own name). The only source of truth:
     * to add a language, add its `assets/i18n/<tag>.json` and one entry here — nothing else.
     * English (`en`) is the base language and has no file.
     */
    val LANGUAGES: List<Pair<String, String>> = listOf(
        "en" to "English", "pt-PT" to "Português (Portugal)",
    )

    private var table by mutableStateOf<Map<String, String>>(emptyMap())
    var current by mutableStateOf("en")
        private set

    /**
     * The offered language for a device language: any Portuguese (including Brazilian) is European
     * Portuguese, and anything else not offered is English. The result is always in [LANGUAGES].
     */
    fun tagFor(locale: Locale): String {
        val tags = LANGUAGES.map { it.first }
        val full = locale.toLanguageTag()
        return when {
            locale.language == "pt" -> "pt-PT"
            full in tags -> full
            locale.language in tags -> locale.language
            else -> tags.firstOrNull { it.substringBefore('-') == locale.language } ?: "en"
        }
    }

    /** Loads [tag], or the TV's language when null. The device language comes from the context's
     * configuration, so a per-app locale (Android 13+) is honoured even when the process default differs.
     * A stored tag that is no longer offered falls back to the device language (or English), never a removed language. */
    fun use(context: Context, tag: String?) {
        val deviceLocale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
        val deviceTag = tagFor(deviceLocale)
        val resolved = when {
            tag == null -> deviceTag
            tag in LANGUAGES.map { it.first } -> tag
            else -> deviceTag
        }
        if (resolved == current && table.isNotEmpty()) return
        current = resolved
        table = if (resolved == "en") emptyMap() else load(context, resolved)
    }

    private fun load(context: Context, tag: String): Map<String, String> = runCatching {
        val json = context.assets.open("i18n/$tag.json").bufferedReader().use { it.readText() }
        val obj = JSONObject(json)
        obj.keys().asSequence().associateWith { obj.getString(it) }
    }.getOrDefault(emptyMap())

    fun t(english: String): String = io.github.libretv.libretv.branded(table[english] ?: english)
}

/** Translates an English UI text (see [I18n]). */
fun t(english: String): String = I18n.t(english)

/** Translates a text with %s / %d placeholders, then fills them in. */
fun tf(english: String, vararg args: Any?): String = runCatching { I18n.t(english).format(*args) }.getOrDefault(english.format(*args))
