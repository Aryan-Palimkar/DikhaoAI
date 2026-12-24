package `in`.dikhao.app.core

/**
 * Button words that everyday apps share. Some apps, such as Instagram, keep their own words where they cannot be read, and then
 * every button would be hidden as private. None of these can tell anything about a person, so they may be sent from any app.
 */
object CommonWords {
    private const val ENGLISH = """
        OK|Done|Next|Back|Go back|Navigate up|Close|Cancel|Dismiss|Skip|Continue|Confirm|Yes|No|Not now|Later|Maybe later|Got it|Retry|Try again|Allow|Don't allow|Turn on|Turn off|Learn more|See all|See more|Show more|Show less|View all|Apply|Reset|Clear|Clear all|Undo|Redo|Refresh|Select|Select all|Deselect all|Selected|
        Home|Search|Explore|Discover|Menu|More|More options|Options|Settings|Settings and privacy|Settings and activity|Profile|Your profile|Account|Accounts|Edit profile|Notifications|Activity|Help|Help and feedback|Feedback|About|Privacy|Language|Theme|Dark mode|Sign in|Sign out|Log in|Log out|
        Add|Create|New|Edit|Save|Saved|Delete|Remove|Rename|Move|Move to|Copy|Copy link|Paste|Cut|Share|Share to|Send|Send to|Sent|Forward|Reply|Reply all|Download|Upload|Print|Archive|Unarchive|Pin|Unpin|Mute|Unmute|Block|Report|Hide|Star|Starred|Bookmark|Report spam|Snooze|Snoozed|Mark as read|Mark as unread|Mark as important|
        Camera|Open camera|Take photo|Take picture|Shutter|Capture|Record|Record video|Stop recording|Gallery|Open gallery|Recents|Recent|Albums|Photo|Photos|Video|Videos|Photo or video|Photos and videos|Photo library|Image|Album|GIF|Sticker|Stickers|Emoji|Effects|Filters|Filter|Crop|Rotate|Draw|Text|Add text|Add a caption|Add a caption...|Add caption|Caption|Write a caption|Write a caption...|Flash|Flash on|Flash off|Flip camera|Switch camera|Front camera|Retake|Boomerang|Layout|Timer|HD|
        View once|View twice|View photo|View video|View once photo|View once is on|View once is off|Set to view once|Allow replay|Keep in chat|Replay|One time|Once|Tap to view|Photo sent|Video sent|Delivered|Seen|Opened|Active now|Active today|Online|Typing...|New messages|
        Chats|Chat|New chat|New message|New group|Group|Groups|Community|Communities|Calls|Updates|Status|My status|Channels|Message|Messages|Message...|Message requests|Requests|Direct|Direct messages|Inbox|Type a message|Write a message|Attach|Attach file|Attachment|Attachments|Document|Contact|Location|Send location|Voice message|Voice note|Microphone|Voice call|Video call|Audio call|Call|End call|Answer|Decline|Speaker|Keypad|Voicemail|Disappearing messages|Vanish mode|
        Reels|Reel|Story|Stories|Your story|Add to story|Close friends|Post|Posts|New post|New reel|New story|Live|Feed|Following|Followers|Follow|Follow back|Unfollow|For you|Like|Liked|Unlike|Like post|Dislike|Comment|Comments|Add a comment|Add a comment...|Repost|Tag people|Add location|Add music|Audience|Share post|Insights|Save post|
        Compose|Compose email|New email|To|Cc|Bcc|Add Cc/Bcc|From|Subject|Primary|Social|Promotions|All mail|All inboxes|Important|Scheduled|Drafts|Draft|Outbox|Spam|Trash|Bin|Mail|Meet|Labels|Label|Schedule send|Discard|Discard draft|Save draft|Insert from Drive|Confidential mode|Search in mail|Search in emails|Open navigation drawer|Unsubscribe|
        Library|Subscriptions|Subscribe|Shorts|Watch later|Playlist|Playlists|Play|Pause|Previous|Stop|Full screen|Exit full screen|Captions|Quality|Playback speed|Autoplay|Queue|Shuffle|Repeat|Cast|Lyrics|Your library|Downloads|History|
        Directions|Start|Your location|Choose destination|Search here|Nearby|Restaurants|Petrol|Groceries|Driving|Walking|Transit|Two-wheeler|Layers|Recentre|Re-center|Go now|Contribute|You|
        Cart|Add to cart|Categories|Orders|Your orders|Wishlist|Wish list|Track order|Sort|Sort by|Price|Rating|Reviews|Size|Colour|Color|Quantity|Book|Book now|Tickets|Offers|
        File|Files|Folder|Folders|New folder|Open|Open with|Details|View|Zoom|Info|Today|Tomorrow|Yesterday|Date|Time|Name|First name|Last name|Phone|Email|Address|Notes|Note|Title|Description|Create new|Create contact|Favourites|Favorites|Scan|Scan QR code|QR code|Link|Links|Invite|Invite friends|Participants|Join|Leave|Host|Meeting|New meeting
    """
    private const val HINDI = """
        ठीक है|हो गया|आगे|आगे बढ़ें|अगला|पीछे|वापस जाएँ|वापस जाएं|बंद करें|रद्द करें|छोड़ें|जारी रखें|पुष्टि करें|हाँ|हां|नहीं|अभी नहीं|बाद में|समझ गए|फिर से कोशिश करें|अनुमति दें|चालू करें|बंद करें|ज़्यादा जानें|और देखें|सभी देखें|लागू करें|रीसेट करें|साफ़ करें|चुनें|सभी चुनें|
        होम|खोजें|सर्च करें|एक्सप्लोर करें|मेन्यू|मेनू|और|ज़्यादा विकल्प|और विकल्प|विकल्प|सेटिंग|सेटिंग्स|प्रोफ़ाइल|खाता|सूचनाएँ|सूचनाएं|नोटिफ़िकेशन|मदद|सहायता|गोपनीयता|प्राइवेसी|भाषा|साइन इन करें|लॉग इन करें|
        जोड़ें|बनाएँ|बनाएं|नया|बदलाव करें|संपादित करें|एडिट करें|सेव करें|सहेजें|मिटाएँ|मिटाएं|हटाएँ|हटाएं|डिलीट करें|कॉपी करें|पेस्ट करें|शेयर करें|साझा करें|भेजें|फ़ॉरवर्ड करें|जवाब दें|सभी को जवाब दें|डाउनलोड करें|अपलोड करें|संग्रहित करें|पिन करें|म्यूट करें|ब्लॉक करें|रिपोर्ट करें|
        कैमरा|फ़ोटो लें|फोटो लें|रिकॉर्ड करें|गैलरी|हाल ही के|एल्बम|फ़ोटो|फोटो|वीडियो|फ़ोटो और वीडियो|स्टिकर|इमोजी|फ़िल्टर|काटें|टेक्स्ट|कैप्शन जोड़ें|कैप्शन जोड़ें...|फ़्लैश|कैमरा बदलें|एक बार देखें|एक बार देखने के लिए|फ़ोटो देखें|चैट में रखें|
        चैट|चैट्स|नई चैट|नया मैसेज|नया समूह|नया ग्रुप|ग्रुप|कॉल|कॉल्स|अपडेट्स|स्टेटस|संदेश|मैसेज|मैसेज...|इनबॉक्स|संदेश लिखें|अटैच करें|दस्तावेज़|डॉक्यूमेंट|संपर्क|कॉन्टैक्ट|लोकेशन|वॉइस मैसेज|वॉइस कॉल|वीडियो कॉल|ऑडियो|
        रील|रील्स|स्टोरी|आपकी स्टोरी|पोस्ट|नई पोस्ट|फ़ॉलो करें|फ़ॉलोअर|पसंद करें|लाइक करें|कमेंट करें|कमेंट|टिप्पणी करें|
        लिखें|ईमेल लिखें|प्रति|विषय|प्राइमरी|सोशल|प्रमोशन|सभी मेल|तारांकित|ड्राफ़्ट|स्पैम|ट्रैश|मेल|खारिज करें|
        चलाएँ|चलाएं|रोकें|सदस्यता लें|लाइब्रेरी|शॉर्ट्स|दिशा-निर्देश|शुरू करें|आपकी जगह|फ़ाइल|फ़ाइलें|फ़ोल्डर|नाम|पहला नाम|फ़ोन|ईमेल|पता|तारीख|समय
    """
    /** How screen readers are told what kind of thing it is. A name in the gap still gets hidden. */
    private val KINDS = listOf("%s, tab", "%s, button", "%s, selected", "%s button", "%s tab", "%s icon", "%s बटन", "%s टैब")

