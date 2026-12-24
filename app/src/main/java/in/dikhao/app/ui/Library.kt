package `in`.dikhao.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.Page
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.Shelf
import `in`.dikhao.app.core.inLanguage
import `in`.dikhao.app.core.onShelf

@Composable
internal fun Home() {
    val context = LocalContext.current
    val clock = remember { context.packageManager.getLaunchIntentForPackage(ClockTimer.APP) != null }
    var shelf by rememberSaveable { mutableStateOf(Shelf.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val saved = Dikhao.lessons.toList()
    val visible = remember(saved, shelf, query, Dikhao.stars) { saved.onShelf(shelf, query, Dikhao.stars) }
    fun reset() {
        query = ""
        searching = false
        shelf = Shelf.All
    }
    BackHandler(searching || shelf != Shelf.All) { reset() }
    // After the last lesson is deleted there is nothing left to filter.
    LaunchedEffect(saved.isEmpty()) { if (saved.isEmpty()) reset() }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    saved.firstOrNull { it.id == deleting }?.let { DeleteLesson(it) { deleting = null } }
    val backdrop = rememberGraphicsLayer()
    var dockHeight by remember { mutableStateOf(72.dp) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                },
                state = list,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = dockHeight + 36.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Mark(32.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(t("दिखाओ", "Dikhao"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        val voice = Dikhao.speakAloud
                        RoundAction(if (voice) Symbol.Sound else Symbol.Mute,
                            if (voice) t("आवाज़ बंद करें", "Mute instructions") else t("आवाज़ चालू करें", "Unmute instructions")) {
                            Dikhao.setSpeech(!voice)
                        }
                        RoundAction(Symbol.Settings, t("भाषा, आवाज़ और सेटिंग", "Language, voice and settings")) { Dikhao.page = Page.Language }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("मेरे पाठ", "My lessons"), Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.headlineLarge)
                        if (saved.isNotEmpty()) {
                            Text("${visible.size}", style = MaterialTheme.typography.titleMedium, color = Quiet)
                            Spacer(Modifier.width(6.dp))
                            RoundAction(if (searching) Symbol.Close else Symbol.Search,
                                if (searching) t("खोज बंद करें", "Close search") else t("पाठ खोजें", "Search lessons")) {
                                searching = !searching
                                query = ""
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (searching) Search(query, t("ऐप या पाठ खोजें", "Search by app or lesson"), true) { query = it }
                    if (saved.isNotEmpty()) Shelves(shelf) { shelf = it }
                    if (Dikhao.unreadable > 0) Text(
                        t("${Dikhao.unreadable} पाठ नहीं खुले। उनकी फ़ाइलें अभी भी फ़ोन पर हैं।",
                            "Couldn’t open ${Dikhao.unreadable} saved lesson(s). Their files are still on this phone."),
                        Modifier.padding(vertical = 8.dp), color = Quiet, style = MaterialTheme.typography.bodyMedium)
                }
                if (saved.isEmpty()) item { FirstLesson() }
                else if (visible.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Body(if (query.isBlank() && shelf == Shelf.Starred) t("अपने पसंदीदा पाठ के आगे तारा दबाएँ।",
                            "Tap the star beside a lesson to save it here.") else t("कोई पाठ नहीं मिला।", "No matching lessons."), Quiet)
                        Second(t("सारे पाठ दिखाएँ", "Show all lessons")) { reset() }
                    }
                }
                itemsIndexed(visible, key = { _, lesson -> lesson.id }) { index, lesson ->
                    LessonRow(lesson, index, visible.size, Modifier.animateItem()) { deleting = lesson.id }
                }
                if (clock && shelf == Shelf.All && !searching) item {
                    Spacer(Modifier.height(18.dp))
                    Sample()
                }
            }
            if (!searching) Dock(backdrop, Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 12.dp)
                .onSizeChanged { dockHeight = with(density) { it.height.toDp() } })
        }
    }
}

