package `in`.dikhao.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }
    private fun check(name: String, text: Color, behind: Color, atLeast: Float) = contrast(text, behind).let { assertTrue("$name is only $it", it >= atLeast) }

    @Test fun everythingCanBeReadByDayAndByNight() = listOf("day" to Day, "night" to Night).forEach { (look, p) ->
        // The page where the bands of light behind it are strongest.
        val lit = p.marigold.copy(alpha = 0.16f).compositeOver(p.cream)
        for ((where, behind) in listOf("page" to p.cream, "light" to lit, "card" to p.card, "panel" to p.mint)) {
            check("$look text on $where", p.ink, behind, 7f)
            check("$look quiet text on $where", p.quiet, behind, 4.5f)
            check("$look teal on $where", p.teal, behind, 4.5f)
            check("$look delete on $where", p.alert, behind, 4.5f)
        }
        check("$look button", p.onTeal, p.teal, 4.5f)
        check("$look delete button", p.onAlert, p.alert, 4.5f)
        check("$look dark card", Color.White, p.deep, 7f)
    }
}
