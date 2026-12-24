package `in`.dikhao.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.delay
import `in`.dikhao.app.Noticed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.phone.Voice
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.Page
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Role as CoreRole
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.key
import `in`.dikhao.app.core.makersName
import `in`.dikhao.app.core.Target
import `in`.dikhao.app.core.Screen
import `in`.dikhao.app.core.Control
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.inLanguage

@Composable
fun DikhaoApp() {
    val night = Dikhao.night ?: isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let {
            it.setBackgroundDrawable(ColorDrawable((if (night) Night else Day).cream.toArgb()))
            WindowCompat.getInsetsController(it, view).apply { isAppearanceLightStatusBars = !night; isAppearanceLightNavigationBars = !night }
        }
    }
    NewLook(Dikhao::chooseNight) { DikhaoTheme(night) { Pages() } }
}

/** How far along a page is, so that going on moves one way and going back moves the other. */
private fun depth(page: Page) = when (page) {
    Page.Welcome, Page.Language -> 0
    Page.Home -> 1
    is Page.Access, Page.ChooseApp, Page.Opening, is Page.Message -> 2
    is Page.WhatWasIt, is Page.Consent -> 3
    Page.Thinking -> 4
    is Page.Review, is Page.Problem -> 5
    is Page.Ready -> 6
    is Page.AskHelp -> 7
    is Page.Result -> 8
}

@Composable
private fun Pages() {
    BackHandler(Dikhao.page != Page.Home && Dikhao.page != Page.Welcome && (Dikhao.page != Page.Language || Dikhao.afterLanguage == Page.Home)) { Dikhao.cancel() }
    Surface(Modifier.fillMaxSize(), color = Cream) {
        AnimatedContent(Dikhao.page, contentKey = { it::class }, label = "page", transitionSpec = {
            val way = if (depth(targetState) >= depth(initialState)) 1 else -1
            (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { way * it / 9 } + fadeIn(tween(180, 35))) togetherWith
                (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -way * it / 14 } + fadeOut(tween(140)))
        }) { page ->
            when (page) {
                Page.Welcome -> Welcome()
                Page.Language -> Language()
                Page.Home -> Home()
                is Page.Access -> Access()
                Page.ChooseApp -> ChooseApp()
                is Page.WhatWasIt -> WhatWasIt(page)
                is Page.Consent -> Consent(page)
                Page.Thinking -> Thinking()
                Page.Opening -> Thinking(opening = true)
                is Page.Review -> Review(page)
                is Page.Problem -> Problem(page)
                is Page.Message -> Message(page)
                is Page.Ready -> Ready(page.lesson)
                is Page.AskHelp -> AskHelp(page)
                is Page.Result -> Result(page)
            }
        }
    }
}

/** One idea per screen: something to read, then the main action fixed at the bottom. */
@Composable
internal fun PageFrame(actions: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 500.dp || LocalDensity.current.fontScale > 1.35f
        val frame = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp)
        val scroll = rememberScrollState()
        Column(if (compact) frame.verticalScroll(scroll) else frame) {
            val body = if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)
            Column(body.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp), content = content)
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(10.dp), content = actions)
        }
    }

@Composable
internal fun Main(text: String, press: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Button(press, Modifier.fillMaxWidth().heightIn(min = 54.dp).gives(touch), shape = RoundedCornerShape(17.dp), interactionSource = touch) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
internal fun Second(text: String, press: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    OutlinedButton(press, Modifier.fillMaxWidth().heightIn(min = 52.dp).gives(touch), shape = RoundedCornerShape(17.dp), border = BorderStroke(1.dp, Line), interactionSource = touch,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Card, contentColor = Ink)) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** A switch that is off must not look broken. */
@Composable
private fun OnOff(on: Boolean) = Switch(on, null, colors = SwitchDefaults.colors(uncheckedThumbColor = Quiet, uncheckedTrackColor = Card, uncheckedBorderColor = Quiet))

/** Smaller choices, together in one card. */
@Composable
internal fun Choices(content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(17.dp), color = Card, border = BorderStroke(1.dp, Line), modifier = Modifier.fillMaxWidth()) { Column(content = content) }

@Composable
internal fun Choice(text: String, color: Color = Ink, press: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = press).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = color)
        Text("›", style = MaterialTheme.typography.headlineMedium, color = Teal)
    }

@Composable
internal fun OnOffChoice(text: String, on: Boolean, note: String? = null, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Body(text)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        OnOff(on)
    }

@Composable
internal fun Between() = HorizontalDivider(color = Line)

@Composable
internal fun Big(text: String) = Text(text, style = MaterialTheme.typography.headlineLarge)
@Composable
internal fun Body(text: String, color: Color = Ink) = Text(text, style = MaterialTheme.typography.bodyLarge, color = color)

