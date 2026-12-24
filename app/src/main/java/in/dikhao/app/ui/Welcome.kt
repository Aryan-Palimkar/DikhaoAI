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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch

@Composable
internal fun Welcome() {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var language by rememberSaveable { mutableStateOf(Dikhao.language) }
    fun say(hi: String, en: String) = if (language == "hi") hi else en
    val pages = listOf(
        say("एक बार दिखाइए", "Show it once") to
            say("जिस ऐप में काम करना है, उसे चुनें। घर का कोई सदस्य उसमें एक बार काम करके दिखाए।",
                "Pick an app and show someone how to do a task on their own phone."),
        say("गोले के साथ सीखिए", "Follow the circle") to
            say("दिखाओ सही बटन पर गोला बनाता है और बोलकर बताता है। हर बटन आप खुद दबाते हैं।",
                "Dikhao circles the next button and reads each step aloud. You make every tap."),
        say("अब खुद करके देखिए", "Try it on your own") to
            say("जब मन करे, पाठ फिर खोलें। बिना संकेत के कोशिश करें। मदद के लिए ? दबाएँ।",
                "Come back to your lesson anytime. Try without hints and tap the question mark if you get stuck.")
    )
    fun go(i: Int) { scope.launch { pager.animateScrollToPage(i) } }
    fun finish() {
        Dikhao.choose(language)
        Dikhao.page = Page.Home
    }
    BackHandler(pager.currentPage > 0) { go(pager.currentPage - 1) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        val short = maxHeight < 500.dp
        val art = (maxHeight * 0.48f).coerceIn(150.dp, 385.dp)
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mark(32.dp)
                Spacer(Modifier.width(8.dp))
                Text(say("दिखाओ", "Dikhao"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                OtherLanguage(say("English", "हिन्दी")) { language = say("en", "hi") }
                TextButton(::finish, Modifier.heightIn(min = 48.dp)) { Text(say("छोड़ें", "Skip"), color = Quiet, style = MaterialTheme.typography.titleMedium) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    LessonArt(i, Modifier.widthIn(max = art).fillMaxWidth())
                    Spacer(Modifier.height(if (short) 10.dp else 27.dp))
                    Text(pages[i].first, style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.semantics { heading() }, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(pages[i].second, style = MaterialTheme.typography.bodyLarge,
                        color = Quiet, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 335.dp))
                }
            }
            if (!short) Row(Modifier.fillMaxWidth().padding(bottom = 26.dp, top = 8.dp)
                .semantics { contentDescription = say("पन्ना ${pager.currentPage+1} / 3", "Page ${pager.currentPage+1} of 3") },
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                repeat(3) { i ->
                    val selected = pager.currentPage == i
                    Box(Modifier.size(if (selected) 22.dp else 7.dp, 7.dp).background(if (selected) Teal else Quiet.copy(alpha = .32f), CircleShape))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pager.currentPage > 0) RoundAction(Symbol.Back, say("पीछे", "Back")) { go(pager.currentPage - 1) }
                Box(Modifier.weight(1f)) {
                    Main(if (pager.currentPage == pages.lastIndex) say("शुरू करें", "Get started") else say("आगे", "Next")) {
                        if (pager.currentPage == pages.lastIndex) finish() else go(pager.currentPage + 1)
                    }
                }
            }
        }
    }
}