@Composable
private fun Shelves(shelf: Shelf, select: (Shelf) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(bottom = 10.dp),
        Arrangement.spacedBy(5.dp)) {
        for ((value, title) in listOf(
            Shelf.All to t("सभी", "All"), Shelf.Starred to t("पसंदीदा", "Starred"),
            Shelf.Practising to t("अभ्यास", "Practising"), Shelf.Independent to t("खुद किया", "Done alone")
        )) {
            val on = value == shelf
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape)
                .selectable(on, role = Role.Tab) { select(value) }, contentAlignment = Alignment.Center) {
                Text(title, Modifier.background(if (on) Ink else Card, CircleShape).widthIn(min = 48.dp)
                    .padding(horizontal = 13.dp, vertical = 9.dp), color = if (on) Cream else Quiet,
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun Modifier.group(index: Int, count: Int, background: Color): Modifier {
    val top = if (index == 0) 20.dp else 0.dp
    val bottom = if (index == count - 1) 20.dp else 0.dp
    return fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(background)
}

@Composable
private fun LessonRow(lesson: Lesson, index: Int, count: Int, modifier: Modifier, delete: () -> Unit) {
    val starred = lesson.id in Dikhao.stars
    val goal = lesson.goal.inLanguage(Dikhao.language)
    Column(modifier.group(index, count, Card)) {
        if (index > 0) Box(Modifier.padding(start = 66.dp)) { Between() }
        Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(role = Role.Button) { Dikhao.page = Page.Ready(lesson) }
                .heightIn(min = 72.dp).padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(lesson.app, 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(goal, style = MaterialTheme.typography.titleMedium)
                    Text("${lesson.appName}  ·  ${stepsLabel(lesson)}", style = MaterialTheme.typography.bodyMedium, color = Quiet)
                    if (lesson.timesAlone > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Glyph(Symbol.Check, Teal, 15.dp)
                        Text(t("खुद किया", "Done alone"), color = Teal, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            val label = t("पसंदीदा पाठ, $goal", "Starred, $goal")
            Box(Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = label }
                .toggleable(starred, role = Role.Checkbox) { Dikhao.star(lesson.id, it) }, contentAlignment = Alignment.Center) {
                Glyph(Symbol.Star, if (starred) Teal else Quiet, 20.dp, starred)
            }
        }
        // On its own line and on the other side from the star, so that one is never pressed for the other.
        Row(Modifier.padding(start = 54.dp, bottom = 4.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = t("पाठ हटाएँ", "Delete lesson"), onClick = delete)
            .semantics { contentDescription = t("पाठ हटाएँ, $goal", "Delete lesson, $goal") }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(Symbol.Delete, Alert, 19.dp)
            Text(t("हटाएँ", "Delete"), color = Alert, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Asked once, wherever a lesson can be deleted. */
@Composable
internal fun DeleteLesson(lesson: Lesson, close: () -> Unit) =
    Sure(t("यह पाठ हटा दें?", "Delete this lesson?"), lesson.goal.inLanguage(Dikhao.language),
        t("इसे वापस नहीं लाया जा सकेगा। ${lesson.appName} में कुछ नहीं बदलेगा।", "This cannot be undone. Nothing changes in ${lesson.appName}."),
        t("हटाएँ", "Delete"), t("रहने दें", "Keep"), close) { close(); Dikhao.delete(lesson) }

internal fun stepsLabel(lesson: Lesson): String {
    val n = lesson.steps.size
    return t("$n कदम", if (n == 1) "1 step" else "$n steps")
}

@Composable
private fun FirstLesson() {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(Card, RoundedCornerShape(24.dp)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LessonArt(0, Modifier.widthIn(max = 200.dp).fillMaxWidth())
        Text(t("पहला पाठ बनाइए", "Teach your first task"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(t("नीचे नया काम चुनें। काम एक बार करके दिखाएँ और पाठ यहाँ सहेजें।",
            "Choose Show a task below. Demonstrate it once, then save the steps here for someone to practise."),
            style = MaterialTheme.typography.bodyLarge, color = Quiet, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Sample() {
    val sample = remember { ClockTimer.sample() }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Mint)
        .clickable(role = Role.Button) { Dikhao.page = Page.Ready(sample) }.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(Card, CircleShape), contentAlignment = Alignment.Center) { Glyph(Symbol.Timer, Teal) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(t("ऑफ़लाइन नमूना", "Offline sample"), color = Teal, style = MaterialTheme.typography.labelMedium)
            Text(sample.goal.inLanguage(Dikhao.language), style = MaterialTheme.typography.titleMedium)
        }
        Glyph(Symbol.Right, Teal, 18.dp)
    }
}

@Composable
private fun Dock(backdrop: GraphicsLayer, modifier: Modifier) {
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) Dikhao.open(it) }
    val glass = Brush.verticalGradient(listOf(Card.copy(alpha = .9f), Card.copy(alpha = .74f)))
    val shape = RoundedCornerShape(34.dp)
    Box(modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(10.dp, shape).clip(shape).border(1.dp, Line, shape)) {
        if (Build.VERSION.SDK_INT >= 31) {
            Spacer(Modifier.matchParentSize().blur(14.dp).drawBehind {
                translate((size.width - backdrop.size.width) / 2, size.height - backdrop.size.height + 12.dp.toPx()) {
                    drawLayer(backdrop)
                }
            })
        } else Spacer(Modifier.matchParentSize().background(Card))
        Row(Modifier.background(glass).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1.4f).clip(CircleShape).background(Ink).clickable(role = Role.Button) {
                Dikhao.page = if (Dikhao.connected) Page.ChooseApp else Page.Access(Page.ChooseApp)
            }.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Symbol.Teach, Cream)
                Text(t("नया काम", "Show a task"), color = Cream, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
            Row(Modifier.weight(1f).clip(CircleShape).clickable(role = Role.Button) {
                open.launch(arrayOf("application/json", "application/octet-stream", "text/*"))
            }.heightIn(min = 52.dp).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Symbol.Import)
                Text(t("पाठ खोलें", "Import"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Search(value: String, hint: String, focus: Boolean, change: (String) -> Unit) {
    val keyboard = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    Row(Modifier.padding(vertical = 6.dp).fillMaxWidth().background(Card, RoundedCornerShape(16.dp))
        .heightIn(min = 52.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(Symbol.Search, Quiet)
        BasicTextField(value, change, Modifier.weight(1f).focusRequester(requester).semantics { contentDescription = hint }
            .padding(horizontal = 10.dp, vertical = 12.dp), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink), cursorBrush = SolidColor(Teal),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard.clearFocus() }),
            decorationBox = { inner ->
                Box { if (value.isEmpty()) Body(hint, Quiet); inner() }
            })
        if (value.isNotEmpty()) RoundAction(Symbol.Close, t("हटाएँ", "Clear search")) { change("") }
    }
    LaunchedEffect(focus) { if (focus) requester.requestFocus() }
}

@Composable
internal fun ChooseApp() {
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        val first = listOf("whatsapp", "instagram", "contacts", "deskclock", "clock", "settings", "camera", "dialer", "messaging", "photos")
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }
            .filter { it.first != context.packageName && !Private.isBlocked(it.first) }
            .sortedWith(compareBy({ a -> first.indexOfFirst { it in a.first }.let { if (it < 0) 99 else it } }, { it.second.lowercase() }))
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = apps.filter { it.second.contains(query.trim(), ignoreCase = true) }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 620.dp).fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
            item {
                TopBar(t("ऐप चुनें", "Choose an app"), large = true)
                Spacer(Modifier.height(8.dp))
                Body(t("✓ दिखने पर काम करके दिखाएँ। पूरा होने पर ✓ दबाएँ।",
                    "Wait for ✓, show the task, then tap ✓ to finish."), Quiet)
                Text(t("काल्पनिक जानकारी इस्तेमाल करें। भेजने से पहले आप जाँच सकेंगे।",
                    "Use made-up details. You can review before sending."), Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = Quiet)
                Search(query, t("ऐप खोजें", "Search apps"), false) { query = it }
                Spacer(Modifier.height(10.dp))
            }
            itemsIndexed(shown, key = { _, app -> app.first }) { index, (app, name) ->
                Column(Modifier.group(index, shown.size, Card)) {
                    if (index > 0) Box(Modifier.padding(start = 66.dp)) { Between() }
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { Dikhao.teach(app) }.padding(13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        AppIcon(app, 40.dp)
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Glyph(Symbol.Right, Quiet, 16.dp)
                    }
                }
            }
            item {
                if (shown.isEmpty()) Body(t("ऐप नहीं मिला।", "No matching apps."))
                Text(t("बैंक और पैसे वाले ऐप यहाँ नहीं दिखते।", "Banking and payment apps are left out."),
                    Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Quiet)
            }
        }
    }
}
