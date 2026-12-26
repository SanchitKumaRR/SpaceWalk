package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.agent.AgentEventBus
import com.example.agent.ColorScanner
import com.example.agent.PointerAnimMode
import com.example.navigation.ElementUidGenerator
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.math.cos
import kotlin.math.sin
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class IndexedElement(
    val handle: String,
    val label: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val viewId: String,
    val packageName: String,
    val uid: String = "",
)

/**
 * Full precision mobile device control AccessibilityService for Aurora — SpaceWalk v1.0.0.
 * - ALWAYS filters out Aurora's own overlay package & IME windows so typing/tapping ALWAYS hits
 *   the real target app underneath (never Omni's own follow-up textbox!)
 * - Uses real physical display dimensions (API 30+ WindowMetrics / pre-30 getRealMetrics)
 * - Ranks element queries via ElementPrecision (exact > whole word > startsWith > contains,
 *   tie-broken by clickable/editable & smallest visible area)
 * - Supports @eN handles, @cN HSV color handles, clipped safe tap centers, live node refresh,
 *   and ACTION_SET_TEXT with automatic clipboard ACTION_PASTE fallback
 */
class AgentAccessibilityService : AccessibilityService() {

    private val screenshotExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val elementRegistry = ConcurrentHashMap<String, IndexedElement>()
    private val textBoxRegistry = ConcurrentHashMap<String, IndexedElement>()
    private val uidRegistry = ConcurrentHashMap<String, IndexedElement>()
    @Volatile
    private var cachedPixelBitmap: Bitmap? = null
    @Volatile
    private var cachedPixelTimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentEventBus.isAccessibilityConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        runCatching {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != packageName && !isSystemNoisePackage(pkg)) {
                AgentEventBus.activePackage.value = pkg
                val detected = extractVisibleUrl(getTargetAppRoot(), pkg)
                if (!detected.isNullOrBlank()) {
                    AgentEventBus.activeBrowserUrl.value = detected
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        AgentEventBus.isAccessibilityConnected.value = false
        runCatching { screenshotExecutor.shutdown() }
        runCatching { cachedPixelBitmap?.recycle() }
        cachedPixelBitmap = null
        super.onDestroy()
    }

    private fun isSystemNoisePackage(pkg: String): Boolean =
        pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("honeyboard")

    /** Returns true physical screen pixel size (including status/nav bars) matching getBoundsInScreen. */
    private fun getRealScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = wm.currentWindowMetrics.bounds
                if (b.width() > 0 && b.height() > 0) return b.width() to b.height()
            } else {
                val dm = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay?.getRealMetrics(dm)
                if (dm.widthPixels > 0 && dm.heightPixels > 0) return dm.widthPixels to dm.heightPixels
            }
        }
        val fallback = resources.displayMetrics
        return fallback.widthPixels.coerceAtLeast(1) to fallback.heightPixels.coerceAtLeast(1)
    }

    /**
     * Resolves the real foreground application window root, strictly skipping Aurora's own
     * floating overlay window, soft keyboard (IME), and system bars.
     */
    private fun getTargetAppRoot(): AccessibilityNodeInfo? {
        runCatching {
            val winList = windows.orEmpty()
            // 1. Prefer the highest-layer TYPE_APPLICATION window that isn't Aurora itself
            val appWindows = winList
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.layer }
            for (win in appWindows) {
                val root = runCatching { win.root }.getOrNull() ?: continue
                val pkg = root.packageName?.toString().orEmpty()
                if (pkg.isNotBlank() && pkg != packageName) {
                    return root
                }
            }
            // 2. Fallback: any non-self, non-IME, non-overlay window with a readable root
            for (win in winList.sortedByDescending { it.layer }) {
                if (win.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
                    win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
                ) continue
                val root = runCatching { win.root }.getOrNull() ?: continue
                val pkg = root.packageName?.toString().orEmpty()
                if (pkg.isNotBlank() && pkg != packageName && !isSystemNoisePackage(pkg)) {
                    return root
                }
            }
        }
        // 3. Last resort: rootInActiveWindow, ONLY if it is not Aurora's own package
        val active = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        val pkg = active.packageName?.toString().orEmpty()
        return if (pkg.isNotBlank() && pkg != packageName) active else null
    }

    fun getCurrentBrowserUrl(): String? = runCatching {
        val root = getTargetAppRoot() ?: return AgentEventBus.activeBrowserUrl.value
        val pkg = root.packageName?.toString().orEmpty()
        extractVisibleUrl(root, pkg) ?: AgentEventBus.activeBrowserUrl.value
    }.getOrDefault(AgentEventBus.activeBrowserUrl.value)

    fun getScreenStateSummary(maxNodes: Int = 90, region: String = "all"): String = runCatching {
        val root = getTargetAppRoot() ?: return "No active target app window available."
        val (screenW, screenH) = getRealScreenSize()
        val pkg = root.packageName?.toString().orEmpty()
        val url = extractVisibleUrl(root, pkg)
        val zone = ColorScanner.parseRegion(region, screenW, screenH)

        if (region.equals("all", ignoreCase = true)) {
            elementRegistry.clear()
            textBoxRegistry.clear()
            uidRegistry.clear()
        }

        val lines = mutableListOf<String>()
        val tbSummary = mutableListOf<String>()
        lines += "Screen: ${screenW}x${screenH} | Zone: ${region.lowercase()}"
        lines += "App: $pkg"
        if (!url.isNullOrBlank()) lines += "Browser URL: $url"

        var index = if (region.equals("all", ignoreCase = true)) 1 else (elementRegistry.size + 1)
        var tbIndex = if (region.equals("all", ignoreCase = true)) 1 else (textBoxRegistry.size + 1)
        var added = 0
        val seenKeys = HashSet<String>()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || added >= maxNodes || depth > 32) return
            val nodePkg = runCatching { node.packageName?.toString().orEmpty() }.getOrDefault("")
            if (nodePkg == packageName) return

            val visibleToUser = runCatching { node.isVisibleToUser }.getOrDefault(true)
            val text = runCatching { node.text?.toString()?.trim().orEmpty() }.getOrDefault("")
            val desc = runCatching { node.contentDescription?.toString()?.trim().orEmpty() }.getOrDefault("")
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { node.hintText?.toString()?.trim().orEmpty() }.getOrDefault("")
            } else ""
            val viewId = runCatching { node.viewIdResourceName?.substringAfterLast('/').orEmpty() }.getOrDefault("")
            val clickable = runCatching { node.isClickable }.getOrDefault(false)
            val editable = runCatching { isEditableInputNode(node) }.getOrDefault(false)
            val scrollable = runCatching { node.isScrollable }.getOrDefault(false)
            val checked = runCatching { node.isChecked }.getOrDefault(false)
            val focused = runCatching { node.isFocused }.getOrDefault(false)

            val interesting = text.isNotEmpty() || desc.isNotEmpty() || hint.isNotEmpty() ||
                clickable || editable || scrollable

            if (visibleToUser && interesting) {
                val bounds = Rect()
                runCatching { node.getBoundsInScreen(bounds) }
                val safePt = ElementPrecision.clampSafeCenter(
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom,
                    screenW = screenW,
                    screenH = screenH,
                )
                val inZone = safePt != null &&
                    safePt.x.toInt() in zone.left..zone.right &&
                    safePt.y.toInt() in zone.top..zone.bottom

                if (safePt != null && inZone) {
                    val primary = when {
                        text.isNotEmpty() -> text.take(64)
                        desc.isNotEmpty() -> desc.take(64)
                        hint.isNotEmpty() -> "hint:${hint.take(40)}"
                        viewId.isNotEmpty() -> viewId
                        editable -> "input_box"
                        scrollable -> "scroll_area"
                        else -> "button"
                    }
                    val cx = safePt.x.toInt()
                    val cy = safePt.y.toInt()
                    val dedupKey = "$primary|${cx / 8}|${cy / 8}|$clickable|$editable"
                    if (seenKeys.add(dedupKey)) {
                        val handle = "@e$index"
                        val uid = ElementUidGenerator.computeUid(
                            packageName = pkg,
                            className = runCatching { node.className?.toString().orEmpty() }.getOrDefault(""),
                            viewId = viewId,
                            label = primary,
                            left = bounds.left,
                            top = bounds.top,
                            right = bounds.right,
                            bottom = bounds.bottom,
                        )
                        val indexed = IndexedElement(
                            handle = handle,
                            label = primary,
                            bounds = Rect(bounds),
                            clickable = clickable,
                            editable = editable,
                            scrollable = scrollable,
                            viewId = viewId,
                            packageName = pkg,
                            uid = uid,
                        )
                        elementRegistry[handle] = indexed
                        uidRegistry[uid.lowercase()] = indexed
                        val tbTag = if (editable) {
                            val tHandle = "@t$tbIndex"
                            textBoxRegistry[tHandle] = indexed.copy(handle = tHandle)
                            tbSummary += "$tHandle/$uid \"${primary.take(20)}\" ($cx,$cy)"
                            tbIndex++
                            " TEXTBOX=$tHandle"
                        } else ""
                        val flags = buildList {
                            if (clickable) add("tap")
                            if (editable) add("input")
                            if (scrollable) add("scroll")
                            if (checked) add("checked")
                            if (focused) add("focused")
                        }.joinToString(",")
                        val idSuffix = if (viewId.isNotEmpty() && viewId != primary) " id=$viewId" else ""
                        lines += "$handle $uid$tbTag [$primary] ($cx,$cy) b[${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}]${if (flags.isNotEmpty()) " ($flags)" else ""}$idSuffix"
                        index++
                        added++
                    }
                }
            }
            val count = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
                if (added >= maxNodes) break
            }
        }
        walk(root, 0)
        if (tbSummary.isNotEmpty()) {
            lines.add(2, "Text Boxes: ${tbSummary.take(6).joinToString(" | ")}")
        }
        if (added == 0) lines += "(No interactive elements found in this zone.)"
        lines.joinToString("\n")
    }.getOrDefault("Unable to read active window.")

    suspend fun findByColorSummary(colorName: String, region: String = "all"): String {
        val snap = takeScreenshotClean()
            ?: return "Color scanning requires Android 11+ Accessibility screenshot access. Try reading screen handles instead."
        return runCatching {
            val matches = ColorScanner.scanBitmapForColor(snap, colorName, region)
            snap.recycle()
            AgentEventBus.colorHandles.clear()
            AgentEventBus.colorHandles.addAll(matches)
            if (matches.isEmpty()) {
                "No clear '$colorName' elements found in '$region' zone."
            } else {
                val first = matches.first()
                AgentEventBus.movePointer(first.centerX.toFloat(), first.centerY.toFloat(), "Found ${matches.size} $colorName", click = false)
                buildString {
                    appendLine("Found ${matches.size} $colorName region(s) in '$region' (pass @cN directly to tap_element):")
                    matches.forEach { appendLine(it.formatLine()) }
                }.trim()
            }
        }.getOrElse {
            runCatching { snap.recycle() }
            "Color scan failed: ${it.message}"
        }
    }

    /** Returns live visible nodes sorted by precision score (exact > whole word > startsWith > contains > area). */
    fun findNodes(query: String, limit: Int = 10): List<AccessibilityNodeInfo> {
        val root = getTargetAppRoot() ?: return emptyList()
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val (screenW, screenH) = getRealScreenSize()

        val scored = mutableListOf<Triple<AccessibilityNodeInfo, Int, Long>>()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 32) return
            val nodePkg = runCatching { node.packageName?.toString().orEmpty() }.getOrDefault("")
            if (nodePkg == packageName) return

            val visibleToUser = runCatching { node.isVisibleToUser }.getOrDefault(true)
            if (visibleToUser) {
                val bounds = Rect()
                runCatching { node.getBoundsInScreen(bounds) }
                val safePt = ElementPrecision.clampSafeCenter(
                    bounds.left, bounds.top, bounds.right, bounds.bottom, screenW, screenH,
                )
                if (safePt != null) {
                    val candidate = ElementCandidate(
                        text = runCatching { node.text?.toString()?.trim().orEmpty() }.getOrDefault(""),
                        contentDescription = runCatching { node.contentDescription?.toString()?.trim().orEmpty() }.getOrDefault(""),
                        viewIdLeaf = runCatching { node.viewIdResourceName?.substringAfterLast('/').orEmpty() }.getOrDefault(""),
                        hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching { node.hintText?.toString()?.trim().orEmpty() }.getOrDefault("")
                        } else "",
                        clickable = runCatching { node.isClickable }.getOrDefault(false),
                        editable = runCatching { node.isEditable }.getOrDefault(false),
                        left = bounds.left,
                        top = bounds.top,
                        right = bounds.right,
                        bottom = bounds.bottom,
                    )
                    val score = ElementPrecision.scoreMatch(q, candidate)
                    if (score > 0) {
                        scored += Triple(node, score, candidate.area)
                    }
                }
            }
            val count = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
            }
        }
        walk(root, 0)
        return scored
            .sortedWith(compareByDescending<Triple<AccessibilityNodeInfo, Int, Long>> { it.second }.thenBy { it.third })
            .take(limit)
            .map { it.first }
    }

    fun findElementSummary(query: String): String = runCatching {
        val handle = query.trim()
        if (handle.startsWith("@e", ignoreCase = true)) {
            val el = elementRegistry[handle.lowercase()] ?: elementRegistry[handle]
                ?: return "Handle $handle not found. Call get_screen_state first."
            return "$handle [${el.label}] (${el.bounds.centerX()},${el.bounds.centerY()}) b[${el.bounds.left},${el.bounds.top},${el.bounds.right},${el.bounds.bottom}] click=${el.clickable} input=${el.editable}"
        }
        if (handle.startsWith("@c", ignoreCase = true)) {
            val c = AgentEventBus.colorHandles.firstOrNull { it.id.equals(handle, ignoreCase = true) }
                ?: return "Color handle $handle not found. Call find_by_color first."
            return c.formatLine()
        }
        val matches = findNodes(query, limit = 8)
        if (matches.isEmpty()) return "No element matching '$query' found."
        matches.mapIndexed { idx, node ->
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val vid = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
            "[$idx] (${bounds.centerX()},${bounds.centerY()}) b[${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}] text='${txt.take(50)}' desc='${desc.take(50)}' id='$vid' click=${node.isClickable}"
        }.joinToString("\n")
    }.getOrDefault("Search failed.")

    fun tapElement(query: String, matchIndex: Int = 0): Pair<Boolean, String> = runCatching {
        AgentEventBus.releaseOverlayFocus()
        val (screenW, screenH) = getRealScreenSize()
        val trimmed = query.trim()

        // 1. Direct color region handle (@c1, @c2, ...)
        if (trimmed.startsWith("@c", ignoreCase = true)) {
            val match = AgentEventBus.colorHandles.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }
                ?: return false to "Color handle '$trimmed' not found. Call find_by_color first."
            val safe = ElementPrecision.clampSafeCenter(
                match.left, match.top, match.right, match.bottom, screenW, screenH,
            ) ?: return false to "Color handle '$trimmed' is outside visible screen."
            AgentEventBus.movePointer(safe.x, safe.y, "Tapping ${match.colorName}", click = true)
            val ok = tapScreen(safe.x, safe.y, holdMs = 75L)
            return ok to if (ok) "Tapped ${match.colorName} region $trimmed at (${safe.x.toInt()},${safe.y.toInt()})." else "Tap failed for $trimmed."
        }

        // 2. Direct UI handle (@e1, @e2, ...) — re-resolve LIVE refreshed node first!
        if (trimmed.startsWith("@e", ignoreCase = true)) {
            val indexed = elementRegistry[trimmed.lowercase()] ?: elementRegistry[trimmed]
                ?: return false to "Handle '$trimmed' not found. Call get_screen_state to refresh handles."
            val root = getTargetAppRoot()
            val liveNode = findBestLiveMatchForHandle(root, indexed)
            val targetBounds = if (liveNode != null) {
                runCatching { liveNode.refresh() }
                Rect().also { liveNode.getBoundsInScreen(it) }.takeIf { it.width() > 4 && it.height() > 4 } ?: indexed.bounds
            } else {
                indexed.bounds
            }
            val safe = ElementPrecision.clampSafeCenter(
                targetBounds.left, targetBounds.top, targetBounds.right, targetBounds.bottom, screenW, screenH,
            ) ?: return false to "Element '$trimmed' is off-screen."
            AgentEventBus.movePointer(safe.x, safe.y, "Tapping \"${indexed.label.take(18)}\"", click = true)

            if (liveNode != null && tryClickNodeOrParent(liveNode)) {
                return true to "Clicked $trimmed [${indexed.label}] at (${safe.x.toInt()},${safe.y.toInt()})."
            }
            val ok = tapScreen(safe.x, safe.y, holdMs = 75L)
            return ok to if (ok) "Tapped $trimmed [${indexed.label}] at (${safe.x.toInt()},${safe.y.toInt()})." else "Tap gesture cancelled for $trimmed."
        }

        // 3. Precision-ranked semantic query match (text / desc / viewId / hint)
        val matches = findNodes(trimmed, limit = 12)
        if (matches.isEmpty()) return false to "No element matching '$trimmed' found."
        val node = matches.getOrNull(matchIndex.coerceIn(0, matches.lastIndex)) ?: matches.first()
        runCatching { node.refresh() }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val safe = ElementPrecision.clampSafeCenter(
            bounds.left, bounds.top, bounds.right, bounds.bottom, screenW, screenH,
        ) ?: return false to "Element '$trimmed' is off-screen."
        AgentEventBus.movePointer(safe.x, safe.y, "Tapping \"${trimmed.take(18)}\"", click = true)

        if (tryClickNodeOrParent(node)) {
            return true to "Clicked '$trimmed' at (${safe.x.toInt()},${safe.y.toInt()})."
        }
        val ok = tapScreen(safe.x, safe.y, holdMs = 75L)
        ok to if (ok) "Tapped '$trimmed' at (${safe.x.toInt()},${safe.y.toInt()})." else "Tap gesture cancelled for '$trimmed'."
    }.getOrElse { false to "Tap element error: ${it.message}" }

    private fun findBestLiveMatchForHandle(
        root: AccessibilityNodeInfo?,
        indexed: IndexedElement,
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val cx = indexed.bounds.centerX()
        val cy = indexed.bounds.centerY()
        // 1. Prefer node matching exact viewId / label near original center
        if (indexed.viewId.isNotBlank() || indexed.label.isNotBlank()) {
            val candidates = findNodes(
                indexed.viewId.ifBlank { indexed.label },
                limit = 8,
            )
            val nearHit = candidates.minByOrNull { n ->
                val b = Rect().also { n.getBoundsInScreen(it) }
                val dx = (b.centerX() - cx).toLong()
                val dy = (b.centerY() - cy).toLong()
                dx * dx + dy * dy
            }
            if (nearHit != null) {
                val b = Rect().also { nearHit.getBoundsInScreen(it) }
                val distSq = (b.centerX() - cx).toLong() * (b.centerX() - cx) +
                    (b.centerY() - cy).toLong() * (b.centerY() - cy)
                if (distSq <= 180L * 180L) return nearHit
            }
        }
        // 2. Fallback: smallest interactive node containing the saved center point
        return findNodeAtCenter(root, cx, cy)
    }

    private fun tryClickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        var depth = 0
        while (target != null && depth < 6) {
            val pkg = runCatching { target?.packageName?.toString().orEmpty() }.getOrDefault("")
            if (pkg == packageName) return false
            if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            target = runCatching { target?.parent }.getOrNull()
            depth++
        }
        // Also try ACTION_CLICK directly if the node itself claims clickability or accepts click action
        return runCatching {
            node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK } &&
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrDefault(false)
    }

    private fun findNodeAtCenter(root: AccessibilityNodeInfo?, x: Int, y: Int): AccessibilityNodeInfo? {
        if (root == null) return null
        var best: AccessibilityNodeInfo? = null
        var bestArea = Int.MAX_VALUE

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 32) return
            val pkg = runCatching { node.packageName?.toString().orEmpty() }.getOrDefault("")
            if (pkg == packageName) return
            val b = Rect()
            runCatching { node.getBoundsInScreen(b) }
            if (b.contains(x, y)) {
                val area = b.width() * b.height()
                if (area in 1 until bestArea && (node.isClickable || node.isEditable)) {
                    bestArea = area
                    best = node
                }
                val count = runCatching { node.childCount }.getOrDefault(0)
                for (i in 0 until count) {
                    walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
                }
            }
        }
        walk(root, 0)
        return best
    }

    private fun dispatchWithPassThrough(
        gesture: GestureDescription,
        durationMs: Long,
        onResult: ((Boolean) -> Unit)? = null,
    ): Boolean {
        AgentEventBus.releaseOverlayFocus()
        AgentEventBus.setPassThrough(true)
        val restoreDelay = (durationMs + 160L).coerceIn(220L, 4200L)
        val restoreRunnable = Runnable { AgentEventBus.setPassThrough(false) }
        mainHandler.postDelayed(restoreRunnable, restoreDelay)
        val started = runCatching {
            dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(restoreRunnable)
                        AgentEventBus.setPassThrough(false)
                        onResult?.invoke(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(restoreRunnable)
                        AgentEventBus.setPassThrough(false)
                        onResult?.invoke(false)
                    }
                },
                mainHandler,
            )
        }.getOrDefault(false)
        if (!started) {
            mainHandler.removeCallbacks(restoreRunnable)
            AgentEventBus.setPassThrough(false)
        }
        return started
    }

    fun tapScreen(x: Float, y: Float, holdMs: Long = 70L, onResult: ((Boolean) -> Unit)? = null): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val cx = x.coerceIn(4f, (screenW - 4).toFloat())
        val cy = y.coerceIn(4f, (screenH - 4).toFloat())
        val dur = holdMs.coerceIn(30L, 2000L)
        AgentEventBus.movePointer(cx, cy, "Tapping Screen", click = true)
        val path = Path().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchWithPassThrough(gesture, dur, onResult)
    }

    fun doubleTapScreen(x: Float, y: Float): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val cx = x.coerceIn(4f, (screenW - 4).toFloat())
        val cy = y.coerceIn(4f, (screenH - 4).toFloat())
        AgentEventBus.movePointer(cx, cy, "Double-Tapping", click = true, mode = PointerAnimMode.DOUBLE_TAP, clickBurstCount = 2)
        val path1 = Path().apply { moveTo(cx, cy) }
        val path2 = Path().apply { moveTo(cx, cy) }
        val s1 = GestureDescription.StrokeDescription(path1, 0L, 45L)
        val s2 = GestureDescription.StrokeDescription(path2, 110L, 45L)
        val gesture = GestureDescription.Builder().addStroke(s1).addStroke(s2).build()
        return dispatchWithPassThrough(gesture, 200L)
    }

    fun tripleTapScreen(x: Float, y: Float): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val cx = x.coerceIn(4f, (screenW - 4).toFloat())
        val cy = y.coerceIn(4f, (screenH - 4).toFloat())
        AgentEventBus.movePointer(cx, cy, "Triple-Tapping", click = true, mode = PointerAnimMode.TRIPLE_TAP, clickBurstCount = 3)
        val p1 = Path().apply { moveTo(cx, cy) }
        val p2 = Path().apply { moveTo(cx, cy) }
        val p3 = Path().apply { moveTo(cx, cy) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0L, 40L))
            .addStroke(GestureDescription.StrokeDescription(p2, 95L, 40L))
            .addStroke(GestureDescription.StrokeDescription(p3, 190L, 40L))
            .build()
        return dispatchWithPassThrough(gesture, 290L)
    }

    fun longPressScreen(x: Float, y: Float, durationMs: Long = 650L): Boolean {
        val dur = durationMs.coerceIn(450L, 3500L)
        AgentEventBus.movePointer(x, y, "Pressing & Holding", click = true, mode = PointerAnimMode.TAP)
        return tapScreen(x, y, holdMs = dur)
    }

    fun drawPolyline(points: List<Pair<Float, Float>>, durationMs: Long = 520L): Boolean {
        if (points.size < 2) return false
        val (screenW, screenH) = getRealScreenSize()
        val clamped = points.map { (x, y) ->
            x.coerceIn(4f, (screenW - 4).toFloat()) to y.coerceIn(4f, (screenH - 4).toFloat())
        }
        val path = Path().apply {
            moveTo(clamped.first().first, clamped.first().second)
            for (i in 1 until clamped.size) {
                lineTo(clamped[i].first, clamped[i].second)
            }
        }
        val dur = durationMs.coerceIn(120L, 4000L)
        AgentEventBus.movePointer(
            clamped.first().first,
            clamped.first().second,
            "Drawing Vector",
            click = false,
            dragging = true,
            mode = PointerAnimMode.SWIPE,
        )
        AgentEventBus.movePointer(
            clamped.last().first,
            clamped.last().second,
            "Drawing Vector",
            click = false,
            dragging = true,
            mode = PointerAnimMode.SWIPE,
        )
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchWithPassThrough(gesture, dur)
    }

    fun pinchZoom(scale: Float, cx: Float? = null, cy: Float? = null, durationMs: Long = 380L): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val centerX = (cx ?: (screenW * 0.5f)).coerceIn(80f, (screenW - 80).toFloat())
        val centerY = (cy ?: (screenH * 0.5f)).coerceIn(80f, (screenH - 80).toFloat())
        val baseDist = (minOf(screenW, screenH) * 0.14f).coerceIn(80f, 260f)
        val zoomIn = scale >= 1f
        val startR = if (zoomIn) baseDist * 0.45f else baseDist * 1.2f
        val endR = if (zoomIn) baseDist * (1.25f * scale.coerceIn(1f, 2.5f)) else baseDist * (0.4f * scale.coerceIn(0.3f, 1f))
        val s1 = listOf((centerX - startR) to centerY, (centerX - endR) to centerY)
        val s2 = listOf((centerX + startR) to centerY, (centerX + endR) to centerY)
        return multiTouchStrokes(listOf(s1, s2), durationMs = durationMs, label = if (zoomIn) "Zooming In" else "Zooming Out")
    }

    fun rotateGesture(angleDeg: Float, cx: Float? = null, cy: Float? = null, durationMs: Long = 420L): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val centerX = (cx ?: (screenW * 0.5f)).coerceIn(80f, (screenW - 80).toFloat())
        val centerY = (cy ?: (screenH * 0.5f)).coerceIn(80f, (screenH - 80).toFloat())
        val r = (minOf(screenW, screenH) * 0.16f).coerceIn(90f, 260f)
        val steps = 12
        val totalRad = Math.toRadians(angleDeg.toDouble())
        val s1 = (0..steps).map { i ->
            val a = totalRad * (i.toDouble() / steps)
            (centerX + cos(a).toFloat() * r) to (centerY + sin(a).toFloat() * r)
        }
        val s2 = (0..steps).map { i ->
            val a = Math.PI + totalRad * (i.toDouble() / steps)
            (centerX + cos(a).toFloat() * r) to (centerY + sin(a).toFloat() * r)
        }
        return multiTouchStrokes(listOf(s1, s2), durationMs = durationMs, label = "Rotating ${angleDeg.toInt()}°")
    }

    fun multiTouchStrokes(
        strokes: List<List<Pair<Float, Float>>>,
        durationMs: Long = 340L,
        label: String = "Multi-Touch",
        gameReticle: Boolean = false,
    ): Boolean {
        val valid = strokes.filter { it.isNotEmpty() }.take(GestureDescription.getMaxStrokeCount().coerceAtLeast(2))
        if (valid.isEmpty()) return false
        val (screenW, screenH) = getRealScreenSize()
        val dur = durationMs.coerceIn(60L, 3500L)
        val builder = GestureDescription.Builder()

        val firstEnd = valid[0].last()
        val secondEnd = valid.getOrNull(1)?.last()
        AgentEventBus.movePointer(
            x = firstEnd.first.coerceIn(4f, (screenW - 4).toFloat()),
            y = firstEnd.second.coerceIn(4f, (screenH - 4).toFloat()),
            label = label,
            click = false,
            dragging = true,
            mode = if (gameReticle) PointerAnimMode.GAME_RETICLE else PointerAnimMode.MULTI_TOUCH,
            secondaryX = secondEnd?.first?.coerceIn(4f, (screenW - 4).toFloat()),
            secondaryY = secondEnd?.second?.coerceIn(4f, (screenH - 4).toFloat()),
            gameReticle = gameReticle,
        )

        for (pts in valid) {
            val path = Path()
            val p0x = pts[0].first.coerceIn(4f, (screenW - 4).toFloat())
            val p0y = pts[0].second.coerceIn(4f, (screenH - 4).toFloat())
            path.moveTo(p0x, p0y)
            for (i in 1 until pts.size) {
                path.lineTo(
                    pts[i].first.coerceIn(4f, (screenW - 4).toFloat()),
                    pts[i].second.coerceIn(4f, (screenH - 4).toFloat()),
                )
            }
            builder.addStroke(GestureDescription.StrokeDescription(path, 0L, dur))
        }
        return dispatchWithPassThrough(builder.build(), dur)
    }

    /** Returns the ARGB pixel color at screen coordinate (x, y) using a short-lived cached screenshot. */
    suspend fun readPixelColorArgb(x: Int, y: Int): Int? {
        AgentEventBus.setPixelWatchPointer(x.toFloat(), y.toFloat(), "Checking pixel ($x,$y)")
        val now = System.currentTimeMillis()
        var bmp = cachedPixelBitmap
        if (bmp == null || bmp.isRecycled || (now - cachedPixelTimeMs) > 350L) {
            val fresh = takeScreenshotClean() ?: return null
            val old = cachedPixelBitmap
            cachedPixelBitmap = fresh
            cachedPixelTimeMs = now
            if (old != null && old !== fresh && !old.isRecycled) runCatching { old.recycle() }
            bmp = fresh
        }
        return runCatching {
            val cx = x.coerceIn(0, bmp.width - 1)
            val cy = y.coerceIn(0, bmp.height - 1)
            bmp.getPixel(cx, cy)
        }.getOrNull()
    }

    fun getRealScreenDimensions(): Pair<Int, Int> = getRealScreenSize()

    /** Normalizes `[0..1]`, `[0..100]`, or raw pixel coordinate relative to real screen axis length. */
    private fun resolveAxisCoord(raw: Float, axisPx: Float): Float {
        if (!raw.isFinite()) return axisPx * 0.5f
        return when {
            raw in 0f..1f -> raw * axisPx
            raw in 0f..100f && raw > 1f -> (raw / 100f) * axisPx
            else -> raw
        }
    }

    /**
     * Dispatches a swipe with an explicit overlay pass-through settle delay (so our own floating
     * window never swallows the gesture) and awaits Android's real `onCompleted`/`onCancelled`.
     */
    suspend fun swipeScreenAwait(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 320L,
        allowEdgeSwipe: Boolean = false,
    ): Boolean {
        AgentEventBus.releaseOverlayFocus()
        AgentEventBus.setPassThrough(true)
        kotlinx.coroutines.delay(70L)
        return suspendCancellableCoroutine { cont ->
            val started = swipeScreen(
                x1 = x1,
                y1 = y1,
                x2 = x2,
                y2 = y2,
                durationMs = durationMs,
                allowEdgeSwipe = allowEdgeSwipe,
                onResult = { ok -> if (cont.isActive) cont.resume(ok) },
            )
            if (!started && cont.isActive) cont.resume(false)
        }
    }

    /** Scrolls cleanly in `UP`, `DOWN`, `LEFT`, or `RIGHT` and awaits real gesture completion. */
    suspend fun scrollDirectionAwait(direction: String, amount: Float = 0.65f): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val w = screenW.toFloat()
        val h = screenH.toFloat()
        val amt = amount.coerceIn(0.25f, 0.88f)
        val cx = w * 0.5f
        val safeTop = h * 0.26f
        val safeBottom = h * 0.76f
        val midY = (safeTop + safeBottom) * 0.5f
        val halfSpan = ((safeBottom - safeTop) * 0.5f) * amt
        val startDownY = (midY + halfSpan).coerceIn(safeTop, safeBottom)
        val endDownY = (midY - halfSpan).coerceIn(safeTop, safeBottom)
        return when (direction.trim().uppercase()) {
            "DOWN" -> {
                AgentEventBus.emitScrollWave(0f, -1f, "Scrolling Down")
                swipeScreenAwait(cx, startDownY, cx, endDownY, durationMs = 360L, allowEdgeSwipe = false)
            }
            "UP" -> {
                AgentEventBus.emitScrollWave(0f, 1f, "Scrolling Up")
                swipeScreenAwait(cx, endDownY, cx, startDownY, durationMs = 360L, allowEdgeSwipe = false)
            }
            "LEFT" -> {
                AgentEventBus.emitScrollWave(1f, 0f, "Scrolling Left")
                swipeScreenAwait(w * 0.22f, midY, (w * (0.22f + amt * 0.56f)).coerceAtMost(w * 0.86f), midY, 320L, allowEdgeSwipe = false)
            }
            "RIGHT" -> {
                AgentEventBus.emitScrollWave(-1f, 0f, "Scrolling Right")
                swipeScreenAwait(w * 0.78f, midY, (w * (0.78f - amt * 0.56f)).coerceAtLeast(w * 0.14f), midY, 320L, allowEdgeSwipe = false)
            }
            else -> false
        }
    }

    fun swipeScreen(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 320L,
        allowEdgeSwipe: Boolean = false,
        onResult: ((Boolean) -> Unit)? = null,
    ): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val w = screenW.toFloat()
        val h = screenH.toFloat()
        val minY = if (allowEdgeSwipe) 8f else h * 0.24f
        val maxY = if (allowEdgeSwipe) (h - 8f) else h * 0.78f
        val minX = if (allowEdgeSwipe) 8f else w * 0.08f
        val maxX = if (allowEdgeSwipe) (w - 8f) else w * 0.92f
        val sx1 = resolveAxisCoord(x1, w).coerceIn(minX, maxX)
        val sy1 = resolveAxisCoord(y1, h).coerceIn(minY, maxY)
        var sx2 = resolveAxisCoord(x2, w).coerceIn(minX, maxX)
        var sy2 = resolveAxisCoord(y2, h).coerceIn(minY, maxY)

        // Guard against degenerate zero-distance swipes that Android silently cancels
        if (kotlin.math.hypot(sx2 - sx1, sy2 - sy1) < 40f) {
            sy2 = if (sy1 > (minY + maxY) * 0.5f) (sy1 - h * 0.28f).coerceAtLeast(minY)
            else (sy1 + h * 0.28f).coerceAtMost(maxY)
            sx2 = sx1
        }

        val dur = durationMs.coerceIn(90L, 2500L)
        AgentEventBus.releaseOverlayFocus()
        AgentEventBus.movePointer(sx1, sy1, "Swiping", click = false, dragging = true)
        AgentEventBus.movePointer(sx2, sy2, "Swiping", click = false, dragging = true)
        val path = Path().apply {
            moveTo(sx1, sy1)
            lineTo(sx2, sy2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchWithPassThrough(gesture, dur, onResult)
    }

    fun scrollDirection(direction: String, amount: Float = 0.65f): Boolean {
        val (screenW, screenH) = getRealScreenSize()
        val w = screenW.toFloat()
        val h = screenH.toFloat()
        val amt = amount.coerceIn(0.25f, 0.88f)
        val cx = w * 0.5f
        // Strictly inside [0.24h .. 0.78h] so Android NEVER opens notification shade or quick settings!
        val safeTop = h * 0.26f
        val safeBottom = h * 0.76f
        val midY = (safeTop + safeBottom) * 0.5f
        val halfSpan = ((safeBottom - safeTop) * 0.5f) * amt
        val startDownY = (midY + halfSpan).coerceIn(safeTop, safeBottom)
        val endDownY = (midY - halfSpan).coerceIn(safeTop, safeBottom)

        return when (direction.uppercase()) {
            // Scroll DOWN (reveal lower content): finger drags UP inside safe inner band
            "DOWN" -> {
                AgentEventBus.emitScrollWave(0f, -1f, "Scrolling Down")
                swipeScreen(cx, startDownY, cx, endDownY, durationMs = 360L, allowEdgeSwipe = false)
            }
            // Scroll UP (reveal upper content): finger drags DOWN strictly BELOW status/shade zone
            "UP" -> {
                AgentEventBus.emitScrollWave(0f, 1f, "Scrolling Up")
                swipeScreen(cx, endDownY, cx, startDownY, durationMs = 360L, allowEdgeSwipe = false)
            }
            "LEFT" -> {
                AgentEventBus.emitScrollWave(1f, 0f, "Scrolling Left")
                swipeScreen(w * 0.22f, midY, (w * (0.22f + amt * 0.56f)).coerceAtMost(w * 0.86f), midY, 320L, allowEdgeSwipe = false)
            }
            "RIGHT" -> {
                AgentEventBus.emitScrollWave(-1f, 0f, "Scrolling Right")
                swipeScreen(w * 0.78f, midY, (w * (0.78f - amt * 0.56f)).coerceAtLeast(w * 0.14f), midY, 320L, allowEdgeSwipe = false)
            }
            else -> false
        }
    }

    fun dragAndDrop(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        holdMs: Long = 250L,
        durationMs: Long = 550L,
    ): Boolean {
        val holdD = holdMs.coerceIn(50L, 1200L)
        val dragD = durationMs.coerceIn(150L, 3000L)
        AgentEventBus.movePointer(x1, y1, "Dragging", click = true, dragging = true)
        AgentEventBus.movePointer(x2, y2, "Dropping", click = false, dragging = true)
        val pHold = Path().apply { moveTo(x1, y1) }
        val pDrag = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hold = GestureDescription.StrokeDescription(pHold, 0L, holdD, true)
            hold.continueStroke(pDrag, holdD, dragD, false)
        } else {
            GestureDescription.StrokeDescription(pDrag, 0L, dragD)
        }
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchWithPassThrough(gesture, holdD + dragD)
    }

    fun typeText(
        text: String,
        clearFirst: Boolean = false,
        targetQuery: String = "",
        submit: Boolean = false,
    ): Pair<Boolean, String> = runCatching {
        // CRITICAL: Guarantee Omni's own overlay drops focus before touching target app input!
        AgentEventBus.releaseOverlayFocus()
        val root = getTargetAppRoot() ?: return false to "No active target app window found."
        val target = resolveEditableTarget(root, targetQuery) ?: return false to "No editable text field found in active app."
        val targetPkg = runCatching { target.packageName?.toString().orEmpty() }.getOrDefault("")
        if (targetPkg == packageName) {
            return false to "Refused to type into Aurora's own overlay. Open the target app and retry."
        }

        runCatching { target.refresh() }
        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        val (screenW, screenH) = getRealScreenSize()
        val safe = ElementPrecision.clampSafeCenter(bounds.left, bounds.top, bounds.right, bounds.bottom, screenW, screenH)
        if (safe != null) {
            // Physically tap the exact text-box center so Compose/WebView/chat apps ALWAYS focus the cursor!
            AgentEventBus.movePointer(safe.x, safe.y, "Tap text box", click = true)
            tapScreen(safe.x, safe.y, holdMs = 55L)
            Thread.sleep(140L)
        }
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        if (clearFirst) {
            val clearArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
            }
            target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var typedOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        // Fallback for custom WebView/Compose editors that reject ACTION_SET_TEXT: paste via clipboard
        if (!typedOk) {
            typedOk = pasteViaClipboardFallback(target, text)
        }
        if (!typedOk) return false to "Could not type text into target app field."

        if (submit) {
            val sent = pressEnterInternal(target)
            if (sent.first) {
                return true to "Typed text into $targetPkg and submitted (${sent.second})."
            }
            return true to "Typed text into $targetPkg, but no Send/Enter control was triggered automatically."
        }
        true to "Typed ${text.length} characters into $targetPkg."
    }.getOrElse { false to "Type error: ${it.message}" }

    private fun pasteViaClipboardFallback(target: AccessibilityNodeInfo, text: String): Boolean = runCatching {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val previous = cm.primaryClip
        cm.setPrimaryClip(ClipData.newPlainText("omni_input", text))
        val pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (previous != null) {
            mainHandler.postDelayed({ runCatching { cm.setPrimaryClip(previous) } }, 450L)
        }
        pasted
    }.getOrDefault(false)

    fun clearText(targetQuery: String = ""): Boolean = runCatching {
        AgentEventBus.releaseOverlayFocus()
        val root = getTargetAppRoot() ?: return false
        val target = resolveEditableTarget(root, targetQuery) ?: return false
        val clearArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
        target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
    }.getOrDefault(false)

    fun pressEnter(): Pair<Boolean, String> = runCatching {
        AgentEventBus.releaseOverlayFocus()
        val root = getTargetAppRoot() ?: return false to "No active target app window."
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf {
            it.packageName?.toString() != packageName
        } ?: findFirstEditable(root)
        pressEnterInternal(focused)
    }.getOrElse { false to "Enter failed: ${it.message}" }

    private fun pressEnterInternal(focusedNode: AccessibilityNodeInfo?): Pair<Boolean, String> {
        val (screenW, screenH) = getRealScreenSize()
        // 1. Native Android 11+ Accessibility IME Enter action
        if (focusedNode != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            focusedNode.packageName?.toString() != packageName
        ) {
            val imeOk = runCatching {
                focusedNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }.getOrDefault(false)
            if (imeOk) {
                val b = Rect().also { focusedNode.getBoundsInScreen(it) }
                val safe = ElementPrecision.clampSafeCenter(b.left, b.top, b.right, b.bottom, screenW, screenH)
                if (safe != null) {
                    AgentEventBus.movePointer(safe.x, safe.y, "Pressing Enter", click = true)
                }
                return true to "IME Enter"
            }
        }

        // 2. Semantic fallback: tap Send / Submit / Search / Go / Enter button in target app
        val sendCandidates = listOf("send", "submit", "ask", "post", "reply", "search", "go", "enter", "done")
        for (keyword in sendCandidates) {
            val hit = findNodes(keyword, limit = 6).firstOrNull { node ->
                val b = Rect().also { node.getBoundsInScreen(it) }
                b.width() > 8 && b.height() > 8 && (node.isClickable || node.parent?.isClickable == true)
            }
            if (hit != null) {
                val b = Rect().also { hit.getBoundsInScreen(it) }
                val safe = ElementPrecision.clampSafeCenter(b.left, b.top, b.right, b.bottom, screenW, screenH)
                if (safe != null) {
                    AgentEventBus.movePointer(safe.x, safe.y, "Pressing \"$keyword\"", click = true)
                    if (tryClickNodeOrParent(hit) || tapScreen(safe.x, safe.y, holdMs = 75L)) {
                        return true to "clicked '$keyword' button"
                    }
                }
            }
        }
        return false to "No IME Enter or Send button found."
    }

    /**
     * Fast dedicated scanner returning ALL editable text boxes in the active app UI
     * with short `@t1`, `@t2`, ... handles, labels/hints/text, exact centers, bounds,
     * focus state, password flag, and multiline/IME flags.
     */
    fun listAllTextBoxesSummary(): String = runCatching {
        val root = getTargetAppRoot() ?: return "No active target app window found."
        val (screenW, screenH) = getRealScreenSize()
        textBoxRegistry.clear()
        val found = mutableListOf<AccessibilityNodeInfo>()
        collectEditableNodes(root, found, depth = 0)
        if (found.isEmpty()) {
            return "No editable text boxes found in the current window (${root.packageName})."
        }
        val lines = mutableListOf<String>()
        lines += "Found ${found.size} text box(es) in ${root.packageName}:"
        found.take(35).forEachIndexed { idx, node ->
            val handle = "@t${idx + 1}"
            val bounds = Rect().also { node.getBoundsInScreen(it) }
            val safe = ElementPrecision.clampSafeCenter(bounds.left, bounds.top, bounds.right, bounds.bottom, screenW, screenH)
            val label = buildTextBoxLabel(node)
            textBoxRegistry[handle] = IndexedElement(
                handle = handle,
                label = label,
                bounds = Rect(bounds),
                clickable = node.isClickable,
                editable = true,
                scrollable = node.isScrollable,
                viewId = node.viewIdResourceName.orEmpty(),
                packageName = root.packageName?.toString().orEmpty(),
            )
            val flags = buildList {
                if (node.isFocused || node.isAccessibilityFocused) add("FOCUSED")
                if (node.isPassword) add("PASSWORD")
                if (node.isMultiLine) add("MULTILINE")
                if (node.isClickable) add("CLICK")
            }.joinToString(",")
            val flagStr = if (flags.isNotEmpty()) " [$flags]" else ""
            val currentTxt = node.text?.toString().orEmpty().take(48)
            val txtInfo = if (currentTxt.isNotEmpty() && !node.isPassword) " text=\"$currentTxt\"" else ""
            lines += "$handle \"$label\"$txtInfo center=(${safe?.x?.toInt() ?: bounds.centerX()},${safe?.y?.toInt() ?: bounds.centerY()}) bounds=[${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}]$flagStr"
        }
        lines += "Use tap_text_box {target:\"@t1\"} to focus/click, or type_text {targetQuery:\"@t1\", text:\"...\", submit:true} directly!"
        lines.joinToString("\n")
    }.getOrElse { "Text box scan failed: ${it.message}" }

    /** Focuses AND physically taps the exact center of a text box (`@tN` handle or query) for rock-solid cursor focus. */
    fun tapTextBox(handleOrQuery: String): Pair<Boolean, String> = runCatching {
        AgentEventBus.releaseOverlayFocus()
        val root = getTargetAppRoot() ?: return false to "No active target app window found."
        val (screenW, screenH) = getRealScreenSize()
        val q = handleOrQuery.trim()
        val target = resolveEditableTarget(root, q)
            ?: return false to "No matching text box found for '$handleOrQuery'. Run list_text_boxes first."
        runCatching { target.refresh() }
        val bounds = Rect().also { target.getBoundsInScreen(it) }
        val safe = ElementPrecision.clampSafeCenter(bounds.left, bounds.top, bounds.right, bounds.bottom, screenW, screenH)
        val label = buildTextBoxLabel(target)
        val focusOk = target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val clickOk = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val tapOk = if (safe != null) {
            AgentEventBus.movePointer(safe.x, safe.y, "Focus \"$label\"", click = true)
            tapScreen(safe.x, safe.y, holdMs = 55L)
        } else false
        if (focusOk || clickOk || tapOk) {
            true to "Focused & tapped text box \"$label\" at (${safe?.x?.toInt() ?: bounds.centerX()},${safe?.y?.toInt() ?: bounds.centerY()})."
        } else {
            false to "Could not focus text box \"$label\"."
        }
    }.getOrElse { false to "tapTextBox error: ${it.message}" }

    /**
     * Scans and returns all visible UI elements filtered by kind (`images`, `textboxes`, `texts`,
     * `buttons`, `links`, `switches`, `checkboxes`, `scrollables`, `all`) and screen zone,
     * assigning a deterministic `#uXXXXXXXX` UID to every element.
     */
    fun getElementsByKindSummary(kind: String = "all", zone: String = "all", maxResults: Int = 45): String = runCatching {
        val root = getTargetAppRoot() ?: return "No active target app window found."
        val (screenW, screenH) = getRealScreenSize()
        val pkg = root.packageName?.toString().orEmpty()
        val zoneRect = ColorScanner.parseRegion(zone, screenW, screenH)
        val kindLow = kind.trim().lowercase()

        val matches = mutableListOf<String>()
        fun matchesKind(node: AccessibilityNodeInfo): Boolean {
            val cls = node.className?.toString().orEmpty().lowercase()
            return when (kindLow) {
                "images", "image", "img" -> cls.contains("image") || cls.contains("video") || cls.contains("avatar")
                "textboxes", "textbox", "input", "inputs" -> isEditableInputNode(node)
                "texts", "text", "labels" -> !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()
                "buttons", "button", "btn", "links", "link" -> node.isClickable || cls.contains("button")
                "switches", "switch", "toggle" -> cls.contains("switch") || cls.contains("toggle")
                "checkboxes", "checkbox", "radio" -> cls.contains("check") || cls.contains("radio")
                "scrollables", "scroll", "list" -> node.isScrollable || cls.contains("recycler") || cls.contains("scroll") || cls.contains("seekbar")
                else -> node.isClickable || isEditableInputNode(node) || node.isScrollable || !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank() || cls.contains("image")
            }
        }

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 32 || matches.size >= maxResults) return
            if (node.packageName?.toString() == packageName) return
            if (node.isVisibleToUser && matchesKind(node)) {
                val b = Rect().also { node.getBoundsInScreen(it) }
                val safe = ElementPrecision.clampSafeCenter(b.left, b.top, b.right, b.bottom, screenW, screenH)
                if (safe != null && safe.x.toInt() in zoneRect.left..zoneRect.right && safe.y.toInt() in zoneRect.top..zoneRect.bottom) {
                    val cls = node.className?.toString().orEmpty()
                    val vid = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
                    val lbl = buildTextBoxLabel(node)
                    val uid = ElementUidGenerator.computeUid(pkg, cls, vid, lbl, b.left, b.top, b.right, b.bottom)
                    val idxEl = IndexedElement(
                        handle = uid,
                        label = lbl,
                        bounds = Rect(b),
                        clickable = node.isClickable,
                        editable = isEditableInputNode(node),
                        scrollable = node.isScrollable,
                        viewId = vid,
                        packageName = pkg,
                        uid = uid,
                    )
                    uidRegistry[uid.lowercase()] = idxEl
                    if (idxEl.editable) textBoxRegistry["@t${matches.size + 1}"] = idxEl
                    matches += "$uid [$lbl] (${safe.x.toInt()},${safe.y.toInt()}) ${cls.substringAfterLast('.')}${if (idxEl.editable) " INPUT" else if (idxEl.clickable) " TAP" else ""}"
                }
            }
            for (i in 0 until node.childCount) {
                walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
                if (matches.size >= maxResults) break
            }
        }
        walk(root, 0)
        if (matches.isEmpty()) "No '$kind' elements found in zone '$zone' ($pkg)."
        else "Found ${matches.size} '$kind' element(s) in zone '$zone' ($pkg):\n${matches.joinToString("\n")}\nUse click_by_uid {uid:\"#u...\", action:\"tap|double_tap|long_press|focus\"}!"
    }.getOrElse { "Element scan failed: ${it.message}" }

    /** Performs an exact action (`tap`, `double_tap`, `long_press`, `focus`) on an element by its `#uXXXXXXXX` UID. */
    fun clickByUid(uid: String, action: String = "tap"): Pair<Boolean, String> = runCatching {
        AgentEventBus.releaseOverlayFocus()
        val key = uid.trim().lowercase().let { if (it.startsWith("#u")) it else "#u$it" }
        val el = uidRegistry[key]
            ?: elementRegistry[uid.trim().lowercase()]
            ?: textBoxRegistry[uid.trim().lowercase()]
            ?: return false to "UID '$uid' not found in current cache. Call get_screen_state or get_elements_by_kind first."
        val (screenW, screenH) = getRealScreenSize()
        val safe = ElementPrecision.clampSafeCenter(el.bounds.left, el.bounds.top, el.bounds.right, el.bounds.bottom, screenW, screenH)
            ?: return false to "UID '$uid' is outside safe screen bounds."
        val ok = when (action.trim().lowercase()) {
            "double_tap", "double" -> doubleTapScreen(safe.x, safe.y)
            "long_press", "hold" -> longPressScreen(safe.x, safe.y, 650L)
            "focus" -> {
                val root = getTargetAppRoot()
                val live = root?.let { findNodeAtCenter(it, safe.x.toInt(), safe.y.toInt()) }
                val f = live?.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ?: false
                AgentEventBus.movePointer(safe.x, safe.y, "Focus ${el.label}", click = true)
                tapScreen(safe.x, safe.y, 55L) || f
            }
            else -> {
                AgentEventBus.movePointer(safe.x, safe.y, "Tap ${el.label}", click = true)
                tapScreen(safe.x, safe.y, 60L)
            }
        }
        if (ok) true to "Executed '$action' on $uid [${el.label}] at (${safe.x.toInt()},${safe.y.toInt()})."
        else false to "Failed '$action' on $uid."
    }.getOrElse { false to "clickByUid error: ${it.message}" }

    private fun isEditableInputNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val cls = node.className?.toString().orEmpty().lowercase()
        if (cls.contains("edittext") || cls.contains("textinput") || cls.contains("autocomplete") || cls.contains("searchbox")) {
            return true
        }
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    private fun buildTextBoxLabel(node: AccessibilityNodeInfo): String {
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString().orEmpty() else ""
        return hint.ifBlank {
            node.contentDescription?.toString().orEmpty()
        }.ifBlank {
            node.text?.toString().orEmpty()
        }.ifBlank {
            node.viewIdResourceName?.substringAfterLast('/').orEmpty()
        }.ifBlank { "Input Field" }.replace(Regex("\\s+"), " ").trim().take(48)
    }

    private fun collectEditableNodes(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (node == null || depth > 28 || out.size >= 40) return
        if (node.packageName?.toString() == packageName) return
        if (node.isVisibleToUser && isEditableInputNode(node)) {
            val b = Rect().also { node.getBoundsInScreen(it) }
            if (b.width() > 24 && b.height() > 18) {
                out += node
            }
        }
        for (i in 0 until node.childCount) {
            collectEditableNodes(runCatching { node.getChild(i) }.getOrNull(), out, depth + 1)
        }
    }

    private fun resolveEditableTarget(root: AccessibilityNodeInfo, targetQuery: String): AccessibilityNodeInfo? {
        val q = targetQuery.trim()
        // 0. Direct #uXXXXXXXX UID lookup (most exact!)
        if (q.startsWith("#u", ignoreCase = true)) {
            val el = uidRegistry[q.lowercase()]
            if (el != null) {
                findBestLiveMatchForHandle(root, el)?.takeIf { isEditableInputNode(it) && it.packageName?.toString() != packageName }
                    ?.let { return it }
                findNodeAtCenter(root, el.bounds.centerX(), el.bounds.centerY())?.takeIf {
                    isEditableInputNode(it) && it.packageName?.toString() != packageName
                }?.let { return it }
            }
        }
        // 1. Direct @tN text box handle lookup (fastest & most exact!)
        if (q.startsWith("@t", ignoreCase = true)) {
            val el = textBoxRegistry[q.lowercase()] ?: textBoxRegistry[q]
            if (el != null) {
                findBestLiveMatchForHandle(root, el)?.takeIf { isEditableInputNode(it) && it.packageName?.toString() != packageName }
                    ?.let { return it }
                findNodeAtCenter(root, el.bounds.centerX(), el.bounds.centerY())?.takeIf {
                    isEditableInputNode(it) && it.packageName?.toString() != packageName
                }?.let { return it }
            }
        }
        // 2. Direct @eN element handle lookup
        if (q.startsWith("@e", ignoreCase = true)) {
            val el = elementRegistry[q.lowercase()] ?: elementRegistry[q]
            if (el != null) {
                findBestLiveMatchForHandle(root, el)?.takeIf { isEditableInputNode(it) && it.packageName?.toString() != packageName }
                    ?.let { return it }
                findNodeAtCenter(root, el.bounds.centerX(), el.bounds.centerY())?.takeIf {
                    isEditableInputNode(it) && it.packageName?.toString() != packageName
                }?.let { return it }
            }
        }
        // 3. Fuzzy match across all editable fields in the tree (checks hint, contentDesc, viewId, text!)
        if (q.isNotBlank()) {
            val qLow = q.lowercase()
            val editables = mutableListOf<AccessibilityNodeInfo>()
            collectEditableNodes(root, editables, 0)
            editables.firstOrNull { n ->
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.hintText?.toString().orEmpty().lowercase() else ""
                val lbl = buildTextBoxLabel(n).lowercase()
                lbl.contains(qLow) || hint.contains(qLow) || n.viewIdResourceName.orEmpty().lowercase().contains(qLow)
            }?.let { return it }
            findNodes(q, 8).firstOrNull { isEditableInputNode(it) }?.let { return it }
        }
        return root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf {
            isEditableInputNode(it) && it.packageName?.toString() != packageName
        } ?: findFirstEditable(root)
    }

    fun pressKey(key: String): Boolean = when (key.uppercase()) {
        "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
        "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
        "RECENTS" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        "NOTIFICATIONS" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        "QUICK_SETTINGS" -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        "POWER_DIALOG" -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
        "LOCK_SCREEN" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else false
        "SCREENSHOT" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else false
        "ENTER", "SEND", "SUBMIT" -> pressEnter().first
        else -> false
    }

    fun openApp(packageOrName: String): Boolean {
        val raw = packageOrName.trim()
        if (raw.isEmpty()) return false
        val direct = runCatching { packageManager.getLaunchIntentForPackage(raw) }.getOrNull()
        val launch = direct ?: findAppLaunchIntentByName(raw) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            startActivity(launch)
            true
        }.getOrDefault(false)
    }

    private fun findAppLaunchIntentByName(nameQuery: String): Intent? = runCatching {
        val q = nameQuery.lowercase()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(packageManager).toString().equals(nameQuery, ignoreCase = true)
        } ?: apps.firstOrNull {
            it.loadLabel(packageManager).toString().lowercase().contains(q)
        } ?: apps.firstOrNull {
            it.activityInfo.packageName.lowercase().contains(q)
        }
        match?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) }
    }.getOrNull()

    fun listInstalledApps(filter: String = ""): String = runCatching {
        val q = filter.trim().lowercase()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(intent, 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
            .sortedBy { it.first.lowercase() }
            .take(40)
            .joinToString("\n") { "${it.first} -> ${it.second}" }
            .ifBlank { "No matching installed apps found." }
    }.getOrDefault("Unable to list apps.")

    suspend fun takeScreenshotClean(): Bitmap? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = runCatching {
                            val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            val copy = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            screenshot.hardwareBuffer.close()
                            copy
                        }.getOrNull()
                        if (cont.isActive) cont.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.packageName?.toString() == packageName) return null
        if (node.isEditable && runCatching { node.isVisibleToUser }.getOrDefault(true)) return node
        val count = runCatching { node.childCount }.getOrDefault(0)
        for (i in 0 until count) {
            findFirstEditable(runCatching { node.getChild(i) }.getOrNull())?.let { return it }
        }
        return null
    }

    private fun extractVisibleUrl(root: AccessibilityNodeInfo?, pkg: String): String? {
        if (root == null) return null
        val urlBarIds = listOf(
            "com.android.chrome:id/url_bar",
            "com.brave.browser:id/url_bar",
            "com.microsoft.emmx:id/url_bar",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.duckduckgo.mobile.android:id/omnibarTextInput",
            "com.opera.browser:id/url_field",
        )
        for (id in urlBarIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val txt = nodes?.firstOrNull()?.text?.toString()?.trim()
            if (!txt.isNullOrBlank()) {
                return if (txt.startsWith("http")) txt else "https://$txt"
            }
        }
        if (pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("firefox") || pkg.contains("edge")) {
            return scanForUrl(root)
        }
        return null
    }

    private fun scanForUrl(node: AccessibilityNodeInfo?, depth: Int = 0): String? {
        if (node == null || depth > 8) return null
        val txt = runCatching { node.text?.toString()?.trim() }.getOrNull().orEmpty()
        if (urlLikeRegex.containsMatchIn(txt)) {
            val m = urlLikeRegex.find(txt)?.value ?: return null
            return if (m.startsWith("http")) m else "https://$m"
        }
        val count = runCatching { node.childCount }.getOrDefault(0)
        for (i in 0 until count) {
            scanForUrl(runCatching { node.getChild(i) }.getOrNull(), depth + 1)?.let { return it }
        }
        return null
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        private val urlLikeRegex = Regex("""(https?://)?[a-zA-Z0-9-]+(\.[a-zA-Z0-9-]+)+(/\S*)?""")
    }
}
