package id.volvasight.jarvis.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Aplikasi yang TIDAK PERNAH boleh disentuh tangan Jarvis. Dicocokkan sebagai
 * substring package, tidak bisa dimatikan model maupun settings.
 */
val HARD_BLOCKED_SUBSTRINGS = listOf(
    // banking Indonesia
    "bca", "bri", "mandiri", "bni", "btn", "cimb", "danamon", "permata", "ocbc",
    "bsi", "jenius", "blu", "seabank", "bankjago", "allo", "linebank",
    // e-wallet / pembayaran
    "dana", "ovo", "gopay", "gojek", "shopeepay", "shopee", "linkaja", "doku",
    // authenticator / password manager
    "authenticator", "bitwarden", "onepassword", "1password", "lastpass",
    "keepass", "authy", "ente.auth",
    // rumah sendiri
    "id.volvasight.musetalk", "id.volvasight.jarvis",
)

fun isHardBlocked(pkg: String): Boolean {
    val p = pkg.lowercase()
    return HARD_BLOCKED_SUBSTRINGS.any { it in p }
}

/** Kata pada tombol yang wajib kartu izin tiap kali ditekan. */
val RISKY_WORDS = listOf(
    "kirim", "send", "bayar", "pay", "hapus", "delete", "transfer",
    "beli", "checkout", "pesan sekarang", "order", "tarik", "top up", "topup",
)

fun isRiskyText(text: String): Boolean {
    val t = text.lowercase()
    return RISKY_WORDS.any { it in t }
}

data class ScreenNode(
    val index: Int,
    val text: String,
    val desc: String,
    val className: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val password: Boolean,
    val node: AccessibilityNodeInfo,
)

/**
 * Tangan Jarvis. Instance dipegang service; UI/otak mengakses lewat [instance].
 * Semua aksi melewati rem di BrainClient (hard-block, izin aplikasi, kartu risiko).
 */
class JarvisAccessibilityService : AccessibilityService() {

    @Volatile var lastNodes: List<ScreenNode> = emptyList()
        private set

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun foregroundPackage(): String =
        rootInActiveWindow?.packageName?.toString().orEmpty()

