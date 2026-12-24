package `in`.dikhao.app.phone

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Recorder
import `in`.dikhao.app.core.Role
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.Target
import `in`.dikhao.app.core.Vocabulary
import `in`.dikhao.app.core.Word
import `in`.dikhao.app.core.makersName
import `in`.dikhao.app.core.under

/** Turns Android's view of an app into a simple [Screen], removing private text on the way. */
class ScreenReader(private val screenHeight: () -> Int) {
    /** What was typed during this session. Kept in memory only, to hide it wherever it shows up again. */
    private val typed = LinkedHashSet<String>()
    /** The fixed words of the app being watched. Until they are loaded, everything in a personal app is hidden. */
    @Volatile var words: Vocabulary? = null
    var sawPassword = false; private set

    fun forget() { typed.clear(); box = null; words = null }

    /** [above] holds parts of the same app that float over [root], such as a tray of photos. */
    fun read(root: AccessibilityNodeInfo, above: List<AccessibilityNodeInfo> = emptyList()): Screen {
        sawPassword = false
        val app = root.packageName?.toString().orEmpty()
        val nodes = Walk()
        nodes.visit(root, null)
        val below = nodes.controls.toList()
        above.forEach { nodes.visit(it, null) }
        val whole = Rect().also { root.getBoundsInScreen(it) }
        // One that fills the whole screen is mostly see-through, so nothing can be said about what it covers.
        val over = above.map { a -> Rect().also { a.getBoundsInScreen(it) } }
            .filter { !it.isEmpty && it.width().toLong() * it.height() < whole.width().toLong() * whole.height() * 0.85 }
            .map { Control("", left = it.left, top = it.top, right = it.right, bottom = it.bottom) }
        val title = nodes.texts.filter { it.second.bottom < screenHeight() * 0.25 }.minByOrNull { it.second.top }?.first ?: ""
        val all = Screen(
            app, clean(title), nodes.controls.map { c ->
                if (Private.privateKey(app, c.role)) return@map c.copy(forAi = Vocabulary.HIDDEN)
                val sent = clean(c.label).let { if (c.role == Role.KEY) it else safe(it, app) }
                // It has no name that may be sent, but the app's makers may have said what it does.
                val made = if (sent == Vocabulary.HIDDEN || sent == Target.NO_NAME) makersName(c.id, c.role) else null
                c.copy(label = c.label.replace(SPACES, " ").trim().take(60), forAi = made ?: sent, symbol = c.symbol || made != null)
            },
            nodes.texts.map { clean(it.first) }.filter { it.isNotEmpty() && it != title }.distinct(), nodes.scrolls,
            safe(clean(title), app), nodes.texts.map { safe(clean(it.first), app) }.filter { it.isNotEmpty() && it != Vocabulary.HIDDEN }.distinct(),
            nodes.words, screenHeight(), nodes.timerEntry, nodes.timerReadings,
        )
        if (over.isEmpty()) return all
        // Only what belongs to the page itself can be covered, not what is in the list on top.
        val page = all.copy(controls = all.controls.take(below.size)).under(over)
        return page.copy(controls = page.controls + all.controls.drop(below.size))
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
            // While a menu slides open, one item can be where its neighbour was. What the press itself says is surer then.
            val named = own?.replace(SPACES, " ")?.trim()?.let { o -> before?.controls?.singleOrNull { it.label.equals(o, true) } }
            if (c != null) return Target.of(if (named != null && named.role == c.role && named.id == c.id) named else c, before)
        }
        val raw = own ?: node?.let(::label).orEmpty()
        val label = raw.replace(SPACES, " ").trim().take(60).ifEmpty { Target.NO_NAME }
        before?.controls?.singleOrNull { it.label == label }?.let { return Target.of(it, before) }
        return Target(label, node?.let(::shortId).orEmpty(), if (node != null && isField(node)) Role.FIELD else Role.BUTTON, forAi = safe(clean(raw).ifEmpty { Target.NO_NAME }, event.packageName?.toString().orEmpty()))
    }

    /** In a personal app, number buttons are how a phone number or PIN is typed. Which ones were pressed must never be kept. */
    fun isSecretKey(target: Target, screen: Screen?) = screen != null && Private.privateKey(screen.app, target.role)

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
        val words = ArrayList<Word>()
        /** Where in [controls] the texts inside a button belong. */
        private var owner = -1
        var scrolls = false
        var timerEntry: String? = null
        val timerReadings = ArrayList<Int>()

        fun visit(node: AccessibilityNodeInfo, inControl: Control?, inList: Boolean = false) {
            if (!node.isVisibleToUser) return
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (r.isEmpty) return
            if (node.isPassword) { sawPassword = true; return }
            if (node.packageName == ClockTimer.APP) when (shortId(node)) {
                "timer_setup_time" -> timerEntry = ClockTimer.entry(node.text?.toString().orEmpty())
                // Clock sorts active timers by expiry, so the new one can appear in any row.
                "timer_text" -> ClockTimer.remaining(node.text?.toString().orEmpty())?.let(timerReadings::add)
            }
            val list = node.collectionInfo != null || LISTS.any { it in (node.className ?: "") }
            if (node.isScrollable && r.height() > screenHeight() / 3) scrolls = true

            val field = isField(node)
            if (!inList && !list && !field) node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 }?.let { words += Word(it, r.top, r.bottom) }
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
                            name.length in 1..2 && name.all(Char::isDigit) || DIAL_KEY.matches(name) || "digit" in id || id.endsWith("setup_delete") -> Role.KEY
                            list || inList || node.collectionItemInfo != null -> Role.ITEM
                            else -> Role.BUTTON
                        },
                        r.left, r.top, r.right, r.bottom, node.isSelected || node.isChecked, filled,
                        symbol = !field && !tab && name.length > 2 && !showsText(node, 0),
                    )
                    // A button inside a button with the same name is one button to a person.
                    if (inControl == null || inControl.label != here.label) { controls += here; owner = controls.lastIndex }
                }
            } else if (here != null && here.id.isNotEmpty() && isStage(here) && isPicture(node, r) && node.childCount == 0) {
                // On a photo page the whole picture can be one button, and the small ones drawn on it are not marked as buttons.
                val name = label(node); val id = shortId(node)
                if (name.isNotEmpty() || id.isNotEmpty()) controls += Control(name.ifEmpty { Target.NO_NAME }, id, Role.BUTTON, r.left, r.top, r.right, r.bottom, node.isSelected, symbol = true)
            } else if (here == null) {
                (node.text ?: node.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let { texts += it to r }
            }
            val mine = owner
            if (here != null && mine >= 0 && !field) node.text?.toString()?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { said ->
                controls[mine].let { if (it.within.size < 12 && said !in it.within) controls[mine] = it.copy(within = it.within + said) }
            }
            for (i in 0 until node.childCount) { node.getChild(i)?.let { visit(it, here, inList || list) }; owner = mine }
        }
    }

    private fun isStage(c: Control) = c.bottom - c.top > screenHeight() * 0.45

    private fun isPicture(node: AccessibilityNodeInfo, r: Rect): Boolean {
        val most = screenHeight() * 0.12
        return r.height() in 1..most.toInt() && r.width() in 1..(most * 2).toInt() && (node.contentDescription != null || node.className?.let { "Image" in it || "Button" in it } == true)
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
        (node.contentDescription ?: node.text)?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        // Prefer words over the description of a picture: in a list of people, the name is the text and the photo comes first.
        fun first(n: AccessibilityNodeInfo, depth: Int, words: Boolean): String? {
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                (if (words) c.text else c.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
                if (depth < 4) first(c, depth + 1, words)?.let { return it }
            }
            return null
        }
        return (first(node, 0, words = true) ?: first(node, 0, words = false)).orEmpty()
    }

    private fun showsText(node: AccessibilityNodeInfo, depth: Int): Boolean =
        !node.text.isNullOrBlank() || depth < 4 && (0 until node.childCount).any { i -> node.getChild(i)?.let { showsText(it, depth + 1) } == true }

    private fun shortId(node: AccessibilityNodeInfo) = node.viewIdResourceName?.substringAfter('/').orEmpty()

    private companion object {
        val SPACES = Regex("\\s+")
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
