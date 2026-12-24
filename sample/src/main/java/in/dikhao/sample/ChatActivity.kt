package `in`.dikhao.sample

import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupWindow
import android.widget.TextView

/** One screen that behaves like an ordinary chat app. Everybody in it is made up, and nothing leaves the phone. */
class ChatActivity : ComponentActivity() {
    private val people = listOf("Meena", "Asha", "Ramesh", "Sunita", "Farida", "Joseph", "Kavita", "Lata", "Imran", "Nisha", "Omar", "Sunita Rao", "Deepa", "Gopal", "Harish", "Pooja")
    private val photos = listOf("1 May" to "#00665D", "2 May" to "#FFA000", "3 May" to "#7A4E00", "4 May" to "#3F51B5", "5 May" to "#AD1457", "6 May" to "#558B2F")
    private val messages = people.associateWith { mutableListOf("Hello") }.toMutableMap()
    /** How long a photo stays. Pressing the button goes round, and the choice is kept only for this photo. */
    private var stays = 0
    private val stay = listOf(R.string.keep_in_chat, R.string.allow_replay, R.string.view_once)
    private var goBack: () -> Unit = {}
    private val dp get() = resources.displayMetrics.density
    private fun px(n: Int) = (n * dp).toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Someone has sent her such a photo before, so a chat that shows one proves nothing.
        messages.getValue("Sunita") += getString(R.string.sent_once)
        onBackPressedDispatcher.addCallback(this) { goBack() }
        chats()
    }

    private fun page(back: () -> Unit, build: LinearLayout.() -> Unit) {
        goBack = back
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); fitsSystemWindows = true; build() })
    }

    private fun words(text: String, size: Float = 18f, color: Int = Color.BLACK) = TextView(this).apply { this.text = text; textSize = size; setTextColor(color); setPadding(px(12), px(10), px(12), px(10)) }

    private fun icon(symbol: String, name: Int, press: () -> Unit) = words("", 22f, Color.WHITE).apply {
        contentDescription = getString(name); gravity = Gravity.CENTER; isClickable = true
        // Drawn, not written, so that only the description names it, as with real icons.
        background = object : GradientDrawable() {
            override fun draw(c: android.graphics.Canvas) { super.draw(c); val p = android.graphics.Paint(1).apply { color = Color.WHITE; textSize = 20 * dp; textAlign = android.graphics.Paint.Align.CENTER }; c.drawText(symbol, bounds.exactCenterX(), bounds.exactCenterY() + 7 * dp, p) }
        }.apply { shape = GradientDrawable.OVAL; setColor(getColor(R.color.bar)) }
        setOnClickListener { press() }
    }

    private fun LinearLayout.bar(title: String, back: Boolean, vararg icons: View) = addView(LinearLayout(context).apply {
        setBackgroundColor(getColor(R.color.bar)); gravity = Gravity.CENTER_VERTICAL
        if (back) addView(icon("←", R.string.back) { goBack() }, px(48), px(56))
        addView(words(title, 20f, Color.WHITE), LinearLayout.LayoutParams(0, px(56), 1f).also { gravity = Gravity.CENTER_VERTICAL })
        icons.forEach { addView(it, px(52), px(56)) }
    })

    private fun rows(size: Int, view: (Int) -> View) = object : BaseAdapter() {
        override fun getCount() = size
        override fun getItem(i: Int) = i
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup) = view(i)
    }

    private fun person(name: String, below: String, ticked: Boolean? = null) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(px(12), px(8), px(12), px(8))
        addView(words(name.take(1), 20f, Color.WHITE).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(getColor(R.color.bar)) } }, px(44), px(44))
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(words(name)); addView(words(below, 14f, Color.GRAY).apply { setPadding(px(12), 0, 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (ticked != null) { isSelected = ticked; addView(words(if (ticked) "✓" else "", 22f, getColor(R.color.bar)), px(44), -2) }
    }

    private fun chats() = page({ finish() }) {
        bar(getString(R.string.chats), false, icon("⌕", R.string.search) {}, icon("+", R.string.new_chat) {})
        addView(ListView(context).apply {
            adapter = rows(people.size) { person(people[it], messages.getValue(people[it]).last()) }
            setOnItemClickListener { _, _, i, _ -> chat(people[i]) }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun chat(name: String): Unit = page({ chats() }) {
        bar(name, true, icon("✆", R.string.call) {})
        addView(ListView(context).apply {
            divider = null
            adapter = rows(messages.getValue(name).size) { words(messages.getValue(name)[it]).apply { gravity = Gravity.END } }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        lateinit var send: View
        val box = EditText(context).apply { hint = getString(R.string.message); textSize = 18f }
        send = icon("➤", R.string.send) { messages.getValue(name) += box.text.toString(); chat(name) }.apply { visibility = View.INVISIBLE }
        box.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) { send.visibility = if (s.isEmpty()) View.INVISIBLE else View.VISIBLE }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(px(8), px(4), px(8), px(4))
            addView(box, LinearLayout.LayoutParams(0, px(56), 1f))
            addView(icon("⊕", R.string.attach) { menu(this, name) }, px(52), px(52))
            addView(send, px(52), px(52))
        })
    }

    private fun menu(under: View, name: String) {
        lateinit var pop: PopupWindow
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 16 * dp; setStroke(px(1), Color.LTGRAY) }
            for (what in listOf(R.string.document, R.string.gallery, R.string.location)) addView(words(getString(what), 20f).apply { isClickable = true; setPadding(px(24), px(16), px(80), px(16)); setOnClickListener { pop.dismiss(); if (what != R.string.location) gallery(name) } })
        }
        pop = PopupWindow(list, -2, -2, true).apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); elevation = 8 * dp; showAsDropDown(under, px(60), -px(260)) }
    }

    private fun gallery(name: String) = page({ chat(name) }) {
        bar(getString(R.string.recent), true)
        addView(GridView(context).apply {
            numColumns = 3; verticalSpacing = px(4); horizontalSpacing = px(4)
            adapter = rows(photos.size) { i -> View(context).apply { contentDescription = getString(R.string.photo_from, photos[i].first); setBackgroundColor(Color.parseColor(photos[i].second)); layoutParams = android.widget.AbsListView.LayoutParams(-1, px(130)) } }
            setOnItemClickListener { _, _, i, _ -> stays = 0; preview(name, i, listOf(name)) }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun preview(from: String, photo: Int, to: List<String>): Unit = page({ gallery(from) }) {
        bar("", true, icon("⌗", R.string.crop) {})
        addView(View(context).apply { setBackgroundColor(Color.parseColor(photos[photo].second)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(EditText(context).apply { hint = getString(R.string.caption); textSize = 18f })
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(px(12), px(8), px(12), px(8))
            addView(words(to.joinToString(", ")).apply { background = GradientDrawable().apply { setColor(0xFFE1EFEB.toInt()); cornerRadius = 20 * dp } })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(icon("${stays + 1}", stay[stays]) { stays = (stays + 1) % stay.size; preview(from, photo, to) }, px(52), px(52))
            addView(icon("+", R.string.add_people) { more(from, photo, to.toSet()) }, px(52), px(52))
            addView(icon("➤", R.string.send) { for (p in to) messages.getValue(p) += getString(if (stays == 2) R.string.sent_once else R.string.sent_photo); chat(from) }, px(60), px(60))
        })
    }

    private fun more(from: String, photo: Int, to: Set<String>): Unit = page({ preview(from, photo, to.toList()) }) {
        bar(getString(R.string.send_to), true, icon("✓", R.string.done) { if (to.isNotEmpty()) preview(from, photo, to.toList()) })
        addView(ListView(context).apply {
            adapter = rows(people.size) { person(people[it], "", people[it] in to) }
            setOnItemClickListener { _, _, i, _ -> more(from, photo, if (people[i] in to) to - people[i] else to + people[i]) }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }
}