    val all: List<String> = (ENGLISH + "|" + HINDI).split('|').map { it.trim() }.filter { it.isNotEmpty() }.distinct() + KINDS
}

/**
 * What the app's makers call a button that has no name we may send, such as "row_thread_composer_button_camera". It was written when the app
 * was built, so it says nothing about the person using it. Only used when it says what the button does, and never for a row in a list,
 * because which person was chosen has to stay with the phone.
 */
fun makersName(id: String, role: Role): String? {
    if (role == Role.ITEM || role == Role.KEY) return null
    val words = id.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase().split('_', '-', '.', ':').filter { it.isNotEmpty() }
    if (words.any { it in ABOUT_SOMEONE } || words.none { it in DOES }) return null
    val said = words.filter { it !in NOISE && it.any(Char::isLetter) && it.length <= 14 }.takeLast(4)
    return if (said.isEmpty()) null else "(" + said.joinToString(" ") + ")"
}

private val ABOUT_SOMEONE = setOf("user", "username", "name", "title", "contact", "person", "people", "avatar", "sender", "recipient", "subject", "snippet", "container", "item", "bubble", "participant", "member", "friend", "header")
private val NOISE = setOf("row", "fragment", "id", "btn", "button", "view", "layout", "image", "imageview", "icon", "ig", "wds", "main", "the")
private val DOES = setOf(
    "camera", "gallery", "photo", "photos", "picker", "send", "attach", "attachment", "emoji", "sticker", "stickers", "gif", "mic", "microphone", "voice", "video", "audio", "call",
    "search", "compose", "composer", "back", "close", "cancel", "done", "next", "save", "share", "like", "comment", "reply", "forward", "archive", "delete", "settings", "menu",
    "more", "overflow", "options", "add", "create", "new", "edit", "shutter", "capture", "record", "flash", "flip", "once", "replay", "toggle", "switch", "home", "inbox", "direct",
    "play", "pause", "skip", "download", "upload", "filter", "sort", "crop", "caption", "refresh", "feed", "reels", "clips", "explore", "profile", "story", "status", "chats", "calls", "tab", "fab",
)