    /** Serialisasi layar ringkas bernomor untuk model. */
    fun observe(): String {
        val root = rootInActiveWindow
            ?: return "Layar tidak terbaca (mungkin terkunci atau aplikasi melindungi layarnya)."
        val pkg = root.packageName?.toString().orEmpty()
        if (isHardBlocked(pkg)) {
            lastNodes = emptyList()
            return "Aplikasi $pkg TERLARANG untuk Jarvis (banking/e-wallet/authenticator/rumah sendiri). " +
                "Jangan coba membacanya. Minta Kyra melakukannya sendiri."
        }
        val collected = mutableListOf<ScreenNode>()
        collect(root, collected, depth = 0)
        lastNodes = collected
        val sb = StringBuilder()
        sb.append("Aplikasi: $pkg\nElemen layar (nomor untuk phone_act):\n")
        for (n in collected) {
            val label = n.text.ifBlank { n.desc }
            val flags = buildList {
                if (n.clickable) add("tap")
                if (n.editable) add("ketik")
                if (n.scrollable) add("scroll")
                if (n.password) add("PASSWORD-TERLARANG")
            }.joinToString(",")
            sb.append("[${n.index}] \"$label\" ${n.className.substringAfterLast('.')}")
            if (flags.isNotEmpty()) sb.append(" ($flags)")
            sb.append(" @${n.bounds.centerX()},${n.bounds.centerY()}\n")
        }
        if (collected.isEmpty()) sb.append("(tidak ada elemen terbaca)\n")
        return sb.toString()
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<ScreenNode>, depth: Int) {
        if (out.size >= MAX_NODES || depth > 24) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val interesting = text.isNotEmpty() || desc.isNotEmpty() ||
            node.isClickable || node.isEditable || node.isScrollable
        if (interesting && node.isVisibleToUser) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 0 && bounds.height() > 0) {
                out.add(
                    ScreenNode(
                        index = out.size,
                        text = text.take(120),
                        desc = desc.take(120),
                        className = node.className?.toString().orEmpty(),
                        bounds = bounds,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        password = node.isPassword,
                        node = node,
                    ),
                )
            }
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collect(it, out, depth + 1) }
        }
    }

    fun nodeAt(index: Int): ScreenNode? = lastNodes.firstOrNull { it.index == index }

    /** Tap node: ACTION_CLICK bila bisa, kalau tidak gesture di tengah bounds. */
    fun tapNode(n: ScreenNode): Boolean {
        var cur: AccessibilityNodeInfo? = n.node
        repeat(4) {
            val c = cur
            if (c != null && c.isClickable &&
                c.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ) return true
            cur = c?.parent
        }
        return tapAt(n.bounds.centerX().toFloat(), n.bounds.centerY().toFloat())
    }

    fun longPressNode(n: ScreenNode): Boolean {
        if (n.node.isLongClickable &&
            n.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        ) return true
        return gesture(
            n.bounds.centerX().toFloat(), n.bounds.centerY().toFloat(),
            n.bounds.centerX().toFloat(), n.bounds.centerY().toFloat(), durationMs = 650,
        )
    }

    fun typeInto(n: ScreenNode, text: String): Boolean {
        if (n.password) return false
        n.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return n.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun tapAt(x: Float, y: Float): Boolean = gesture(x, y, x, y, durationMs = 80)

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean =
        gesture(x1, y1, x2, y2, durationMs = 350)

    fun scrollNode(n: ScreenNode, forward: Boolean): Boolean {
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        var cur: AccessibilityNodeInfo? = n.node
        repeat(4) {
            val c = cur
            if (c != null && c.isScrollable && c.performAction(action)) return true
            cur = c?.parent
        }
        val cx = n.bounds.centerX().toFloat()
        val top = n.bounds.top.toFloat() + n.bounds.height() * 0.25f
        val bottom = n.bounds.top.toFloat() + n.bounds.height() * 0.75f
        return if (forward) swipe(cx, bottom, cx, top) else swipe(cx, top, cx, bottom)
    }

    private fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            if (x1 != x2 || y1 != y2) lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun global(action: String): Boolean {
        val globalAction = when (action) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return false
        }
        return performGlobalAction(globalAction)
    }

    /** Buka aplikasi dari package name. */
    fun openApp(pkg: String): Boolean {
        if (isHardBlocked(pkg)) return false
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    /** Daftar aplikasi terinstall yang bisa dibuka, untuk dicari model. */
    fun installedApps(query: String): String {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { !isHardBlocked(it.first) }
            .filter {
                query.isBlank() || it.second.contains(query, ignoreCase = true) ||
                    it.first.contains(query, ignoreCase = true)
            }
            .sortedBy { it.second.lowercase() }
            .take(60)
        if (apps.isEmpty()) return "Tidak ada aplikasi cocok \"$query\"."
        return apps.joinToString("\n") { "${it.second} = ${it.first}" }
    }

    companion object {
        const val MAX_NODES = 80
        @Volatile var instance: JarvisAccessibilityService? = null
            private set
        val running: Boolean get() = instance != null
    }
}

/** Definisi function tool tangan untuk model. */
object PhoneTools {
    fun definitions(): List<JSONObject> = listOf(
        function(
            "phone_observe",
            "Lihat layar HP Kyra sekarang: aplikasi aktif + elemen bernomor. Panggil sebelum phone_act dan sesudah tiap aksi penting.",
            JSONObject().put("type", "object").put("properties", JSONObject()),
        ),
        function(
            "phone_act",
            "Lakukan SATU aksi di HP Kyra lalu observasi lagi. action: tap|long_press|type|scroll|swipe|back|home|recents|open_app|list_apps. " +
                "tap/long_press/type/scroll memakai index dari phone_observe. type memakai text. scroll memakai direction up|down. " +
                "open_app memakai package. list_apps memakai query. Maks 15 langkah per tugas. " +
                "Aplikasi banking/e-wallet/authenticator terlarang. Tombol kirim/bayar/hapus akan minta izin Kyra otomatis.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", str("tap|long_press|type|scroll|swipe|back|home|recents|open_app|list_apps"))
                        .put("index", JSONObject().put("type", "integer").put("description", "nomor elemen dari phone_observe"))
                        .put("text", str("teks untuk action=type"))
                        .put("direction", str("up|down untuk scroll/swipe"))
                        .put("package", str("package name untuk open_app"))
                        .put("query", str("kata kunci untuk list_apps")),
                )
                .put("required", JSONArray().put("action")),
        ),
    )

    private fun str(desc: String): JSONObject =
        JSONObject().put("type", "string").put("description", desc)

    private fun function(name: String, desc: String, params: JSONObject): JSONObject =
        JSONObject().put("type", "function").put(
            "function",
            JSONObject().put("name", name).put("description", desc).put("parameters", params),
        )
}
