package `in`.dikhao.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import `in`.dikhao.app.core.ClockTimer
import `in`.dikhao.app.phone.Voice
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.dikhao.app.Dikhao
import `in`.dikhao.app.Dikhao.t
import `in`.dikhao.app.Page
import `in`.dikhao.app.core.Lesson
import `in`.dikhao.app.core.Private
import `in`.dikhao.app.core.inLanguage

@Composable
fun DikhaoApp() = DikhaoTheme {
    BackHandler(Dikhao.page != Page.Home && Dikhao.page != Page.Language) { Dikhao.cancel() }
    Surface(Modifier.fillMaxSize(), color = Cream) {
        AnimatedContent(Dikhao.page, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "page") { page ->
            when (page) {
                Page.Language -> Language()
                Page.Home -> Home()
                is Page.Access -> Access()
                Page.ChooseApp -> ChooseApp()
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
private fun PageFrame(actions: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 500.dp || LocalDensity.current.fontScale > 1.35f
        val frame = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp)
        val scroll = rememberScrollState()
        Column(if (compact) frame.verticalScroll(scroll) else frame) {
            val body = if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)
            Column(body.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), content = content)
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(10.dp), content = actions)
        }
    }

@Composable
private fun Main(text: String, press: () -> Unit) =
    Button(press, Modifier.fillMaxWidth().heightIn(min = 64.dp), shape = RoundedCornerShape(20.dp)) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

@Composable
private fun Second(text: String, press: () -> Unit) =
    OutlinedButton(press, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, Teal)) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

@Composable
private fun Big(text: String) = Text(text, style = MaterialTheme.typography.headlineLarge)
@Composable
private fun Body(text: String, color: Color = Ink) = Text(text, style = MaterialTheme.typography.bodyLarge, color = color)

/** The circle is Dikhao's mark: a fingertip inside the ring that points the way. */
@Composable
private fun Mark(size: Dp, breathing: Boolean = false) {
    val grow by if (breathing) rememberInfiniteTransition(label = "mark").animateFloat(0.78f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "grow") else remember { mutableStateOf(1f) }
    Canvas(Modifier.size(size)) {
        val w = this.size.minDimension
        drawCircle(Marigold, w * 0.42f * grow, style = Stroke(w * 0.11f))
        drawCircle(Teal, w * 0.17f, Offset(this.size.width / 2, this.size.height / 2))
    }
}

