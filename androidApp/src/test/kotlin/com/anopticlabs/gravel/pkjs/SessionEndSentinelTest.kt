package com.anopticlabs.gravel.pkjs

import coredevices.coreapp.TrackedTree
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks that grant revocation and stop tear down the WebView on the main thread. */
class SessionEndSentinelTest {

    private val source by lazy {
        TrackedTree.file("libpebble3/src/androidMain/kotlin/io/rebble/libpebblecommon/js/WebViewJsRunner.kt").readText()
    }

    private val collectorEnd =
        Regex("""(?m)^ {20}applyNetworkProxy\(allowed\)\n {20}if \(([^\n]*)\) endGrantedSessionOnDenial\(\)$""")
    private val nonCancellableBlock =
        Regex("""(?m)^ {8}withContext\(NonCancellable \+ Dispatchers\.Main\) \{\n(.*?)\n {8}\}$""", RegexOption.DOT_MATCHES_ALL)
    private val endingFlag = Regex("""(?m)^ {12}ending = true$""")
    private val readinessDrop = Regex("""(?m)^ {12}_readyState\.value = false$""")
    private val end = Regex("""(?m)^ {12}webView\?\.let \{ endSession\(it\) \}$""")
    private val loadAppReturn = Regex("""(?m)^ {8}if \(webView == null\) return$""")
    private val loadAppJsReturn =
        Regex("""(?m)^ {8}if \(webView == null\) \{\n {12}logger\.w \{ "Not loading the app script: the session has ended" \}\n {12}return\n {8}\}$""")
    private val mainBlock = Regex("""(?m)^( *)withContext\(Dispatchers\.Main\) \{\n(.*?)\n\1\}$""", RegexOption.DOT_MATCHES_ALL)
    private val viewMention = Regex("""\bwebView\b""")

    private val noCollectorEnd = "start()'s collector no longer calls endGrantedSessionOnDenial right after its proxy call"
    private val wrongCondition = "the collector's end no longer applies to exactly a denied grant in a granted construction"
    private val cancellable = "endGrantedSessionOnDenial no longer runs its body NonCancellable on the main thread"
    private val noEndingFlag = "endGrantedSessionOnDenial no longer marks the session as ending before teardown"
    private val readyWhileEndingSession = "endGrantedSessionOnDenial no longer marks the session not ready before teardown"
    private val noEnd = "endGrantedSessionOnDenial no longer ends the session"
    private val noJoin = "stop() no longer waits for the collector before removing interfaces"
    private val noEndWatches = "endSession no longer ends the session's location watches"
    private val readyWhileEnding = "markReadyUnlessEnded can mark an ending session ready"
    private val loadAppThrows = "loadApp no longer returns when the session has ended"
    private val loadAppJsThrows = "loadAppJs no longer returns when the session has ended"
    private val stopClearsLate = "stop() no longer clears the view in its main-thread finally right after destroying it"
    private val restoreIntoEnding = "installLocalStorage no longer skips a session that has ended or is ending"
    private val loadAppJsViewRead = "loadAppJs no longer reads the view only at its entry check and at the start of each " +
        "main-thread block, returning there once the session has ended or is ending"

    private fun body(code: String, declaration: String): String? =
        Regex(Regex.escape(declaration) + """ \{\n(.*?)\n    \}""", RegexOption.DOT_MATCHES_ALL)
            .find(code)?.groupValues?.get(1)

