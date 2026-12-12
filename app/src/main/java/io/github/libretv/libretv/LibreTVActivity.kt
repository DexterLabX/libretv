package io.github.libretv.libretv

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import io.github.libretv.libretv.data.AppSettings
import io.github.libretv.libretv.data.sync.SyncScheduler
import io.github.libretv.libretv.player.BackgroundPlayback
import io.github.libretv.libretv.player.ExternalPlayer
import io.github.libretv.libretv.ui.AppRoot
import io.github.libretv.libretv.ui.LocalGraph
import io.github.libretv.libretv.ui.player.RemoteButtons
import io.github.libretv.libretv.ui.t
import io.github.libretv.libretv.ui.theme.LibreTVTheme

class LibreTVActivity : ComponentActivity() {

    private val graph get() = (application as LibreTVApp).graph

    /** POST_NOTIFICATIONS (API 33+): asked once the viewer has a reminder, so reminders can notify. Nothing to do with the answer. */
    private val notificationsPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android TV / Google TV: always landscape.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        setContent {
            val settings by graph.settings.screenSettings.collectAsState(initial = AppSettings())
            LibreTVTheme(settings) {
                CompositionLocalProvider(LocalGraph provides graph) { AppRoot() }
            }
        }
        HomeChannels.parse(intent?.dataString)?.let { graph.sendOpenChannel(it) }
        HomeChannels.parseTitle(intent?.dataString)?.let { graph.sendOpenTitle(it) }
        // Not again after a restore restarts the screen, nor when LibreTV is reopened from Recents (Android replays the
        // intent that opened the file there;).
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            backupFileIn(intent)?.let { graph.sendRestoreRequest(it) }
        }
        HomeChannels.start(this, graph)
        if (Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch {
                graph.settings.settings.first { it.reminders.isNotEmpty() }
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            SyncScheduler.schedulePeriodic(this@LibreTVActivity, graph.settings.settings.first().updateIntervalHours)
        }
        // Sleep timer fired: playback has stopped; leave the app so the TV can go to sleep.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.player.sleepDue.collect { due -> if (due) { graph.player.consumeSleepDue(); finish() } }
            }
        }
    }

    /**
     * The remote's Back always goes to the app's back handling. Without this, Compose may spend Back
     * on moving focus out of a list (focus "exit"), so Back would not close an open channel list.
     */
    private var longBackFired = false
    private var failsafeFired = false

    // False positive: overriding the platform dispatch hook is the documented path for TV keys.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) { longBackFired = false; failsafeFired = false }
                    // Held Back (about half a second): straight back to the player.
                    if (!longBackFired && event.eventTime - event.downTime >= LONG_BACK_MS) {
                        longBackFired = true
                        graph.longBack.tryEmit(Unit)
                    }
                    // Held on (5 s): the failsafe of Settings → Remote buttons, the normal keys come back.
                    if (!failsafeFired && event.eventTime - event.downTime >= RemoteButtons.FAILSAFE_MS) {
                        failsafeFired = true
                        restoreNormalKeys()
                    }
                }
                KeyEvent.ACTION_UP -> if (!event.isCanceled && !longBackFired) onBackPressedDispatcher.onBackPressed()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun restoreNormalKeys() = lifecycleScope.launch {
        var changed = false
        graph.settings.update { s -> RemoteButtons.restoreNormalKeys(s).also { changed = it != s } }
        if (changed) Toast.makeText(this@LibreTVActivity, t("The remote's normal keys are back"), Toast.LENGTH_LONG).show()
    }

    /** Picture-in-picture (16:9); Android 8+. */
    fun enterPip(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }.getOrDefault(false)
    }

    /** "Switch to picture-in-picture on Home": only where the video is in view (fullscreen player), only while something plays. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val player = graph.player
        if (player.pipOnHome && player.fullscreenVisible && player.engine.state.value.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        graph.player.inPip.value = isInPictureInPictureMode
    }

    private companion object {
        const val LONG_BACK_MS = 600L
    }

    override fun onDestroy() {
        // A finished activity doesn't come back: don't resume the channel it left for a screen that will not return.
        if (isFinishing && !isChangingConfigurations) graph.player.forgetHidden()
        super.onDestroy()
    }

    /** A file opened with LibreTV (a backup from a file manager), not a libretv:// channel link. */
    private fun backupFileIn(intent: Intent?): Uri? =
        intent?.takeIf { it.action == android.content.Intent.ACTION_VIEW }?.data?.takeIf { it.scheme == "content" || it.scheme == "file" }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        HomeChannels.parse(intent.dataString)?.let { graph.sendOpenChannel(it) }
        HomeChannels.parseTitle(intent.dataString)?.let { graph.sendOpenTitle(it) }
        backupFileIn(intent)?.let { graph.sendRestoreRequest(it) }
    }

    /** "Keep playing in the background" took over when LibreTV left the screen (see [onPause]). */
    private var playingInBackground = false

    // Started here, while still on screen: Android doesn't let a hidden app start a foreground service.
    // LibreTV only runs on TV (leanback required in the manifest), so the "is TV" flag is always true.
    override fun onPause() {
        super.onPause()
        val player = graph.player
        if (!isChangingConfigurations && !ExternalPlayer.handedOff &&
            BackgroundPlayback.wanted(true, player.backgroundPlayback, player.engine.state.value.isPlaying, isInPictureInPictureMode)
        ) {
            playingInBackground = runCatching { BackgroundPlayback.start(this) }.isSuccess
        }
    }

    override fun onResume() {
        super.onResume()
        ExternalPlayer.handedOff = false
        if (playingInBackground) {
            playingInBackground = false
            BackgroundPlayback.stop(this)
        }
    }

    override fun onStart() {
        // A sleep timer that ended the sound in the background must not close LibreTV as it comes back.
        if (playingInBackground) graph.player.consumeSleepDue()
        // Before super.onStart(): the screens' start effects run in it and may tune the channel left playing.
        graph.player.foreground = true
        super.onStart()
    }

    override fun onStop() {
        super.onStop()
        // Free the provider connection (many accounts allow only one) whenever the app leaves the screen,
        // unless "Keep playing in the background" goes on with it.
        if (!isChangingConfigurations && !playingInBackground) graph.player.onAppHidden()
    }
}
