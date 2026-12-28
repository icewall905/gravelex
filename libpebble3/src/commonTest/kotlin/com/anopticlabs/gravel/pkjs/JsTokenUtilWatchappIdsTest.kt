package com.anopticlabs.gravel.pkjs

import com.anopticlabs.gravel.testing.TestPluginBridge
import io.rebble.libpebblecommon.LibPebbleConfig
import io.rebble.libpebblecommon.WatchConfig
import io.rebble.libpebblecommon.WatchConfigFlow
import io.rebble.libpebblecommon.connection.ConnectedPebbleDevice
import io.rebble.libpebblecommon.connection.fakeWatch
import io.rebble.libpebblecommon.js.JsTokenUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid

class JsTokenUtilWatchappIdsTest {
    private val app = Uuid.parse("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d")
    private val watchInfo = (fakeWatch(connected = true) as ConnectedPebbleDevice).watchInfo.copy(serial = "Q402445E027E")

    private fun TestScope.util(emulateRemoteTimeline: Boolean = true): JsTokenUtil {
        val config = WatchConfigFlow(
            MutableStateFlow(LibPebbleConfig(watchConfig = WatchConfig(emulateRemoteTimeline = emulateRemoteTimeline))),
        )
        return JsTokenUtil(config, TestPluginBridge(app, config, backgroundScope).permissions, FakeWatchappIds())
    }

    @Test
    fun watchTokenIsTheAppsIdForThatWatch() = runTest {
        assertEquals("watch:$app:Q402445E027E", util().getWatchToken(app, watchInfo))
    }

    @Test
    fun accountTokenIsTheAppsId() = runTest {
        assertEquals("account:$app", util().getAccountToken(app))
    }

    @Test
    fun timelineTokenIsTheAppsIdWhileTheTimelineIsEmulated() = runTest {
        assertEquals("timeline:$app", util().getTimelineToken(app))
    }

    @Test
    fun timelineTokenIsNullWhenTheTimelineIsNotEmulated() = runTest {
        assertNull(util(emulateRemoteTimeline = false).getTimelineToken(app))
    }
}
