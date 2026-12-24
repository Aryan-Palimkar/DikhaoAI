package `in`.dikhao.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/** Original line illustrations. Parse once per page, draw at the available width. */
@Composable
internal fun LessonArt(page: Int, modifier: Modifier = Modifier) {
    val illustration = remember(page) { Story(page) }
    Canvas(modifier.aspectRatio(340f / 260f)) {
        scale(size.width / 340f, pivot = Offset.Zero) { with(illustration) { paint() } }
    }
}

private class Story(private val page: Int) {
    private val ink = Color(0xFF142C25)
    private val pale = Color(0xFFE2F6D4)
    private val paper = Color(0xFFFFFCF4)
    private val green = Color(0xFF4AA479)
    private val lime = Color(0xFFB5EB79)
    private val peach = Color(0xFFFFD3AA)
    private val gold = Color(0xFFFFAB45)
    private val paths = mutableMapOf<String, Path>()
    private fun DrawScope.line(data: String, fill: Color? = null, width: Float = 2f, edge: Color = ink) {
        val p = paths.getOrPut(data) { PathParser().parsePathString(data).toPath() }
        if (fill != null) drawPath(p, fill)
        if (width > 0) drawPath(p, edge, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    private fun DrawScope.dot(x: Int, y: Int, r: Float, c: Color = ink) =
        drawCircle(c, r, Offset(x.toFloat(), y.toFloat()))

    fun DrawScope.paint() {
        line("M35 160C22 82 94 14 181 20S324 88 307 173Q295 234 223 238L111 238Q49 235 35 160Z", pale, 0f)
        line("M28 237H312", width = 1.5f, edge = green)
        when (page) {
            0 -> together()
            1 -> listen()
            else -> independent()
        }
    }

    private fun DrawScope.spark(x: Float, y: Float) = translate(x, y) {
        line("M0 -11Q1 -1 9 0Q1 1 0 11Q-1 1 -9 0Q-1 -1 0 -11Z", gold, 1.5f)
    }

    // A learner with round glasses, a bun and a striped sari. The same character returns on page three.
    private fun DrawScope.learner() {
        line("M58 237L62 183Q66 158 100 148L132 147Q159 150 172 177L187 237Z", green)
        line("M84 155Q119 193 165 208L177 237H139Q96 213 68 168Q73 160 84 155Z", lime)
        line("M80 159Q110 195 165 216M96 237L94 222M147 169L154 191", width = 1.6f)
        line("M94 151Q106 144 101 124L131 125L130 149L139 154Q123 179 94 151Z", peach)
        line("M112 131Q119 152 130 151V132Z", ink)
        dot(80, 94, 19f)
        line("M68 84Q80 77 90 90M64 91Q78 82 86 93", width = 1.5f, edge = pale)
        line("M102 133C66 111 79 57 116 58Q152 56 151 97L119 132Z", ink)
        line("M101 117C86 103 95 93 105 102Q114 100 119 77Q129 88 148 86L150 105L155 113L149 115Q147 143 128 141Q113 140 108 130", peach)
        line("M93 89Q97 68 115 67M99 91Q102 74 114 73M124 68Q135 78 146 78", width = 1.7f, edge = pale)
        line("M101 105L105 110M127 122Q134 127 139 121M109 100L117 104M136 104H141", width = 1.6f)
        for (x in listOf(126,149)) {
            dot(x, 105, 10.7f)
            dot(x, 105, 9f, paper)
            dot(x + 2, 106, 2f)
        }
        dot(137, 93, 2.5f, Color(0xFFB94520))
        dot(103, 119, 5f)
        dot(103, 119, 3.5f, gold)
    }

    private fun DrawScope.together() {
        line("M194 146C180 126 199 111 195 85C189 43 257 20 262 84C265 116 306 114 287 166Z", ink)
        line("M190 233L188 160Q190 134 217 128L248 127Q282 131 286 175L294 237H191Z", paper)
        line("M209 130Q225 122 223 103L243 95L246 129Q234 151 209 130Z", peach)
        line("M202 78Q202 111 216 115Q231 119 241 100Q255 97 251 88Q248 83 241 90Q223 86 218 65Q214 76 202 78Z", peach)
        dot(209, 88, 2f); dot(227, 88, 2f)
        line("M216 89L213 96H217M216 103Q222 105 226 99M221 80Q226 77 231 81", width = 1.6f)
        line("M197 139Q216 171 259 139M268 164L271 195M202 61Q211 45 235 48", width = 1.7f, edge = green)
        learner()
        line("M164 151L196 142Q201 140 203 147L217 202Q219 207 213 209L181 217Q175 218 174 212L159 158Q158 153 164 151Z", ink)
        dot(169, 159, 4f, pale)
        line("M101 210L132 211L165 188Q174 180 180 186L185 205L158 237H99Z", peach)
        line("M67 188Q51 232 77 237H128L125 207L91 205L93 195", green)
        line("M270 197L230 184L212 164Q206 159 188 165Q181 169 189 172L201 171L206 179L200 177Q192 175 194 182L202 195Q208 200 218 200L250 224", peach)
        line("M281 164Q305 199 287 224Q277 240 253 230L235 220L248 188L267 193", paper)
        line("M158 132L146 122M169 128L165 111M181 128L187 116", width = 3f, edge = green)
        spark(60f,57f); spark(285f,94f)
    }

    private fun DrawScope.listen() {
        line("M124 237Q104 237 104 216V57Q104 37 124 37H212Q232 37 232 57V216Q232 237 212 237Z", ink)
        line("M126 230Q111 230 111 215V58Q111 44 126 44H210Q225 44 225 58V215Q225 230 210 230Z", paper, 0f)
        line("M154 52H182", width = 5f)
        line("M130 74H182M130 84H155", width = 5f, edge = green)
        for (i in 0..2) for (j in 0..2) dot(135+33*i, 113+33*j, 11f, if (i == 1 && j == 1) green else pale)
        drawCircle(gold, 22f, Offset(168f,146f), style = Stroke(4f))
        line("M56 110Q39 110 39 93V71Q39 57 56 57H106Q122 57 122 71V93Q122 110 106 110H99L102 124L80 110Z", lime)
        line("M56 80V88M65 73V95M74 68V100M83 78V90M92 73V95M101 81V87", width = 3.6f)
        line("M213 237Q198 221 182 216L161 208C151 202 158 193 168 195L185 198L162 155C157 144 169 139 175 147L194 173Q196 164 207 169Q211 159 222 164Q228 157 237 165L254 184Q266 199 273 221L277 237Z", peach)
        line("M194 173L202 185M207 169L215 180M222 164L228 172", width = 1.8f)
        line("M238 237L268 212Q275 208 281 216L296 237Z", green)
        line("M245 107L266 96M247 121L276 120M244 133L261 141", width = 3f, edge = green)
        spark(263f,57f); spark(71f,175f)
    }

    private fun DrawScope.independent() {
        translate(44f,0f) { learner() }
        line("M175 228L205 208L223 181L247 195L231 237H171Z", green)
        line("M216 199L214 170L221 148L238 152L244 181L232 209Z", peach)
        line("M212 182L221 124Q222 118 228 119L260 125Q266 126 264 132L254 191Q253 197 246 196L217 190Q211 189 212 182Z", ink)
        dot(230,131,4f,pale)
        line("M233 201L249 185L255 168Q255 160 248 162L244 170L237 170L230 177L224 178L216 190L196 211L170 205L154 229L176 237H206Z", peach)
        line("M244 170L239 180M230 177L227 184M110 187Q96 217 115 232Q121 237 135 237H179L187 204L140 195", green)
        line("M236 95C204 95 195 82 195 62C195 42 211 29 237 29C266 29 280 43 280 62Q280 96 243 95L223 110L225 95Z", paper)
        line("M218 61L231 74L254 50", width = 7f, edge = green)
        line("M78 235Q75 190 54 170Q85 171 85 215Q84 168 102 154Q113 180 90 216L89 236Z", lime)
        line("M58 208H105L99 237H65Z", paper)
        spark(80f,94f); spark(288f,154f)
    }
}
