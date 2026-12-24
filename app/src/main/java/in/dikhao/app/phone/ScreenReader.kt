package `in`.dikhao.app.phone

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Role
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.Target

/** Turns Android's view of an app into a simple [Screen], removing private text on the way. */
class ScreenReader(private val screenHeight: Int) {
    /** What was typed during this session. Kept in memory only, to hide it wherever it shows up again. */
    private val typed = LinkedHashSet<String>()
    /** Names and messages seen in personal lists, hidden for the same reason. */
    private val rows = LinkedHashSet<String>()
    var sawPassword = false; private set

    fun forget() { typed.clear(); rows.clear() }

    fun read(root: AccessibilityNodeInfo): Screen {
        sawPassword = false
        val app = root.packageName?.toString().orEmpty()
        val nodes = Walk(app !in NOT_PERSONAL)
        nodes.visit(root, null, false)
        val title = nodes.texts.filter { it.second.bottom < screenHeight * 0.2 }.minByOrNull { it.second.top }?.first ?: ""
        return Screen(
            app, clean(title), nodes.controls.map { it.copy(label = clean(it.label)) },
            nodes.texts.map { clean(it.first) }.filter { it.isNotEmpty() && it != title }.distinct(), nodes.scrolls,
        )
    }

    /** Which control an event came from. Prefers how it looked just before the tap, since a tap can rename a button. */
    fun target(event: AccessibilityEvent, before: Screen?): Target? {
        val node = event.source
        val own = (event.contentDescription ?: event.text.firstOrNull())?.toString()
        if (node != null) {
            val r = Rect().also { node.getBoundsInScreen(it) }
            val id = shortId(node)
            val c = before?.controls?.let { all ->
                all.firstOrNull { it.left == r.left && it.top == r.top && it.right == r.right && it.bottom == r.bottom }
                    ?: all.singleOrNull { id.isNotEmpty() && it.id == id }
            }
            if (c != null) return Target.of(c, before)
        }
        val label = clean(own ?: node?.let(::label).orEmpty()).ifEmpty { Target.NO_NAME }
        before?.controls?.singleOrNull { it.label == label }?.let { return Target.of(it, before) }
        return Target(label, node?.let(::shortId).orEmpty(), if (node != null && isField(node)) Role.FIELD else Role.BUTTON)
    }

    private fun clean(text: String) = Private.clean(text, typed + rows)

    private inner class Walk(private val personal: Boolean) {
        val controls = ArrayList<Control>()
        val texts = ArrayList<Pair<String, Rect>>()
        var scrolls = false

        fun visit(node: AccessibilityNodeInfo, inControl: Control?, inPrivateList: Boolean) {
            if (!node.isVisibleToUser) return
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (r.isEmpty) return
            if (node.isPassword) sawPassword = true
            val list = node.collectionInfo != null || LISTS.any { it in (node.className ?: "") }
            // In Contacts, Messages and similar apps, a long list is usually people or messages.
            val hide = inPrivateList || (personal && list && r.height() > screenHeight / 2)
            if (node.isScrollable && r.height() > screenHeight / 3) scrolls = true

            if (hide) node.text?.toString()?.trim()?.takeIf { it.length in 3..60 }?.let { rows += it }
            val field = isField(node)
            var here = inControl
            val tab = isTab(node)
            if (node.isEnabled && (node.isClickable || field || node.isCheckable || tab)) {
                val name = if (hide && !field) LIST_ITEM else label(node)
                val filled = field && !node.isShowingHintText && !node.text.isNullOrEmpty()
                if (filled && !node.isPassword) node.text.toString().trim().let { if (it.length >= 2) typed += it }
                val id = shortId(node)
                if (name.isNotEmpty() || id.isNotEmpty()) {
                    here = Control(
                        name.ifEmpty { Target.NO_NAME }, id,
                        when {
                            field -> Role.FIELD
                            tab -> Role.TAB
                            node.isCheckable -> Role.SWITCH
                            name.length <= 2 && name.all(Char::isDigit) || "digit" in id || id.endsWith("setup_delete") -> Role.KEY
                            inPrivateList || list -> Role.ITEM
                            else -> Role.BUTTON
                        },
                        r.left, r.top, r.right, r.bottom, node.isSelected || node.isChecked, filled,
                        symbol = !field && !hide && !tab && name.length > 2 && !showsText(node, 0),
                    )
                    // A button inside a button with the same name is one button to a person.
                    if (inControl == null || inControl.label != here.label) controls += here
                }
            } else if (here == null && !hide) {
                (node.text ?: node.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let { texts += it to r }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, here, hide) }
        }
    }

    /** Some drop-down lists call themselves editable, but nobody can type in them. */
    private fun isField(node: AccessibilityNodeInfo) = node.isEditable && "Spinner" !in (node.className ?: "") && AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT in node.actionList

    private fun isTab(node: AccessibilityNodeInfo): Boolean {
        val id = shortId(node)
        if (id.startsWith("tab_") || "TabView" in (node.className ?: "")) return true
        if (id.startsWith("navigation_bar_item") || !(node.isClickable || node.isSelected)) return false
        // A row of choices. The open one is marked selected and is often no longer clickable.
        return node.collectionItemInfo != null && node.parent?.collectionInfo?.let { it.rowCount == 1 && it.columnCount in 2..7 } == true
    }

    private fun label(node: AccessibilityNodeInfo): String {
        if (isField(node)) {
            // Never use what was typed as a field's name.
            return (node.hintText ?: node.contentDescription ?: node.text.takeIf { node.isShowingHintText })?.toString().orEmpty()
        }
        fun first(n: AccessibilityNodeInfo, depth: Int): String? {
            (n.contentDescription ?: n.text)?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
            if (depth < 4) for (i in 0 until n.childCount) n.getChild(i)?.let { c -> first(c, depth + 1)?.let { return it } }
            return null
        }
        return first(node, 0).orEmpty()
    }

    private fun showsText(node: AccessibilityNodeInfo, depth: Int): Boolean =
        !node.text.isNullOrBlank() || depth < 4 && (0 until node.childCount).any { i -> node.getChild(i)?.let { showsText(it, depth + 1) } == true }

    private fun shortId(node: AccessibilityNodeInfo) = node.viewIdResourceName?.substringAfter('/').orEmpty()

    private companion object {
        const val LIST_ITEM = "[list item]"
        val LISTS = listOf("RecyclerView", "ListView", "GridView")
        /** Apps whose lists hold settings and controls, not people or messages. */
        val NOT_PERSONAL = setOf(
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage", "com.coloros.alarmclock", "com.oneplus.deskclock",
            "com.android.settings", "com.google.android.calculator", "com.android.permissioncontroller", "com.google.android.permissioncontroller", "android",
        )
    }
}