    /** The message of every check that [text] fails. */
    private fun problems(text: String): List<String> {
        val code = text.lines().joinToString("\n") { it.substringBefore("//") }
        val endFunction = body(code, "private suspend fun endGrantedSessionOnDenial()")
            ?: return listOf("WebViewJsRunner no longer has endGrantedSessionOnDenial")
        return buildList {
            val call = collectorEnd.find(code)
            if (call == null) add(noCollectorEnd)
            else if (call.groupValues[1] != "!allowed && !denyConstruction") add(wrongCondition)

            val block = nonCancellableBlock.find(endFunction)?.groupValues?.get(1)
            if (block == null) {
                add(cancellable)
            } else {
                val flag = endingFlag.find(block)
                val ended = end.find(block)
                val drop = readinessDrop.find(block)
                if (flag == null || (ended != null && flag.range.first > ended.range.first)) add(noEndingFlag)
                if (drop == null || (ended != null && drop.range.first > ended.range.first)) add(readyWhileEndingSession)
                if (ended == null) add(noEnd)
            }

            val stop = body(code, "override suspend fun stop()").orEmpty()
            val join = stop.indexOf("networkPermissionCollector?.cancelAndJoin()")
            val removeInterfaces = stop.indexOf("interfaces.forEach")
            if (join < 0 || removeInterfaces < 0 || join > removeInterfaces) add(noJoin)
            val stopFinally = Regex(
                """(?s)^ {8}withContext\(NonCancellable \+ Dispatchers\.Main\) \{\n.*?\n {12}\} finally \{\n(.*?)\n {12}\}\n {8}\}""",
                RegexOption.MULTILINE,
            ).find(stop)?.groupValues?.get(1).orEmpty()
            if (!Regex("""(?m)^ {16}webView\?\.destroy\(\)\n {16}synchronized\(initializedLock\) \{\n {20}webView = null\n {16}\}$""").containsMatchIn(stopFinally)) {
                add(stopClearsLate)
            }
            if ("webView?.takeIf { !ending }?.evaluateJavascript(" !in body(code, "private fun installLocalStorage()").orEmpty()) {
                add(restoreIntoEnding)
            }
            if ("geolocationInterface.endWatches()" !in body(code, "private fun endSession(view: WebView)").orEmpty()) {
                add(noEndWatches)
            }
            if ("if (webView != null && !ending) _readyState.value = true" !in
                body(code, "private fun markReadyUnlessEnded()").orEmpty()
            ) {
                add(readyWhileEnding)
            }
            val loadApp = body(code, "private suspend fun loadApp(url: String)").orEmpty()
            if (!loadAppReturn.containsMatchIn(loadApp) || "check(webView != null)" in loadApp) add(loadAppThrows)
            val loadAppJs = body(code, "override suspend fun loadAppJs(jsUrl: String)").orEmpty()
            if (!loadAppJsReturn.containsMatchIn(loadAppJs) || "?: error(" in loadAppJs) add(loadAppJsThrows)
            val blocks = mainBlock.findAll(loadAppJs).map { it.groupValues[2] }.toList()
            val outside = mainBlock.replace(loadAppJs, "")
            val heads = blocks.map { block -> block.lines().first { it.isNotBlank() }.trim() }
            if (blocks.size != 2 ||
                heads.any { it != "val view = webView?.takeIf { !ending } ?: return@withContext" } ||
                blocks.any { viewMention.findAll(it).count() != 1 } ||
                viewMention.findAll(outside).count() != 1
            ) {
                add(loadAppJsViewRead)
            }
        }
    }

    @Test
    fun theRunnerEndsSessionsAsDesigned() {
        assertEquals(emptyList(), problems(source))
    }

    private fun String.edited(old: String, new: String): String {
        assertTrue(contains(old), "the runner no longer holds the text this edit replaces: $old")
        assertEquals(1, split(old).size - 1, "the text this edit replaces is not unique: $old")
        return replace(old, new)
    }

