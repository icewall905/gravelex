package com.anopticlabs.gravel.links

import android.content.ContextWrapper
import com.eygraber.uri.Uri
import coredevices.analytics.CoreAnalytics
import coredevices.database.AppstoreSourceDao
import coredevices.pebble.RealPebbleDeepLinkHandler
import coredevices.pebble.account.PebbleAccount
import io.rebble.libpebblecommon.connection.AppContext
import io.rebble.libpebblecommon.connection.LibPebble
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertFalse

/** The link handler does not act on a settings-page close link (pebblejs://close): it returns false without touching LibPebble. */
class WebviewCloseLinkTest {
    private inline fun <reified T : Any> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("${method.name} is not used here")
        } as T

    @Test
    fun aCloseLinkTouchesNothing() {
        val handler = RealPebbleDeepLinkHandler(
            unused<PebbleAccount>(), unused<LibPebble>(), unused<CoreAnalytics>(),
            AppContext(ContextWrapper(null)), unused<AppstoreSourceDao>(),
        )
        for (link in listOf("pebblejs://close#%7B%22a%22%3A1%7D", "pebblejs://closed#data")) {
            assertFalse(handler.handle(Uri.parse(link)), link)
        }
    }
}