@Composable
internal fun AppIcon(app: String, size: Dp = 44.dp) {
    val context = LocalContext.current
    val image = remember(app) {
        runCatching {
            val d = context.packageManager.getApplicationIcon(app)
            android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, 144, 144); d.draw(android.graphics.Canvas(it)) }.asImageBitmap()
        }.getOrNull()
    }
    if (image != null) Image(image, null, Modifier.size(size)) else Mark(size)
}

@Composable
internal fun VoicePreview(language: String, message: String, label: String) {
    val context = LocalContext.current
    val lifecycle = (context as? androidx.activity.ComponentActivity)?.lifecycle
    var state by remember(language, message, Dikhao.slowSpeech) { mutableStateOf<Voice.State?>(null) }
    var settingsMissing by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf<Voice?>(null) }
    DisposableEffect(language, message, Dikhao.slowSpeech, Dikhao.speakAloud, lifecycle) {
        fun release() {
            voice?.close()
            voice = null
            state = null
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) release()
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer); release() }
    }
    fun words(hi: String, en: String) = if (language == "hi") hi else en
    val playing = state == Voice.State.Preparing || state == Voice.State.Speaking
    TextButton({
        if (playing) {
            voice?.stop()
            state = null
        } else {
            settingsMissing = false
            val reader = voice ?: Voice(context).also { voice = it }
            reader.say(message, language, preview = true) { state = it }
        }
    }, Modifier.heightIn(min = 48.dp)) {
        Text(if (playing) words("आवाज़ रोकें", "Stop playing") else label, style = MaterialTheme.typography.bodyLarge)
    }
    val help = when (state) {
        Voice.State.Preparing -> words("आवाज़ तैयार हो रही है…", "Getting the voice ready…")
        Voice.State.Speaking -> words("सुनिए…", "Playing…")
        Voice.State.Muted -> words("आवाज़ सुनने के लिए मीडिया की आवाज़ बढ़ाइए।", "Raise media volume to hear the guide.")
        Voice.State.ScreenReader -> words("स्क्रीन रीडर चालू है। निर्देश पढ़ सकते हैं।", "Your screen reader can read the captions.")
        Voice.State.Unavailable -> words("इस भाषा की आवाज़ उपलब्ध नहीं है। निर्देश स्क्रीन पर दिखेंगे।", "No offline voice for this language. You can follow the captions.")
        Voice.State.Finished -> words("फिर सुनने के लिए दोबारा दबाइए।", "Tap again to replay.")
        else -> null
    }
    if (help != null) Text(help, style = MaterialTheme.typography.bodyMedium, color = Quiet,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (state == Voice.State.Unavailable) {
        TextButton({
            voice?.close()
            voice = null
            settingsMissing = !Voice.installData(context)
        }) { Body(words("फ़ोन में आवाज़ जोड़ें", "Install a voice on this phone"), Teal) }
        if (settingsMissing) Body(words("सेटिंग में ‘टेक्स्ट टू स्पीच’ खोजिए।", "Search Settings for “Text-to-speech”."), Quiet)
    }
}