    @Test
    fun knownBadEditsAreNoticed() {
        val proxy = "                    applyNetworkProxy(allowed)\n"
        val call = "                    if (!allowed && !denyConstruction) endGrantedSessionOnDenial()\n"
        val context = "withContext(NonCancellable + Dispatchers.Main) {\n            if (webView == null) return@withContext"
        val flag = "            ending = true\n"
        val endLine = "            webView?.let { endSession(it) }\n"
        val edits: Map<String, Pair<String, (String) -> String>> = mapOf(
            "the collector no longer ends the session" to (noCollectorEnd to { it.edited(call, "") }),
            "a denied construction ends too" to
                (wrongCondition to { it.edited("if (!allowed && !denyConstruction) endG", "if (!allowed) endG") }),
            "the session ends before the proxy call" to (noCollectorEnd to { it.edited(proxy + call, call + proxy) }),
            "stop() can cancel session teardown" to
                (cancellable to { it.edited(context, context.replace("NonCancellable + ", "")) }),
            "the ending flag is dropped" to (noEndingFlag to { it.edited(flag, "") }),
            "the session is left open" to (noEnd to { it.edited(endLine, "") }),
            "readiness stays up during teardown" to
                (readyWhileEndingSession to { it.edited(flag + "            _readyState.value = false\n", flag) }),
            "stop() cancels the collector without waiting" to
                (noJoin to { it.edited("networkPermissionCollector?.cancelAndJoin()", "networkPermissionCollector?.cancel()") }),
            "stop() clears the view after its main-thread block again" to
                (stopClearsLate to {
                    it.edited(
                        "                synchronized(initializedLock) {\n                    webView = null\n                }\n",
                        "",
                    ).edited(
                        "            }\n        }\n    }\n\n    // A session built as granted",
                        "            }\n        }\n        synchronized(initializedLock) {\n            webView = null\n        }\n    }\n\n    // A session built as granted",
                    )
                }),
            "stop()'s teardown leaves the main thread" to
                (stopClearsLate to { it.edited("        withContext(NonCancellable + Dispatchers.Main) {\n            try {", "        withContext(NonCancellable) {\n            try {") }),
            "installLocalStorage runs in an ending session" to
                (restoreIntoEnding to { it.edited("webView?.takeIf { !ending }?.evaluateJavascript(WebViewJSLocalStorageInterface.INSTALL_JS", "webView?.evaluateJavascript(WebViewJSLocalStorageInterface.INSTALL_JS") }),
            "the dead state keeps location watches" to
                (noEndWatches to { it.edited("        geolocationInterface.endWatches()\n", "") }),
            "readiness ignores the ending flag" to
                (readyWhileEnding to { it.edited("webView != null && !ending) _readyState", "webView != null) _readyState") }),
            "loadApp throws on an ended session" to
                (loadAppThrows to { it.edited("        if (webView == null) return\n", "        check(webView != null) { \"WebView not initialized\" }\n") }),
            "loadAppJs throws on an ended session" to
                (loadAppJsThrows to { it.edited("logger.w { \"Not loading the app script: the session has ended\" }\n            return", "error(\"Not loading the app script: the session has ended\")") }),
            "loadAppJs's denied block uses a view read before it" to
                (loadAppJsViewRead to {
                    it.edited(
                        "            withContext(Dispatchers.Main) {\n                val view = webView?.takeIf { !ending } ?: return@withContext\n",
                        "            val view = webView ?: return\n            withContext(Dispatchers.Main) {\n",
                    )
                }),
            "loadAppJs's granted block calls the field without reading it first" to
                (loadAppJsViewRead to {
                    it.edited(
                        "            val view = webView?.takeIf { !ending } ?: return@withContext\n            // The WebView's own",
                        "            val view = webView!!\n            // The WebView's own",
                    )
                }),
            "loadAppJs's granted block loads the script into an ending session" to
                (loadAppJsViewRead to {
                    it.edited(
                        "            val view = webView?.takeIf { !ending } ?: return@withContext\n            // The WebView's own",
                        "            val view = webView ?: return@withContext\n            // The WebView's own",
                    )
                }),
            "loadAppJs reads the view under another name at entry" to
                (loadAppJsViewRead to {
                    it.edited(
                        "        if (!denyConstruction) installLocalStorage()\n",
                        "        val captured = webView\n        if (!denyConstruction) installLocalStorage()\n",
                    )
                }),
        )
        for ((name, case) in edits) {
            val (expected, edit) = case
            assertEquals(listOf(expected), problems(edit(source)), name)
        }
    }
}
