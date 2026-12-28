package com.anopticlabs.gravel.pkjs

import com.anopticlabs.gravel.testing.TestPluginBridge
import io.rebble.libpebblecommon.LibPebbleConfig
import io.rebble.libpebblecommon.LibPebbleConfigFlow
import io.rebble.libpebblecommon.WatchConfigFlow
import io.rebble.libpebblecommon.connection.ConnectedPebbleDevice
import io.rebble.libpebblecommon.connection.fakeWatch
import io.rebble.libpebblecommon.database.dao.FakeForkAppPermissionDao
import io.rebble.libpebblecommon.js.JsTokenUtil
import io.rebble.libpebblecommon.locker.WatchappPermissionResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.uuid.Uuid

class JsTokenUtilThreadTest {
    // Callers may be on the main thread, and deriving reads a file.
    @Test
    fun derivesOffTheCallingThread() = runBlocking {
        val derivedOn = mutableListOf<Thread>()
        val ids = object : WatchappIds {
            private fun noted(id: String) = id.also { derivedOn += Thread.currentThread() }

            override fun watchId(app: Uuid, serial: String) = noted("watch")

            override fun accountId(app: Uuid) = noted("account")

            override fun timelineId(app: Uuid) = noted("timeline")
        }
        val app = Uuid.random()
        val stored = MutableStateFlow(LibPebbleConfig())
        val config = WatchConfigFlow(stored)
        val permissions = WatchappPermissionResolver(FakeForkAppPermissionDao(), LibPebbleConfigFlow(stored))
        val util = JsTokenUtil(config, TestPluginBridge(app, config, this).permissions, ids, permissions)

        util.getWatchToken(app, developerId = null, (fakeWatch(connected = true) as ConnectedPebbleDevice).watchInfo)
        util.getAccountToken(app)
        util.getTimelineToken(app)

        assertEquals(3, derivedOn.size)
        assertFalse(Thread.currentThread() in derivedOn, "derived on the calling thread")
    }
}
