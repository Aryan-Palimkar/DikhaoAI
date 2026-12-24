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
                is Page.Review -> Review(page)
                is Page.Problem -> Problem(page)
                is Page.Message -> Message(page)
                is Page.Ready -> Ready(page.lesson)
                is Page.Result -> Result(page)
            }
        }
    }
}

/** One idea per screen: something to read, then the main action fixed at the bottom. */
@Composable
private fun PageFrame(actions: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), content = content)
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(10.dp), content = actions)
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
private fun Language() = PageFrame {
    Spacer(Modifier.size(24.dp))
    Mark(88.dp)
    Big("दिखाओ")
    Body("अपनी भाषा चुनिए\nChoose your language", Quiet)
    for ((code, name) in listOf("hi" to "हिन्दी", "en" to "English")) Surface(
        onClick = { Dikhao.choose(code); Dikhao.page = Dikhao.afterLanguage; Dikhao.afterLanguage = Page.Home }, shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(2.dp, Line), modifier = Modifier.fillMaxWidth(),
    ) { Text(name, Modifier.padding(24.dp), style = MaterialTheme.typography.headlineMedium) }
}

@Composable
private fun Home() = PageFrame(actions = {
    val teach = { Dikhao.page = if (Dikhao.connected) Page.ChooseApp else Page.Access(Page.ChooseApp) }
    if (Dikhao.lessons.isEmpty()) Main(t("काम दिखाएँ", "Show a task"), teach) else Second(t("नया काम दिखाएँ", "Show a new task"), teach)
}) {
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) Dikhao.open(it) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Mark(40.dp); Spacer(Modifier.width(10.dp))
        Text("दिखाओ", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton({ Dikhao.choose(if (Dikhao.language == "hi") "en" else "hi") }) { Text(t("English", "हिन्दी"), style = MaterialTheme.typography.bodyLarge) }
    }
    if (Dikhao.lessons.isEmpty()) {
        Spacer(Modifier.size(12.dp))
        Big(t("एक बार दिखाइए।\nफिर ये खुद कर लेंगे।", "Show it once.\nThen they can do it themselves."))
        Body(t("घर का कोई सदस्य इस फ़ोन पर एक काम करके दिखाए। दिखाओ उसे समझकर पाठ बना देगा।", "Someone in the family does a task on this phone. Dikhao understands it and turns it into a lesson."), Quiet)
    } else {
        Big(t("आज क्या करें?", "What shall we do today?"))
        for (lesson in Dikhao.lessons) Surface(
            onClick = { Dikhao.page = Page.Ready(lesson) }, shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(1.dp, Line), modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(lesson.app); Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(lesson.goal.inLanguage(Dikhao.language), style = MaterialTheme.typography.titleLarge)
                    if (lesson.timesAlone > 0) Text(t("✓ खुद कर चुके हैं", "✓ Done alone"), style = MaterialTheme.typography.bodyMedium, color = Teal)
                }
            }
        }
    }
    TextButton({ open.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }) { Text(t("भेजा हुआ पाठ खोलें", "Open a lesson sent to you"), style = MaterialTheme.typography.bodyLarge) }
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
            Body(t("फ़ोन कहेगा कि Dikhao सब कुछ देख सकता है। असल में:", "Your phone will warn that Dikhao can see everything. In practice:"))
            Body(t("• सिर्फ़ सिखाते या सीखते समय देखता है\n• लिखा हुआ, पासवर्ड और पैसे वाले ऐप नहीं देखता\n• आपकी जगह कभी बटन नहीं दबाता", "• It looks only while teaching or learning\n• It ignores what you type, passwords and money apps\n• It never presses anything for you"), Quiet)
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
        Body(t("जैसे रोज़ करते हैं, वैसे ही कीजिए। गलती से कुछ और खुल जाए तो भी चलेगा।", "Do it the way you always do. It is fine if you open something by accident."), Quiet)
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
        }
        TextButton({ details = !details }) {
            Body(if (details) t("जानकारी छिपाएँ", "Hide details") else t("क्या भेजा जाएगा?", "Review what will be sent"), Teal)
        }
        if (details) Text(page.preview, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Thinking() = PageFrame(actions = { Second(t("रद्द करें", "Cancel")) { Dikhao.cancel() } }) {
    Spacer(Modifier.size(80.dp))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp), Alignment.CenterHorizontally) {
        Mark(140.dp, breathing = true)
        Text(t("समझ रही हूँ कि आपने क्या किया…", "Working out what you did…"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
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
    var details by remember { mutableStateOf(false) }
    val lesson = page.lesson
    val language = Dikhao.language
    PageFrame(actions = {
        Main(t("सही है, पाठ रखें", "Looks right, keep it")) { Dikhao.save(lesson); Dikhao.page = Page.Ready(lesson) }
        if (page.sent != null) Second(t("फिर से दिखाएँ", "Show it again")) { Dikhao.teach(lesson.app) } else Second(t("नहीं चाहिए", "No thanks")) { Dikhao.cancel() }
    }) {
        Text(if (page.sent != null) t("AI ने यह समझा", "This is what the AI understood") else t("किसी ने यह पाठ भेजा है", "Someone sent you this lesson"), style = MaterialTheme.typography.bodyLarge, color = Teal)
        Row(verticalAlignment = Alignment.CenterVertically) { AppIcon(lesson.app); Spacer(Modifier.width(14.dp)); Text(lesson.goal.inLanguage(language), style = MaterialTheme.typography.headlineMedium) }
        OnlyFor(lesson)
        lesson.steps.forEachIndexed { i, s -> Numbered(i + 1, s.say.inLanguage(language), s.why.inLanguage(language)) }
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
private fun Ready(lesson: Lesson) {
    var asking by remember { mutableStateOf(false) }
    PageFrame(actions = {
        Main(t("साथ में करें", "Do it together")) { Dikhao.practise(lesson, alone = false) }
        Second(t("खुद करके देखें", "Try it alone")) { Dikhao.practise(lesson, alone = true) }
    }) {
        Spacer(Modifier.size(12.dp)); AppIcon(lesson.app, 84.dp)
        Big(lesson.goal.inLanguage(Dikhao.language))
        Body(t("मैं ${lesson.appName} खोलूँगी। जहाँ गोला दिखे, वहाँ दबाइए। कुछ और खुल जाए तो घबराइए मत, मैं रास्ता बता दूँगी।", "I will open ${lesson.appName}. Press where you see the circle. If something else opens, don't worry, I will show you the way back."), Quiet)
        OnlyFor(lesson)
        Row(Modifier.fillMaxWidth().clickable { Dikhao.onlineHelp = !Dikhao.onlineHelp }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Body(t("ज़रूरत पर AI की मदद", "AI help when stuck"))
                Text(t("चालू करने पर पाठ और स्क्रीन के कुछ शब्द Gemini को भेजे जाएँगे। बंद रखने पर फ़ोन ही रास्ता दिखाएगा।", "Sends lesson cues and screen labels to Gemini. Leave off for offline guidance."), style = MaterialTheme.typography.bodyMedium, color = Quiet)
            }
            androidx.compose.material3.Switch(checked = Dikhao.onlineHelp, onCheckedChange = null)
        }
        val context = LocalContext.current
        if (lesson.person == null) TextButton({ Dikhao.send(lesson, context) }) { Text(t("दूसरे फ़ोन पर भेजें", "Send to another phone"), style = MaterialTheme.typography.bodyLarge) }
        TextButton({ if (asking) Dikhao.delete(lesson) else asking = true }) { Text(if (asking) t("पक्का हटाएँ? फिर से दबाइए", "Sure? Press again to delete") else t("यह पाठ हटाएँ", "Delete this lesson"), style = MaterialTheme.typography.bodyMedium, color = Quiet) }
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
        if (page.alone && page.hints > 0) Body(t("इस बार ${page.hints} बार मदद ली।", "You used help ${page.hints} time(s) this time."), Quiet)
    }
}
