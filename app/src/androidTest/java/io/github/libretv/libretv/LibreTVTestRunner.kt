package io.github.libretv.libretv

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import java.util.Locale

/**
 * The tests are written against the English source strings. Setting the default locale here only affects
 * this (test) process; the app runs in its own process and takes its language from its configuration, so
 * the device locale must match for the run (e.g. `settings put system system_locales en-US` on the TV).
 */
class LibreTVTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle) {
        Locale.setDefault(Locale.ENGLISH)
        super.onCreate(arguments)
    }
}
