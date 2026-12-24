package `in`.dikhao.app.phone

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.Role
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.Target
import `in`.dikhao.app.core.Vocabulary

/** Turns Android's view of an app into a simple [Screen], removing private text on the way. */
class ScreenReader(private val screenHeight: Int) {
    /** What was typed during this session. Kept in memory only, to hide it wherever it shows up again. */
    private val typed = LinkedHashSet<String>()
    /** The fixed words of the app being watched. Until they are loaded, everything in a personal app is hidden. */
    @Volatile var words: Vocabulary? = null
    var sawPassword = false; private set

    fun forget() { typed.clear(); box = null; words = null }

    fun read(root: AccessibilityNodeInfo): Screen {
        sawPassword = false
        val app = root.packageName?.toString().orEmpty()
        val nodes = Walk()
        nodes.visit(root, null)
        val title = nodes.texts.filter { it.second.bottom < screenHeight * 0.25 }.minByOrNull { it.second.top }?.first ?: ""
        return Screen(
            app, clean(title), nodes.controls.map { c -> clean(c.label).let { c.copy(label = it, forAi = if (c.role == Role.KEY) it else safe(it, app)) } },
            nodes.texts.map { clean(it.first) }.filter { it.isNotEmpty() && it != title }.distinct(), nodes.scrolls,
            safe(clean(title), app), nodes.texts.map { safe(clean(it.first), app) }.filter { it.isNotEmpty() && it != Vocabulary.HIDDEN }.distinct(),
        )
    }

    /** Which control an event came from. Prefers how it looked just before the tap, since a tap can rename a button. */
    fun target(event: AccessibilityEvent, before: Screen?): Target? {
        val node = event.source
        // The text of a typing event is what was typed, so it must never be used as a name.
        val typing = event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        val own = if (typing) null else (event.contentDescription ?: event.text.firstOrNull())?.toString()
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
        return Target(label, node?.let(::shortId).orEmpty(), if (node != null && isField(node)) Role.FIELD else Role.BUTTON, forAi = safe(label, event.packageName?.toString().orEmpty()))
    }

    /** In a personal app, number buttons are how a phone number or PIN is typed. Which ones were pressed must never be kept. */
    fun isSecretKey(target: Target, screen: Screen?) = target.role == Role.KEY && screen != null && screen.app !in NOT_PERSONAL

    /** The box that the number buttons fill. */
    fun numberBox(screen: Screen): Target {
        screen.controls.firstOrNull { it.role == Role.FIELD }?.let { box = Target.of(it, screen) }
        return box ?: Target(Recorder.SOME_NUMBER, "", Role.FIELD)
    }
    private var box: Target? = null

    private fun clean(text: String) = Private.clean(text, typed)

    private fun safe(text: String, app: String) = when {
        app in NOT_PERSONAL || text.isEmpty() || text == Target.NO_NAME -> text
        else -> words?.safe(text) ?: Vocabulary.HIDDEN
    }

    private inner class Walk {
        val controls = ArrayList<Control>()
        val texts = ArrayList<Pair<String, Rect>>()
        var scrolls = false

        fun visit(node: AccessibilityNodeInfo, inControl: Control?) {
            if (!node.isVisibleToUser) return
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (r.isEmpty) return
            if (node.isPassword) sawPassword = true
            val list = node.collectionInfo != null || LISTS.any { it in (node.className ?: "") }
            if (node.isScrollable && r.height() > screenHeight / 3) scrolls = true

            val field = isField(node)
            var here = inControl
            val tab = isTab(node)
            if (node.isEnabled && (node.isClickable || field || node.isCheckable || tab)) {
                // Some phones put the state into the name, such as "SelectedBoil eggs". Then it would not match the same button unselected.
                val name = label(node).let { if (node.isSelected || node.isChecked) STATE.replace(it, "") else it }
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
                            name.length <= 2 && name.all(Char::isDigit) || DIAL_KEY.matches(name) || "digit" in id || id.endsWith("setup_delete") -> Role.KEY
                            list || node.collectionItemInfo != null -> Role.ITEM
                            else -> Role.BUTTON
                        },
                        r.left, r.top, r.right, r.bottom, node.isSelected || node.isChecked, filled,
                        symbol = !field && !tab && name.length > 2 && !showsText(node, 0),
                    )
                    // A button inside a button with the same name is one button to a person.
                    if (inControl == null || inControl.label != here.label) controls += here
                }
            } else if (here == null) {
                (node.text ?: node.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let { texts += it to r }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, here) }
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
        val STATE = Regex("^(Selected|Checked|चुना गया|चयनित)[,.:]?\\s*(?=.)", RegexOption.IGNORE_CASE)
        /** Such as "5,JKL" on a dial pad. */
        val DIAL_KEY = Regex("[0-9*#](,[A-Z +]*)?")
        val LISTS = listOf("RecyclerView", "ListView", "GridView")
        /** Apps that show settings and controls, not people or messages. Every other app is treated as personal. */
        val NOT_PERSONAL = setOf(
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage", "com.coloros.alarmclock", "com.oneplus.deskclock",
            "com.android.settings", "com.google.android.calculator", "com.android.permissioncontroller", "com.google.android.permissioncontroller", "android",
        )
    }
}