@Composable
private fun AppIcon(app: String, size: Dp = 56.dp) {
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
private fun VoicePreview(language: String, message: String, label: String) {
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
    val hindi = choice == "hi"
    PageFrame(actions = {
        Main(if (hindi) "आगे बढ़ें" else "Continue") {
            Dikhao.choose(choice)
            Dikhao.page = Dikhao.afterLanguage
            Dikhao.afterLanguage = Page.Home
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mark(48.dp)
            Text("Dikhao • दिखाओ", style = MaterialTheme.typography.titleLarge)
        }
        Big("अपनी भाषा चुनिए\nChoose your language")
        Body(if (hindi) "अपने फ़ोन पर एक बार देखकर, खुद करना सीखिए।" else "Watch once, then try it yourself on your phone.", Quiet)
        for ((code, name) in listOf("hi" to "हिन्दी", "en" to "English")) {
            val chosen = choice == code
            Surface(
                selected = chosen, onClick = { choice = code },
                shape = RoundedCornerShape(22.dp), color = if (chosen) Mint else Color.White,
                border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) Teal else Line),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = Ink)
                    if (chosen) Mark(34.dp) else Spacer(Modifier.size(30.dp).border(2.dp, Quiet, CircleShape))
                }
            }
        }
        VoicePreview(choice, if (hindi) "नमस्ते। जहाँ गोला दिखे, वहाँ दबाइए।" else "Welcome. Tap the button inside the circle.",
            if (hindi) "आवाज़ सुनिए" else "Hear a preview")
        Row(Modifier.fillMaxWidth().toggleable(Dikhao.speakAloud, role = Role.Switch, onValueChange = Dikhao::setSpeech).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (hindi) "बोलकर समझाएँ" else "Read guidance aloud", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(Dikhao.speakAloud, null)
        }
        Row(Modifier.fillMaxWidth().toggleable(Dikhao.slowSpeech, role = Role.Switch, onValueChange = Dikhao::chooseSlowSpeech)
            .heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (hindi) "धीरे बोलें" else "Speak more slowly", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(Dikhao.slowSpeech, null)
        }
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
            if (empty) Surface(shape = RoundedCornerShape(28.dp), color = Ink, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        AppIcon(ClockTimer.APP, 52.dp)
                        Text(t("नमूना पाठ  •  ऑफ़लाइन", "Sample lesson  •  Offline"), style = MaterialTheme.typography.bodyMedium, color = Mint)
                    }
                    Text(sample.goal.inLanguage(Dikhao.language), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Button({ Dikhao.page = Page.Ready(sample) }, Modifier.fillMaxWidth().heightIn(min = 60.dp),
                        shape = RoundedCornerShape(17.dp), colors = ButtonDefaults.buttonColors(containerColor = Marigold, contentColor = Ink)) {
                        Text(t("पाठ आज़माएँ", "Try a lesson"), textAlign = TextAlign.Center)
                    }
                }
            } else TextButton({ Dikhao.page = Page.Ready(sample) }) { Body(t("टाइमर का नमूना पाठ", "Try the timer sample"), Teal) }
        }
        TextButton({ open.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }) { Body(t("भेजा हुआ पाठ खोलें", "Open a shared lesson"), Teal) }
        if (Dikhao.connected) TextButton({ context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text(t("स्क्रीन की अनुमति बदलें", "Manage screen access"), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, first: Boolean) {
    Surface(onClick = { Dikhao.page = Page.Ready(lesson) }, shape = RoundedCornerShape(22.dp),
        color = if (first) Mint else Color.White, border = BorderStroke(1.dp, if (first) Teal else Line), modifier = Modifier.fillMaxWidth()) {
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
    Spacer(Modifier.size(24.dp)); Mark(72.dp); Big(page.title); Body(page.text)
}

@Composable
private fun Access() {
    val context = LocalContext.current
    PageFrame(actions = { Main(t("सेटिंग खोलें", "Open settings")) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }) {
        Mark(64.dp)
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
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Mint).padding(18.dp), Arrangement.spacedBy(8.dp), content = content)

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
            Body(t("ऐप चुनते ही सिखाना शुरू होगा। पूरा होने पर ✓ दबाइए।", "Teaching starts when you choose an app. Press ✓ when done."))
            Text(t("अभ्यास में काल्पनिक जानकारी इस्तेमाल करें। भेजने से पहले आप जाँच सकेंगे।", "Use made-up details. You can check the recording before sending."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
        }
        for ((app, name) in apps) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { Dikhao.teach(app) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) { AppIcon(app, 52.dp); Spacer(Modifier.width(16.dp)); Text(name, style = MaterialTheme.typography.titleLarge) }
        Text(t("बैंक और पैसे वाले ऐप यहाँ नहीं दिखते।", "Banking and payment apps are left out."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
    }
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
        Body(t("बटन के नाम, दबाने का क्रम और स्क्रीन के कुछ शब्द Google Gemini को भेजे जाएँगे। पहले जाँच लें कि इसमें कोई निजी बात नहीं है।",
            "Dikhao will send button names, actions and short screen labels to Google Gemini. Check for private details before you send."))
        Panel {
            Body(t("स्क्रीन की तस्वीर नहीं भेजते। Google अपनी सेवा सुधारने के लिए यह जानकारी इस्तेमाल कर सकता है।",
                "No screenshots are sent. Google may use the information to improve its services."), Quiet)
            if (Dikhao.onlineHelp || !Dikhao.helpChosen) Body(t("अभ्यास में अटकने पर भी ऐसे ही कुछ शब्द भेजे जाएँगे, ताकि AI रास्ता बता सके। इसे पाठ के पन्ने पर बंद कर सकते हैं।",
                "If someone gets stuck in practice, similar words are sent so the AI can show the way back. You can turn this off on the lesson page."), Quiet)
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
        Mark(140.dp, breathing = true)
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
            val evidence = if (page.sent != null) page.sources.getOrNull(i) else null
            Numbered(i + 1, s.say.inLanguage(language), listOfNotNull(s.why.inLanguage(language), evidence).joinToString("\n"))
        }
        if (lesson.leftOut.isNotEmpty()) Panel {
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
    Spacer(Modifier.size(24.dp)); Mark(72.dp)
    Big(if (page.app != null) t("एक बात पूछनी है", "One question") else t("थोड़ी दिक्कत है", "Something is in the way"))
    Body(page.text)
}

@Composable
private fun AskHelp(page: Page.AskHelp) = PageFrame(actions = {
    Main(t("हाँ, AI मदद करे", "Yes, let the AI help")) { Dikhao.chooseHelp(true); Dikhao.practise(page.lesson, page.alone) }
    Second(t("नहीं, बिना इंटरनेट के", "No, stay offline")) { Dikhao.chooseHelp(false); Dikhao.practise(page.lesson, page.alone) }
}) {
    Spacer(Modifier.size(24.dp)); Mark(72.dp)
    Big(t("अटकने पर AI मदद करे?", "Should the AI help when stuck?"))
    Body(t("कुछ और खुल जाए, तो पाठ और स्क्रीन के कुछ शब्द Google Gemini को भेजे जाएँगे। वह वापस आने का रास्ता बताएगा।",
        "If something unexpected opens, lesson cues and short screen labels go to Google Gemini, which finds the way back."))
    Body(t("स्क्रीन की तस्वीर नहीं भेजते। इसे पाठ के पन्ने पर कभी भी बदल सकते हैं।", "No screenshots are sent. You can change this on the lesson page at any time."), Quiet)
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
            Row(Modifier.fillMaxWidth().toggleable(Dikhao.onlineHelp, role = Role.Switch, onValueChange = Dikhao::chooseHelp)
                .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Body(t("ज़रूरत पर AI की मदद", "AI help when stuck"))
                    Text(t("चालू करने पर पाठ और स्क्रीन के कुछ शब्द Gemini को भेजे जाएँगे। बंद रखने पर फ़ोन ही रास्ता दिखाएगा।", "Sends lesson cues and screen labels to Gemini. Leave off for offline guidance."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
                }
                Switch(checked = Dikhao.onlineHelp, onCheckedChange = null)
            }
            if (lesson.borrowed && !Dikhao.onlineHelp) Body(t("दूसरे फ़ोन के बटन पहचानने के लिए AI की मदद चालू कर सकते हैं।", "Turn on AI help to match different buttons on this phone."), Quiet)
            if (lesson.person == null) TextButton({ Dikhao.send(lesson, context) }) { Body(t("दूसरे फ़ोन पर भेजें", "Send to another phone"), Teal) }
            TextButton({ if (asking) Dikhao.delete(lesson) else asking = true }) {
                Text(if (asking) t("पक्का हटाएँ? फिर से दबाइए", "Press again to delete") else t("यह पाठ हटाएँ", "Delete this lesson"), style = MaterialTheme.typography.bodyMedium, color = Quiet)
            }
        }
    }
}

@Composable
private fun Result(page: Page.Result) {
    val solo = page.alone && page.hints == 0
    PageFrame(actions = {
        Main(if (solo) t("हो गया", "Done") else t("अब खुद करके देखें", "Now try it alone")) { if (solo) Dikhao.page = Page.Home else Dikhao.practise(page.lesson, alone = true) }
        if (!solo) Second(t("आज के लिए बस", "That's enough for today")) { Dikhao.page = Page.Home }
    }) {
        Spacer(Modifier.size(32.dp)); Mark(120.dp)
        Big(if (solo) t("आपने खुद कर लिया!", "You did it yourself!") else t("काम पूरा हो गया!", "You finished it!"))
        Body(page.lesson.goal.inLanguage(Dikhao.language))
        if (page.wrongTurns > 0) Body(t("रास्ता बदला, फिर भी आप लौट आए।", "You took another turn and found your way back."), Quiet)
        if (page.alone) Panel {
            Body(if (solo) t("बिना किसी संकेत के काम पूरा किया।", "You finished without any hints.")
                else t("इस बार मदद ली • ${page.hints}", "Hints used • ${page.hints}"))
        }
    }
}
