package com.anopticlabs.gravel.pkjs

import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * What the WebView keeps for watchapp pages: cookies, page storage and caches (DESIGN_NOTES.md,
 * "Watchapp browser data").
 *
 * Deleting a profile's browsing data also empties the localStorage of a page open in it (Chromium
 * 153.0.8010.11, aw_quota_manager_bridge.cc, AwQuotaManagerBridge::DeleteBrowsingData), and that
 * localStorage is saved as the app's settings later. So settings pages have a profile apart from the
 * sessions', and a clear of either starts only while no page that saves is open in it: for sessions the
 * callers see to that.
 *
 * GravelEx: neither is the default profile, which holds the workout planner's sign-in
 * (WorkoutPlannerActivity). A WebView without profiles therefore keeps its cookies.
 */
object WatchappBrowserData {
    private const val SETTINGS_PROFILE = "watchapp_settings"
    private const val SESSION_PROFILE = "watchapp_sessions"
    private const val SESSION_ORIGIN = "file://"
    private val PAGE_END_TIMEOUT = 3.seconds

    // An allowance: destroy() only posts its work and reports no end (Chromium 153.0.8010.11,
    // AwContents.java, destroy), and the page can store until then.
    private val DESTROY_TIME = 1.seconds

    /** The longest wait for a clear. Tests shorten it. */
    internal var clearTimeout = 10.seconds

    private val hasProfiles
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Main thread only. Two screens overlap while one fades out under the other.
    private var openSettingsScreens = 0

    // Main thread only: whether the last clear of the settings profile was seen to finish.
    private var settingsProfileCleared = false

    // Held for the wait on a clear of the settings profile, and from a close until its pages are destroyed.
    private val settingsProfileBusy = Mutex()

    /**
     * Deletes what earlier sessions left, within the limits in DESIGN_NOTES.md. Call after the earlier
     * session's stop() has returned and before this session's page loads, and load none when this
     * returns false: the clear may still be coming.
     */
    suspend fun clearBeforeSession(): Boolean = clear { done ->
        // Also with profiles: sessions used the default one before GravelEx 0.9.0.
        clearSessionOrigin()
        if (hasProfiles) {
            val profile = ProfileStore.getInstance().getOrCreateProfile(SESSION_PROFILE)
            WebStorageCompat.deleteBrowsingData(profile.webStorage, done)
        } else {
            done.run()
        }
    }

    /** Clears sessions' page storage in the default profile, but for localStorage. */
    internal fun clearSessionOrigin() = WebStorage.getInstance().deleteOrigin(SESSION_ORIGIN)

    /** As [useSettingsProfile], for a session's view. */
    fun useSessionProfile(view: WebView) {
        if (hasProfiles) WebViewCompat.setProfile(view, SESSION_PROFILE)
    }

    /** Call on a new view before anything else uses it (androidx.webkit 1.16.0, WebViewCompat.setProfile). */
    fun useSettingsProfile(view: WebView) {
        if (hasProfiles) WebViewCompat.setProfile(view, SETTINGS_PROFILE)
    }

    /** Main thread only, once per settings screen, before [clearEarlierSettingsPages]. */
    fun settingsScreenOpened() {
        openSettingsScreens++
    }

    /**
     * Clears what earlier settings pages left, unless another settings screen is still open in a
     * profile that was cleared. Load no page when this returns false, as with [clearBeforeSession].
     * Leaving the screen does not stop the clear, so the next screen waits for it.
     */
    suspend fun clearEarlierSettingsPages(): Boolean = withContext(NonCancellable + Dispatchers.Main) {
        settingsProfileBusy.withLock { (openSettingsScreens != 1 && settingsProfileCleared) || clearSettingsProfile() }
    }

    /**
     * Main thread only, once per settings screen, with the pages it made. Destroys them once the
     * scripts they were given, a save among them, have run or [PAGE_END_TIMEOUT] is over, and clears
     * what pages left if no settings screen is open then.
     */
    fun settingsScreenClosed(pages: List<WebView>) {
        // Dispatched, so the pages have left the window by then (android16-release, WebView.java, destroy).
        scope.launch {
            settingsProfileBusy.withLock {
                withTimeoutOrNull(PAGE_END_TIMEOUT) { pages.forEach { page -> awaitOnMain { page.evaluateJavascript("0") { _ -> it.run() } } } }
                pages.forEach { it.destroy() }
                openSettingsScreens--
                delay(DESTROY_TIME)
                if (openSettingsScreens == 0) clearSettingsProfile()
            }
        }
    }

    private suspend fun clearSettingsProfile(): Boolean = clear { done ->
        if (hasProfiles) {
            val profile = ProfileStore.getInstance().getOrCreateProfile(SETTINGS_PROFILE)
            WebStorageCompat.deleteBrowsingData(profile.webStorage, done)
        } else {
            done.run()
        }
    }.also { settingsProfileCleared = it }

    private suspend fun clear(start: (Runnable) -> Unit): Boolean {
        val cleared = withTimeoutOrNull(clearTimeout) { awaitOnMain(start) } != null
        if (!cleared) logger.e { "The WebView did not clear its data within $clearTimeout" }
        return cleared
    }

    private suspend fun awaitOnMain(start: (Runnable) -> Unit) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont -> start { if (cont.isActive) cont.resume(Unit) } }
    }

    private val logger = Logger.withTag("WatchappBrowserData")
}
