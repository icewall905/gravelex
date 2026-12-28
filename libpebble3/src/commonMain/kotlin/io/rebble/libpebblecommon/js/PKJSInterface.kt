package io.rebble.libpebblecommon.js

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.runBlocking
import kotlin.uuid.Uuid

abstract class PKJSInterface(
    protected val jsRunner: JsRunner,
    protected val device: CompanionAppDevice,
    private val remoteTimelineEmulator: RemoteTimelineEmulator,
    private val jsTokenUtil: JsTokenUtil,
) {
    open fun showSimpleNotificationOnPebble(title: String, notificationText: String) {
        runBlocking {
            remoteTimelineEmulator.showSimpleNotification(Uuid.parse(jsRunner.appInfo.uuid), title, notificationText)
        }
    }

    /**
     * Get account token: one per app (JsTokenUtil)
     */
    open fun getAccountToken(): String {
        //XXX: This is a blocking call, but it's fine because it's called from a WebView thread, maybe
        return runBlocking(Dispatchers.IO) {
            jsTokenUtil.getAccountToken(Uuid.parse(jsRunner.appInfo.uuid))
        }
    }

    /**
     * Get token of the watch for storing settings: one per app and watch (JsTokenUtil)
     */
    open fun getWatchToken(): String {
        return runBlocking(Dispatchers.IO) {
            jsTokenUtil.getWatchToken(
                uuid = Uuid.parse(jsRunner.appInfo.uuid),
                watchInfo = device.watchInfo
            )
        }
    }

    abstract fun showToast(toast: String)

    /**
     * Open a URL e.g. configuration page
     */
    open fun openURL(url: String): String {
        jsRunner.loadUrl(url)
        return url
    }
}
