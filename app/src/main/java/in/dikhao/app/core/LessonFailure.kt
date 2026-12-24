package `in`.dikhao.app.core

/** A rejected recording needs a new demonstration. Other failures keep it available for a manual retry. */
enum class LessonFailure {
    Shorter, Usb, Network, Limit, Busy, Unclear;

    companion object {
        fun from(status: Int, usb: Boolean) = when (status) {
            400, 413, 422 -> Shorter
            0 -> if (usb) Usb else Network
            429 -> Limit
            200 -> Unclear
            else -> Busy
        }
    }
}