@Composable
private fun Language() {
    var choice by rememberSaveable { mutableStateOf(Dikhao.language) }
    fun say(hi: String, en: String) = if (choice == "hi") hi else en
    val context = LocalContext.current
    val importing = Dikhao.afterLanguage != Page.Home
    PageFrame(actions = {
        Main(if (importing) say("आगे बढ़ें", "Continue") else say("हो गया", "Done")) {
            Dikhao.choose(choice)
            Dikhao.page = Dikhao.afterLanguage
            Dikhao.afterLanguage = Page.Home
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(say("सेटिंग्स", "Settings"), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            val night = Dikhao.night ?: isSystemInDarkTheme()
            val change = LocalNewLook.current
            var middle by remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.clip(CircleShape).onGloballyPositioned { middle = it.boundsInRoot().center }
                .toggleable(night, role = Role.Switch) { change(middle, it) }
                .semantics { contentDescription = say("रात वाले रंग", "Dark mode") }) { SunAndMoon() }
        }
        Text(say("भाषा", "Language"), style = MaterialTheme.typography.titleLarge)
        Choices {
            for ((code, name) in listOf("hi" to "हिन्दी", "en" to "English")) {
                if (code == "en") Between()
                val selected = choice == code
                Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { choice = code }
                    .heightIn(min = 54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (selected) Box(Modifier.size(24.dp).background(Teal, CircleShape), contentAlignment = Alignment.Center) {
                        Glyph(Symbol.Check, OnTeal, 16.dp)
                    } else Spacer(Modifier.size(23.dp).border(1.dp, Quiet, CircleShape))
                }
            }
        }
        Text(say("आवाज़", "Voice guidance"), style = MaterialTheme.typography.titleLarge)
        Choices {
            OnOffChoice(say("बोलकर समझाएँ", "Read steps aloud"), Dikhao.speakAloud, set = Dikhao::setSpeech)
            Between()
            OnOffChoice(say("धीरे बोलें", "Speak more slowly"), Dikhao.slowSpeech, set = Dikhao::chooseSlowSpeech)
            Between()
            Column(Modifier.padding(horizontal = 6.dp)) {
                VoicePreview(choice, say("नमस्ते। जहाँ गोला दिखे, वहाँ दबाइए।", "Welcome. Tap the button inside the circle."),
                    say("आवाज़ सुनिए", "Listen to a sample"))
            }
        }
        if (!importing) {
            Text(say("दिखाओ के बारे में", "Using Dikhao"), style = MaterialTheme.typography.titleLarge)
            Choices {
                Choice(say("परिचय फिर देखें", "Replay introduction")) {
                    Dikhao.choose(choice)
                    Dikhao.page = Page.Welcome
                }
                Between()
                Choice(say("स्क्रीन की अनुमति", "Screen access")) {
                    Dikhao.choose(choice)
                    if (Dikhao.connected) openAccess(context) else Dikhao.page = Page.Access(Page.Home)
                }
            }
        }
    }
}

private fun openAccess(context: android.content.Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.onFailure {
        Dikhao.page = Page.Message(t("सेटिंग नहीं खुली", "Couldn’t open Settings"),
            t("फ़ोन की सेटिंग में सुलभता खोजें और Dikhao चुनें।", "Search for Accessibility in your phone settings, then choose Dikhao."))
    }
}

@Composable
private fun Home() {
    val context = LocalContext.current
    val clock = remember { context.packageManager.getLaunchIntentForPackage(ClockTimer.APP) != null }
    val empty = Dikhao.lessons.isEmpty()
    val teach = { Dikhao.page = if (Dikhao.connected) Page.ChooseApp else Page.Access(Page.ChooseApp) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) Dikhao.open(it) }
    PageFrame(actions = {
        if (empty && !clock) Main(t("काम दिखाएँ", "Show a task"), teach)
        else Second(t("नया काम दिखाएँ", "Show a new task"), teach)
    }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mark(40.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("दिखाओ", "Dikhao"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ Dikhao.page = Page.Language }) { Body(t("भाषा और आवाज़", "Language & voice"), Teal) }
        }
        if (empty) {
            Big(t("एक बार देखिए।\nफिर खुद कीजिए।", "Watch once.\nTry it yourself."))
            Body(t("घर के किसी सदस्य से एक काम दिखाने को कहिए। फिर गोला देखकर अपने फ़ोन पर अभ्यास कीजिए।", "Ask someone to show you a task. Then follow the circle and practise on your own phone."), Quiet)
        } else {
            Big(t("आज क्या करें?", "What shall we do today?"))
            Dikhao.lessons.forEachIndexed { index, lesson -> LessonCard(lesson, index == 0) }
        }
        if (clock) {
            val sample = remember { ClockTimer.sample() }
            if (empty) Surface(shape = RoundedCornerShape(28.dp), color = Deep, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        AppIcon(ClockTimer.APP, 52.dp)
                        Text(t("नमूना पाठ  •  ऑफ़लाइन", "Sample lesson  •  Offline"), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE1EFEB))
                    }
                    Text(sample.goal.inLanguage(Dikhao.language), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Button({ Dikhao.page = Page.Ready(sample) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(17.dp), colors = ButtonDefaults.buttonColors(containerColor = Marigold, contentColor = Color(0xFF172B2A))) {
                        Text(t("पाठ आज़माएँ", "Try a lesson"), textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Choices {
            if (clock && !empty) { Choice(t("टाइमर का नमूना पाठ", "Try the timer sample")) { Dikhao.page = Page.Ready(ClockTimer.sample()) }; Between() }
            Choice(t("भेजा हुआ पाठ खोलें", "Open a shared lesson")) { open.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }
            if (Dikhao.connected) { Between(); Choice(t("स्क्रीन की अनुमति बदलें", "Manage screen access"), Quiet) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, first: Boolean) {
    val touch = remember { MutableInteractionSource() }
    Surface(onClick = { Dikhao.page = Page.Ready(lesson) }, shape = RoundedCornerShape(22.dp), interactionSource = touch,
        color = if (first) Mint else Card, border = BorderStroke(1.dp, if (first) Teal else Line), modifier = Modifier.fillMaxWidth().gives(touch)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(lesson.app)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(lesson.appName, style = MaterialTheme.typography.bodyMedium, color = Quiet)
                Text(lesson.goal.inLanguage(Dikhao.language), style = MaterialTheme.typography.titleLarge)
                if (lesson.timesAlone > 0) Text(t("✓ खुद कर चुके हैं", "✓ Done alone"), style = MaterialTheme.typography.bodyMedium, color = Teal)
                if (first) Body(t("अभ्यास करें →", "Continue learning →"), Teal)
            }
        }
    }
}

@Composable
private fun Message(page: Page.Message) = PageFrame(actions = { Main(t("ठीक है", "OK")) { Dikhao.cancel() } }) {
    Spacer(Modifier.size(24.dp)); Mark(72.dp, draws = true); Big(page.title); Body(page.text)
}

@Composable
private fun Access() {
    val context = LocalContext.current
    PageFrame(actions = { Main(t("सेटिंग खोलें", "Open settings")) { openAccess(context) } }) {
        Mark(64.dp, draws = true)
        Big(t("एक अनुमति चाहिए", "One permission is needed"))
        Body(t("सही बटन दिखाने के लिए दिखाओ को स्क्रीन देखनी होती है। यह काम घर का कोई सदस्य एक बार कर दे।", "To point at the right button, Dikhao must see the screen. A family member can set this up once."))
        for ((n, line) in listOf(t("सूची में Dikhao चुनिए", "Choose Dikhao in the list"), t("Use Dikhao चालू कीजिए", "Turn on Use Dikhao"), t("Allow दबाइए", "Press Allow")).withIndex()) Numbered(n + 1, line)
        Panel {
            Body(t("अनुमति देने से रिकॉर्डिंग शुरू नहीं होती। बाद में यहीं बंद कर सकते हैं।", "Turning this on does not start recording. You can turn it off here at any time."))
            Body(t("सिर्फ़ सिखाते या सीखते समय चुना हुआ ऐप देखता है। आपकी जगह कभी बटन नहीं दबाता।", "Dikhao reads the selected app during a lesson. You make every tap."), Quiet)
            Text(t("अगर फ़ोन अनुमति न दे, तो यहीं रुकिए।", "If Android blocks access, stop here."), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Numbered(n: Int, text: String, note: String? = null) = Row(verticalAlignment = Alignment.Top) {
    Text("$n", Modifier.clip(CircleShape).background(Mint).size(38.dp).padding(top = 4.dp), style = MaterialTheme.typography.titleLarge, color = Teal, textAlign = TextAlign.Center)
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f).padding(top = 3.dp)) { Body(text); if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = Quiet) }
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Mint).padding(18.dp), Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun ChooseApp() {
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        val first = listOf("whatsapp", "contacts", "deskclock", "clock", "settings", "camera", "dialer", "messaging", "photos")
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }
            .filter { it.first != context.packageName && !Private.isBlocked(it.first) }
            .sortedWith(compareBy({ a -> first.indexOfFirst { it in a.first }.let { if (it < 0) 99 else it } }, { it.second.lowercase() }))
    }
    PageFrame {
        Big(t("किस ऐप में दिखाएँगे?", "Which app will you use?"))
        Panel {
            Body(t("ऐप चुनिए। ✓ दिखने पर काम शुरू करें। पूरा होने पर ✓ दबाइए।", "Choose an app. When ✓ appears, show the task. Press ✓ when done."))
            Text(t("अभ्यास में काल्पनिक जानकारी इस्तेमाल करें। भेजने से पहले आप जाँच सकेंगे।", "Use made-up details. You can check the recording before sending."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        for ((app, name) in apps) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { Dikhao.teach(app) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) { AppIcon(app, 52.dp); Spacer(Modifier.width(16.dp)); Text(name, style = MaterialTheme.typography.titleLarge) }
        Text(t("बैंक और पैसे वाले ऐप यहाँ नहीं दिखते।", "Banking and payment apps are left out."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
    }
}

/** One press the app kept to itself. The most likely button comes first, so that usually one tap is enough. */
@Composable
private fun WhatWasIt(page: Page.WhatWasIt) {
    val press = page.press
    val name = remember(page.app) { runCatching { Dikhao.nameOf(page.app) }.getOrDefault("") }
    key(press.i, press.number) {
        PageFrame {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AppIcon(page.app, 48.dp)
                Text(t("${page.of} में से ${press.number}", "Press ${press.number} of ${page.of}"), style = MaterialTheme.typography.bodyLarge, color = Teal)
            }
            Big(t("यहाँ क्या दबाया था?", "What did you press here?"))
            if (press.earlier != null || press.later != null) Panel {
                // Where it was, in the order of the task, so that it is easy to remember.
                press.earlier?.let { Text(it, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Mark(26.dp); Text(t("फिर यह…", "Then this one…"), style = MaterialTheme.typography.titleLarge, color = Teal) }
                press.later?.let { Text(it, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Body(t("$name ने नहीं बताया कि कौन सा बटन था।", "$name did not say which button it was."), Quiet)
            press.guess?.let { g -> Main(t("${called(g, press.page)}  •  शायद यही", "${called(g, press.page)}  •  Probably this")) { Dikhao.itWas(press, g) } }
            if (press.back) Main(t("पीछे गए थे  •  शायद यही", "I went back  •  Probably this")) { Dikhao.itWas(press, null, back = true) }
            var all by remember { mutableStateOf(false) }
            val others = press.page.controls.filter { it != press.guess }.distinctBy { if (it.label == Target.NO_NAME) it.id + it.top + it.left else it.label.lowercase() }
            // Three at most to begin with: the buttons that finish something, and those with a name.
            val first = others.sortedBy { c -> if (FINISHES.containsMatchIn(c.label)) 0 else if (c.role == CoreRole.BUTTON && c.label != Target.NO_NAME) 1 else 2 }.take(if (press.guess == null) 3 else 2)
            if (others.isNotEmpty()) Choices {
                (if (all) others.sortedWith(compareBy({ it.top }, { it.left })) else first).forEachIndexed { n, c -> if (n > 0) Between(); Choice(called(c, press.page)) { Dikhao.itWas(press, c) } }
                if (!all && others.size > first.size) { Between(); Choice(t("कुछ और…", "Something else…"), Teal) { all = true } }
            }
            Choices {
                if (!press.back) { Choice(t("पीछे गए थे", "I went back"), Quiet) { Dikhao.itWas(press, null, back = true) }; Between() }
                Choice(t("कुछ नहीं दबाया था", "I did not press anything"), Quiet) { Dikhao.itWas(press, null) }
            }
        }
    }
}

private val FINISHES = Regex("\\b(send|save|done|next|search|post|share|ok|continue|start)\\b|भेज|सेव|सहेज|हो गया|आगे|खोज|ठीक", RegexOption.IGNORE_CASE)

/** What to call a button when speaking to the teacher. This stays on the phone, so names may be shown. */
private fun called(c: Control, page: Screen): String {
    if (c.label != Target.NO_NAME) return c.label
    makersName(c.id, c.role)?.let { return it.removeSurrounding("(", ")") }
    val wide = page.controls.maxOf { it.right }.coerceAtLeast(1)
    val x = (c.left + c.right) / 2; val y = (c.top + c.bottom) / 2
    val row = if (y < page.height * 0.33) t("ऊपर", "top") else if (y > page.height * 0.66) t("नीचे", "bottom") else t("बीच में", "middle")
    val side = if (x < wide * 0.33) t("बाएँ", "left") else if (x > wide * 0.66) t("दाएँ", "right") else ""
    return t("बिना नाम का बटन", "Button without a name") + " ($row${if (side.isEmpty()) "" else " $side"})"
}

@Composable
private fun Consent(page: Page.Consent) {
    var details by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    PageFrame(actions = {
        Main(t("AI से पाठ बनवाएँ", "Send to AI and make lesson")) { Dikhao.askAgain() }
        Second(t("बिना भेजे मिटाएँ", "Discard without sending")) { Dikhao.cancel() }
    }) {
        AppIcon(page.app)
        Big(t("पाठ बनाएँ?", "Make a lesson?"))
        Text(t("वीडियो नहीं बना। दिखाओ ने सिर्फ़ ${page.presses} काम याद रखे: कौन सा बटन, किस क्रम में।", "No video was made. Dikhao noted only the ${page.presses} things you did: which button, in what order."), style = MaterialTheme.typography.titleLarge, color = Teal)
        Body(t("बटन के नाम, दबाने का क्रम और स्क्रीन के कुछ शब्द Google Gemini को भेजे जाएँगे। पहले जाँच लें कि इसमें कोई निजी बात नहीं है।",
            "Dikhao will send button names, actions and short screen labels to Google Gemini. Check for private details before you send."))
        Panel {
            Body(t("स्क्रीन की तस्वीर नहीं भेजते। Google अपनी सेवा सुधारने के लिए यह जानकारी इस्तेमाल कर सकता है।",
                "No screenshots are sent. Google may use the information to improve its services."), Quiet)
        }
        if (page.hidden >= 2 && page.hidden * 2 >= page.presses) Panel {
            Body(t("यहाँ ${page.hidden} बटनों के नाम निजी हो सकते थे, इसलिए छिपा दिए। शायद AI यह काम न समझ पाए।", "The names of ${page.hidden} things you pressed might be private, so they are hidden. The AI may not understand this task."))
            Text(t("ऐसा हो तो छोटा काम दिखाइए, या उसी काम का कोई दूसरा रास्ता।", "If so, show a shorter task or another way to do it."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        TextButton({ details = !details }) {
            Body(if (details) t("जानकारी छिपाएँ", "Hide details") else t("क्या भेजा जाएगा?", "Review what will be sent"), Teal)
        }
        if (details) Text(page.preview, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Thinking(opening: Boolean = false) = PageFrame(actions = { Second(t("रद्द करें", "Cancel")) { Dikhao.cancel() } }) {
    Spacer(Modifier.size(80.dp))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
        Mark(140.dp, works = true)
        val message = if (opening) t("पाठ जाँच रही हूँ…", "Checking the shared lesson…")
            else t("समझ रही हूँ कि आपने क्या किया…", "Working out what you did…")
        Text(message, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun OnlyFor(lesson: Lesson) {
    if (lesson.person != null) Panel {
        Text(t("सिर्फ़ ${lesson.person} के लिए", "Only for ${lesson.person}"), style = MaterialTheme.typography.titleLarge)
        Text(t("किसी और की चैट हो या एक से ज़्यादा लोग चुने हों, तो दिखाओ भेजने वाला बटन ढक देगा। यह नाम AI को नहीं जाता।", "If it is someone else's chat, or more than one person is chosen, Dikhao covers the send button. The name is not sent to the AI."), style = MaterialTheme.typography.bodyMedium)
    }
}

/** The teacher's own presses in order, and which of them the AI kept. This is what a lesson is made of. There is no video. */
@Composable
private fun HowItLearned(noticed: List<Noticed>) {
    var shown by rememberSaveable(noticed.size) { mutableStateOf(0) }
    LaunchedEffect(noticed) { while (shown < noticed.size) { delay(350); shown++ } }
    Panel {
        Text(t("AI ने आपके काम से यह सीखा", "How the AI learned this from you"), style = MaterialTheme.typography.titleLarge)
        noticed.forEachIndexed { i, n ->
            val kept = n.step != null
            val seen by animateFloatAsState(if (i < shown) 1f else 0.15f, tween(300), label = "seen")
            Row(Modifier.alpha(seen), verticalAlignment = Alignment.Top) {
                Text(if (kept) "✓" else "–", Modifier.width(28.dp), style = MaterialTheme.typography.titleLarge, color = if (kept) Teal else Quiet)
                Column(Modifier.weight(1f)) {
                    Text(n.label, style = MaterialTheme.typography.bodyLarge, color = if (kept) Ink else Quiet, textDecoration = if (kept) null else TextDecoration.LineThrough)
                    // The reason is said once, after the last of the presses it is about.
                    val more = !kept && noticed.getOrNull(i + 1)?.let { it.step == null && it.why == n.why } == true
                    if (!more) Text(if (kept) t("कदम ${n.step!! + 1}", "Step ${n.step!! + 1}") else t("छोड़ दिया", "Left out") + n.why.inLanguage(Dikhao.language).let { if (it.isEmpty()) "" else ": $it" },
                        style = MaterialTheme.typography.bodyMedium, color = if (kept) Teal else Quiet)
                }
            }
        }
        Text(t("कोई वीडियो नहीं बनता। सिर्फ़ ये बटन और इनका क्रम सहेजा जाता है।", "No video is made. Only these buttons and their order are kept."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
    }
}

@Composable
private fun Review(page: Page.Review) {
    var details by rememberSaveable { mutableStateOf(false) }
    val lesson = page.lesson
    val language = Dikhao.language
    PageFrame(actions = {
        Main(t("सही है, पाठ रखें", "Looks right, keep it")) { Dikhao.save(lesson); Dikhao.page = Page.Ready(lesson) }
        if (page.sent != null) Second(t("फिर से दिखाएँ", "Show it again")) { Dikhao.teach(lesson.app) } else Second(t("नहीं चाहिए", "No thanks")) { Dikhao.cancel() }
    }) {
        Text(if (page.sent != null) t("AI ने यह समझा", "This is what the AI understood") else t("किसी ने यह पाठ भेजा है", "Someone sent you this lesson"), style = MaterialTheme.typography.bodyLarge, color = Teal)
        Row(verticalAlignment = Alignment.CenterVertically) { AppIcon(lesson.app); Spacer(Modifier.width(14.dp)); Text(lesson.goal.inLanguage(language), style = MaterialTheme.typography.headlineMedium) }
        OnlyFor(lesson)
        VoicePreview(language, lesson.steps.joinToString("  ") { it.say.inLanguage(language) }, t("कदम सुनिए", "Listen to the steps"))
        lesson.steps.forEachIndexed { i, s ->
            val evidence = if (page.sent != null && page.noticed.isEmpty()) page.sources.getOrNull(i) else null
            Numbered(i + 1, s.say.inLanguage(language), listOfNotNull(s.why.inLanguage(language), evidence).joinToString("\n"))
        }
        if (page.noticed.isNotEmpty()) HowItLearned(page.noticed)
        else if (lesson.leftOut.isNotEmpty()) Panel {
            Text(t("यह पाठ में नहीं रखा", "Left out of the lesson"), style = MaterialTheme.typography.titleLarge)
            for (x in lesson.leftOut) Text(x.inLanguage(language), style = MaterialTheme.typography.bodyMedium)
        }
        if (page.sent == null) Panel {
            Body(t("इसे तभी रखें जब भेजने वाले को आप जानते हों।", "Keep it only if you know who sent it."))
            Text(t("इस फ़ोन के बटन अलग हो सकते हैं। पहली बार में AI उन्हें पहचानेगा, इसलिए इंटरनेट चालू रखिए।", "This phone's buttons may be different. The AI will recognise them the first time, so keep the internet on."), style = MaterialTheme.typography.bodyMedium)
        } else {
            TextButton({ details = !details }) { Text(t("AI को क्या भेजा गया?", "What was sent to the AI?"), style = MaterialTheme.typography.bodyLarge) }
            if (details) Text(page.sent, style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
    }
}

@Composable
private fun Problem(page: Page.Problem) = PageFrame(actions = {
    if (page.app != null) Main(t("फिर से दिखाएँ", "Show it again")) { Dikhao.teach(page.app) } else Main(t("फिर कोशिश करें", "Try again")) { Dikhao.askAgain() }
    Second(t("अभी नहीं", "Not now")) { Dikhao.cancel() }
}) {
    Spacer(Modifier.size(24.dp)); Mark(72.dp, draws = true)
    Big(if (page.app != null) t("एक बात पूछनी है", "One question") else t("थोड़ी दिक्कत है", "Something is in the way"))
    Body(page.text)
}

@Composable
private fun AskHelp(page: Page.AskHelp) = PageFrame(actions = {
    Main(t("हाँ, AI मदद करे", "Yes, let the AI help")) { Dikhao.practise(Dikhao.allowHelp(page.lesson, true), page.alone) }
    Second(t("नहीं, बिना इंटरनेट के", "No, stay offline")) { Dikhao.practise(Dikhao.allowHelp(page.lesson, false), page.alone) }
}) {
    Spacer(Modifier.size(24.dp)); Mark(72.dp, draws = true)
    Big(t("अटकने पर AI मदद करे?", "Should the AI help when stuck?"))
    Body(t("कुछ और खुल जाए, तो AI वापस आने का रास्ता बता सकता है। इसके लिए उस समय ${page.lesson.appName} की स्क्रीन पर दिख रहे बटनों के नाम और कुछ शब्द Google Gemini को जाएँगे।",
        "If something unexpected opens, the AI can find the way back. For that, button names and a few words showing in ${page.lesson.appName} at that moment go to Google Gemini."))
    Body(t("बिना इसके भी दिखाओ सही बटन दिखाएगा और जाने-पहचाने रास्ते से वापस लाएगा। यह सवाल हर पाठ के लिए अलग है। बाद में बदल सकते हैं।", "Without it, Dikhao still shows each button and the ways back it already knows. This is asked for each lesson, and you can change it later."), Quiet)
}

@Composable
private fun Ready(lesson: Lesson) {
    val sample = lesson.id == ClockTimer.SAMPLE
    var asking by rememberSaveable(lesson.id) { mutableStateOf(false) }
    val context = LocalContext.current
    PageFrame(actions = {
        Main(t("साथ में करें", "Do it together")) { Dikhao.practise(lesson, alone = false) }
        Second(t("खुद करके देखें", "Try it alone")) { Dikhao.practise(lesson, alone = true) }
    }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(lesson.app, 56.dp)
            Spacer(Modifier.width(14.dp))
            Text(lesson.appName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ Dikhao.choose(t("en", "hi")) }) { Body(t("English", "हिन्दी"), Teal) }
        }
        if (sample) Body(t("नमूना पाठ  •  ऑफ़लाइन", "Sample lesson  •  Offline"), Teal)
        Big(lesson.goal.inLanguage(Dikhao.language))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            var lit by remember(lesson.id) { mutableStateOf(0) }
            LaunchedEffect(lesson.id) { delay(250); while (lit < lesson.steps.size) { lit++; delay(110) } }
            lesson.steps.take(9).forEachIndexed { i, _ ->
                val s by animateFloatAsState(if (i < lit) 1f else 0.3f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "dot")
                Spacer(Modifier.size(11.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(Marigold))
            }
            Text(t("${lesson.steps.size} कदम", "${lesson.steps.size} steps"), Modifier.padding(start = 5.dp), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        VoicePreview(Dikhao.language, lesson.goal.inLanguage(Dikhao.language),
            t("काम का नाम सुनिए", "Hear the goal"))
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Mark(50.dp)
                Text(t("गोले के अंदर दबाइए।", "Tap inside the circle."), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }
            Text(t("Ⅱ से रोकें और ✕ से बाहर आएँ। बटन खिसका भी सकते हैं।", "Pause with Ⅱ or exit with ✕. Drag the controls to move them."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        if (sample) Body(t("इस अभ्यास से घड़ी में असली टाइमर चलेगा। अभ्यास के बाद उसे बंद कर दीजिए।", "This starts a real timer in Clock. Stop it after practice."), Quiet)
        OnlyFor(lesson)
        if (!sample) {
            Choices {
                OnOffChoice(t("ज़रूरत पर AI की मदद", "AI help when stuck"), lesson.aiHelp == true,
                    t("चालू करने पर पाठ और स्क्रीन के कुछ शब्द Gemini को भेजे जाएँगे। बंद रखने पर फ़ोन ही रास्ता दिखाएगा।", "Sends lesson cues and screen labels to Gemini. Leave off for offline guidance.")) { Dikhao.page = Page.Ready(Dikhao.allowHelp(lesson, it)) }
                Between()
                if (lesson.person == null) { Choice(t("दूसरे फ़ोन पर भेजें", "Send to another phone")) { Dikhao.send(lesson, context) }; Between() }
                Choice(if (asking) t("पक्का हटाएँ? फिर से दबाइए", "Press again to delete") else t("यह पाठ हटाएँ", "Delete this lesson"), Quiet) { if (asking) Dikhao.delete(lesson) else asking = true }
            }
            if (lesson.borrowed && lesson.aiHelp != true) Body(t("दूसरे फ़ोन के बटन पहचानने के लिए AI की मदद चालू कर सकते हैं।", "Turn on AI help to match different buttons on this phone."), Quiet)
        }
    }
}

@Composable
private fun Result(page: Page.Result) {
    val solo = page.alone && page.hints == 0
    Box(Modifier.fillMaxSize()) {
    PageFrame(actions = {
        Main(if (solo) t("हो गया", "Done") else t("अब खुद करके देखें", "Now try it alone")) { if (solo) Dikhao.page = Page.Home else Dikhao.practise(page.lesson, alone = true) }
        if (!solo) Second(t("आज के लिए बस", "That's enough for today")) { Dikhao.page = Page.Home }
    }) {
        val language = Dikhao.language
        val lesson = page.lesson
        Spacer(Modifier.size(12.dp)); Mark(84.dp, cheers = true)
        Big(if (solo) t("आपने खुद कर लिया!", "You did it yourself!") else t("काम पूरा हो गया!", "You finished it!"))
        Body(lesson.goal.inLanguage(language), Quiet)
        val before = lesson.guidedTurns
        if (page.alone && before != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Score(t("साथ में", "Together"), before, false, Modifier.weight(1f))
            Score(t("अब खुद", "Now alone"), page.wrongTurns, true, Modifier.weight(1f), before)
        } else if (page.wrongTurns > 0) Panel {
            Body(t(if (page.wrongTurns == 1) "एक बार रास्ता बदला और आप लौट आए।" else "${page.wrongTurns} बार रास्ता बदला, हर बार आप लौट आए।", if (page.wrongTurns == 1) "You took one wrong turn and found your way back." else "You took ${page.wrongTurns} wrong turns and found your way back each time."))
        }
        if (page.alone) Body(if (page.hints == 0) t("बिना किसी संकेत के काम पूरा किया।", "You finished without any hints.") else t("इस बार ${page.hints} बार मदद ली।", if (page.hints == 1) "You used one hint." else "You used ${page.hints} hints."))
        var shown by rememberSaveable { mutableStateOf(0) }
        LaunchedEffect(Unit) { while (shown < lesson.steps.size) { delay(220); shown++ } }
        lesson.steps.forEachIndexed { i, step ->
            val seen by animateFloatAsState(if (i < shown) 1f else 0f, tween(260), label = "done")
            Row(Modifier.alpha(seen), verticalAlignment = Alignment.CenterVertically) {
                Text("✓", Modifier.width(34.dp), style = MaterialTheme.typography.titleLarge, color = Teal)
                Body(step.say.inLanguage(language))
            }
        }
    }
    if (solo) Petals()
    }
}

@Composable
private fun Score(title: String, turns: Int, now: Boolean, modifier: Modifier, from: Int = turns) {
    // Counts from last time to this time, so that the change is seen and not only read.
    var shown by rememberSaveable { mutableStateOf(from) }
    LaunchedEffect(Unit) { delay(700); while (shown != turns) { shown += if (shown > turns) -1 else 1; delay(260) } }
    Column(modifier.clip(RoundedCornerShape(17.dp)).background(if (now) Teal else Mint).padding(16.dp)) {
        val ink = if (now) OnTeal else Ink
        Text(title, style = MaterialTheme.typography.bodyMedium, color = ink)
        AnimatedContent(shown, label = "turns", transitionSpec = { (slideInVertically { it / 2 } + fadeIn(tween(160))) togetherWith (slideOutVertically { -it / 2 } + fadeOut(tween(120))) }) {
            Text("$it", style = MaterialTheme.typography.headlineLarge, color = ink)
        }
        Text(t("गलत मोड़", if (turns == 1) "wrong turn" else "wrong turns"), style = MaterialTheme.typography.bodyMedium, color = ink)
    }
}
