package com.example.navigation

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class NavToolkitRecipe(
    val id: String,
    val label: String,
    val description: String,
    val steps: List<SmartNavStep>,
)

data class NavUseCaseToolkit(
    val id: String,
    val name: String,
    val category: String,
    val appPackageHint: String,
    val appDisplayName: String,
    val description: String,
    val tags: List<String>,
    val recipes: List<NavToolkitRecipe>,
)

/**
 * Dedicated first-class **WhatsApp Navigation & Messaging Toolkit**.
 * Executes complete WhatsApp tasks in a single tool call (`smart_navigate` / `whatsapp_action`).
 */
object WhatsAppToolkit {

    const val PACKAGE_NAME = "com.whatsapp"
    const val PACKAGE_BUSINESS = "com.whatsapp.w4b"

    /** Pure JVM sanitizer returning digits only for `wa.me` direct chat links. */
    fun sanitizePhoneDigits(rawPhone: String): String =
        rawPhone.filter { it.isDigit() }

    /** Builds a zero-friction `https://wa.me/...` deep link for 1-step messaging. */
    fun buildDirectChatUrl(phone: String, message: String = ""): String {
        val digits = sanitizePhoneDigits(phone)
        val encodedMsg = java.net.URLEncoder.encode(message.trim(), "UTF-8").replace("+", "%20")
        return when {
            digits.isNotEmpty() && encodedMsg.isNotEmpty() -> "https://wa.me/$digits?text=$encodedMsg"
            digits.isNotEmpty() -> "https://wa.me/$digits"
            encodedMsg.isNotEmpty() -> "https://wa.me/?text=$encodedMsg"
            else -> "https://wa.me/"
        }
    }

    /** Compiles any WhatsApp action (`send_message`, `direct_link`, `search`, `unread`, `status`, `calls`, `quick_reply`, `archived`, `communities`, `chat_info`, `attach`, `camera`) into a single [SmartNavPlan]. */
    fun buildPlan(
        action: String,
        contact: String = "",
        phone: String = "",
        message: String = "",
        query: String = "",
    ): SmartNavPlan {
        val act = action.trim().lowercase()
        val steps = when (act) {
            "direct_link", "wa_me", "link" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_URL, target = buildDirectChatUrl(phone, message)),
                SmartNavStep(SmartNavOp.WAIT_FOR, target = "Message", timeoutMs = 4500L, optional = true),
            ) + if (message.isNotBlank()) listOf(
                SmartNavStep(SmartNavOp.PRESS_ENTER, optional = true),
            ) else emptyList()

            "send_message", "send", "message", "msg" -> when {
                phone.isNotBlank() -> listOf(
                    SmartNavStep(SmartNavOp.OPEN_URL, target = buildDirectChatUrl(phone, message)),
                    SmartNavStep(SmartNavOp.WAIT_FOR, target = "Send", timeoutMs = 4500L, optional = true),
                    SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Send", optional = true),
                )
                contact.isNotBlank() -> listOf(
                    SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                    SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true),
                    SmartNavStep(SmartNavOp.SMART_SEARCH, text = contact, submit = false, clearFirst = true),
                    SmartNavStep(SmartNavOp.TAP_ELEMENT, target = contact),
                    SmartNavStep(SmartNavOp.TYPE_TEXT, target = "Message", text = message, submit = true),
                )
                else -> listOf(
                    SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                    SmartNavStep(SmartNavOp.TYPE_TEXT, target = "Message", text = message, submit = true),
                )
            }

            "quick_reply", "reply" -> listOf(
                SmartNavStep(SmartNavOp.TYPE_TEXT, target = "Message", text = message, submit = true),
            )

            "search", "search_chats" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.SMART_SEARCH, text = query.ifBlank { contact }, submit = true, clearFirst = true),
            )

            "unread", "unread_chats" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Unread"),
            )

            "status", "updates" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Updates"),
            )

            "calls", "call_log" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Calls"),
            )

            "call_contact", "voice_call" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.SMART_SEARCH, text = contact, submit = false),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = contact),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Voice call"),
            )

            "video_call" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.SMART_SEARCH, text = contact, submit = false),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = contact),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Video call"),
            )

            "communities" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Communities"),
            )

            "archived" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.SCROLL_UNTIL, target = "Archived", direction = "UP", maxScrolls = 3),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Archived"),
            )

            "attach", "attachment" -> listOf(
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Attach"),
            )

            "camera" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "Camera"),
            )

            "chat_info" -> listOf(
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "More options"),
                SmartNavStep(SmartNavOp.TAP_ELEMENT, target = "View contact", optional = true),
            )

            "open_business" -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_BUSINESS),
            )

            else -> listOf(
                SmartNavStep(SmartNavOp.OPEN_APP, target = PACKAGE_NAME),
            )
        }
        return SmartNavPlan(goal = "WhatsApp: $act", steps = steps, returnFullState = true)
    }

    fun toNavArgs(
        action: String,
        contact: String = "",
        phone: String = "",
        message: String = "",
        query: String = "",
    ): JSONObject {
        val plan = buildPlan(action, contact, phone, message, query)
        val arr = JSONArray()
        for (s in plan.steps) {
            arr.put(
                JSONObject()
                    .put("op", s.op.name.lowercase())
                    .put("target", s.target)
                    .put("text", s.text)
                    .put("direction", s.direction)
                    .put("submit", s.submit)
                    .put("clearFirst", s.clearFirst)
                    .put("optional", s.optional)
                    .put("maxScrolls", s.maxScrolls),
            )
        }
        return JSONObject()
            .put("goal", plan.goal)
            .put("steps", arr)
            .put("returnState", true)
    }

    fun buildToolkitEntry(): NavUseCaseToolkit = NavUseCaseToolkit(
        id = "navtk.whatsapp",
        name = "WhatsApp Messenger",
        category = "Messaging",
        appPackageHint = PACKAGE_NAME,
        appDisplayName = "WhatsApp",
        description = "Complete 1-tool WhatsApp automation: direct wa.me links, send messages, reply, unread filter, Updates, Calls, Video Call, Archived, Communities & Attach.",
        tags = listOf("whatsapp", "wa", "chat", "message", "call", "video", "status", "unread", "reply"),
        recipes = listOf(
            NavToolkitRecipe("wa.send", "Send Message", "Open WhatsApp, find contact, type & send.", buildPlan("send_message", contact = "Contact", message = "Hi!").steps),
            NavToolkitRecipe("wa.direct", "Direct wa.me Chat", "Open chat directly by phone number.", buildPlan("direct_link", phone = "1234567890", message = "Hello").steps),
            NavToolkitRecipe("wa.unread", "Open Unread Chats", "Filter to unread conversations.", buildPlan("unread").steps),
            NavToolkitRecipe("wa.reply", "Quick Reply", "Type & send inside active chat.", buildPlan("quick_reply", message = "On my way!").steps),
            NavToolkitRecipe("wa.search", "Search Chats", "Find messages or contacts fast.", buildPlan("search", query = "meeting").steps),
            NavToolkitRecipe("wa.status", "Updates & Status", "Switch to Updates tab.", buildPlan("status").steps),
            NavToolkitRecipe("wa.calls", "Calls Log", "Switch to Calls tab.", buildPlan("calls").steps),
            NavToolkitRecipe("wa.voice_call", "Voice Call", "Start a WhatsApp voice call.", buildPlan("call_contact", contact = "Contact").steps),
            NavToolkitRecipe("wa.video_call", "Video Call", "Start a WhatsApp video call.", buildPlan("video_call", contact = "Contact").steps),
            NavToolkitRecipe("wa.communities", "Communities", "Browse Communities tab.", buildPlan("communities").steps),
            NavToolkitRecipe("wa.archived", "Archived Chats", "Jump to Archived folder.", buildPlan("archived").steps),
            NavToolkitRecipe("wa.camera", "Quick Camera", "Open WhatsApp camera.", buildPlan("camera").steps),
            NavToolkitRecipe("wa.attach", "Attach Media", "Open attach picker in chat.", buildPlan("attach").steps),
            NavToolkitRecipe("wa.business", "WhatsApp Business", "Launch WhatsApp Business.", buildPlan("open_business").steps),
        ),
    )
}

/**
 * **125+ Purpose-Built Navigation Toolkits** for real-world apps & workflows,
 * including the flagship **WhatsApp Messenger Toolkit**.
 * Every toolkit bundles executable single-tool [SmartNavStep] recipes ready for `smart_navigate`.
 */
object NavigationToolkitsCatalog {

    private data class SeedSpec(
        val slug: String,
        val name: String,
        val category: String,
        val pkg: String,
        val appName: String,
        val primaryTab: String,
        val secondaryTab: String,
        val searchHint: String,
        val tags: List<String>,
    )

    private val seeds: List<SeedSpec> = listOf(
        // Messaging & Social (18)
        SeedSpec("telegram", "Telegram", "Messaging", "org.telegram.messenger", "Telegram", "Saved Messages", "Contacts", "Search", listOf("chat", "channel", "bot")),
        SeedSpec("instagram", "Instagram", "Social", "com.instagram.android", "Instagram", "Reels", "Messages", "Search", listOf("dm", "stories", "reels", "posts")),
        SeedSpec("x_twitter", "X / Twitter", "Social", "com.twitter.android", "X", "Notifications", "Messages", "Search", listOf("tweet", "feed", "dm")),
        SeedSpec("threads", "Threads", "Social", "com.instagram.barcelona", "Threads", "Activity", "Profile", "Search", listOf("posts", "replies")),
        SeedSpec("snapchat", "Snapchat", "Social", "com.snapchat.android", "Snapchat", "Chat", "Stories", "Search", listOf("snap", "camera", "friends")),
        SeedSpec("facebook", "Facebook", "Social", "com.facebook.katana", "Facebook", "Marketplace", "Notifications", "Search", listOf("feed", "groups")),
        SeedSpec("messenger", "Messenger", "Messaging", "com.facebook.orca", "Messenger", "Chats", "People", "Search", listOf("dm", "call")),
        SeedSpec("discord", "Discord", "Messaging", "com.discord", "Discord", "Notifications", "You", "Find", listOf("server", "voice", "channel")),
        SeedSpec("slack", "Slack", "Work", "com.Slack", "Slack", "DMs", "Activity", "Jump to", listOf("team", "channel", "work")),
        SeedSpec("signal", "Signal", "Messaging", "org.thoughtcrime.securesms", "Signal", "Chats", "Calls", "Search", listOf("privacy", "encrypted")),
        SeedSpec("reddit", "Reddit", "Social", "com.reddit.frontpage", "Reddit", "Inbox", "Communities", "Search", listOf("thread", "subreddit")),
        SeedSpec("linkedin", "LinkedIn", "Work", "com.linkedin.android", "LinkedIn", "Jobs", "Messaging", "Search", listOf("career", "network")),
        SeedSpec("tiktok", "TikTok", "Social", "com.zhiliaoapp.musically", "TikTok", "Inbox", "Profile", "Search", listOf("video", "fyp")),
        SeedSpec("pinterest", "Pinterest", "Social", "com.pinterest", "Pinterest", "Saved", "Create", "Search", listOf("pins", "boards")),
        SeedSpec("tumblr", "Tumblr", "Social", "com.tumblr", "Tumblr", "Activity", "Account", "Search", listOf("blog", "reblog")),
        SeedSpec("wechat", "WeChat", "Messaging", "com.tencent.mm", "WeChat", "Chats", "Discover", "Search", listOf("chat", "pay")),
        SeedSpec("line", "LINE", "Messaging", "jp.naver.line.android", "LINE", "Chats", "Home", "Search", listOf("stickers", "call")),
        SeedSpec("sms", "SMS Messages", "Messaging", "com.google.android.apps.messaging", "Messages", "Unread", "Archived", "Search", listOf("text", "otp", "sms")),

        // Video, Music & Media (16)
        SeedSpec("youtube", "YouTube", "Media", "com.google.android.youtube", "YouTube", "Subscriptions", "Shorts", "Search YouTube", listOf("video", "watch", "shorts")),
        SeedSpec("yt_music", "YouTube Music", "Media", "com.google.android.apps.youtube.music", "YT Music", "Library", "Samples", "Search", listOf("songs", "playlist")),
        SeedSpec("spotify", "Spotify", "Media", "com.spotify.music", "Spotify", "Your Library", "Home", "Search", listOf("music", "podcast", "play")),
        SeedSpec("netflix", "Netflix", "Media", "com.netflix.mediaclient", "Netflix", "My List", "Downloads", "Search", listOf("movies", "series")),
        SeedSpec("prime_video", "Prime Video", "Media", "com.amazon.avod.thirdpartyclient", "Prime Video", "Downloads", "My Stuff", "Search", listOf("stream", "movies")),
        SeedSpec("disney", "Disney+", "Media", "com.disney.disneyplus", "Disney+", "Watchlist", "Downloads", "Search", listOf("stream", "shows")),
        SeedSpec("twitch", "Twitch", "Media", "tv.twitch.android.app", "Twitch", "Following", "Browse", "Search", listOf("live", "stream")),
        SeedSpec("soundcloud", "SoundCloud", "Media", "com.soundcloud.android", "SoundCloud", "Library", "Feed", "Search", listOf("audio", "tracks")),
        SeedSpec("apple_music", "Apple Music", "Media", "com.apple.android.music", "Apple Music", "Library", "Listen Now", "Search", listOf("music", "album")),
        SeedSpec("vlc", "VLC Player", "Media", "org.videolan.vlc", "VLC", "Video", "Audio", "Search", listOf("local", "player")),
        SeedSpec("pocket_casts", "Podcasts", "Media", "au.com.shiftyjelly.pocketcasts", "Podcasts", "Podcasts", "Up Next", "Search", listOf("episodes", "audio")),
        SeedSpec("hotstar", "Hotstar", "Media", "in.startv.hotstar", "Hotstar", "Sports", "My Space", "Search", listOf("cricket", "shows")),
        SeedSpec("jiocinema", "JioCinema", "Media", "com.jio.media.ondemand", "JioCinema", "Sports", "Movies", "Search", listOf("stream", "cricket")),
        SeedSpec("audible", "Audible", "Media", "com.audible.application", "Audible", "Library", "Discover", "Search", listOf("audiobook", "read")),
        SeedSpec("gallery", "Gallery / Photos", "Media", "com.google.android.apps.photos", "Photos", "Library", "Albums", "Search", listOf("images", "camera")),
        SeedSpec("camera", "Camera Control", "Media", "com.android.camera", "Camera", "Video", "Portrait", "Settings", listOf("photo", "selfie")),

        // Browsers, Email & Productivity (20)
        SeedSpec("chrome", "Chrome Browser", "Browser", "com.android.chrome", "Chrome", "Tabs", "Bookmarks", "Search or type", listOf("web", "url", "tab")),
        SeedSpec("brave", "Brave Browser", "Browser", "com.brave.browser", "Brave", "Tabs", "Bookmarks", "Search", listOf("privacy", "web")),
        SeedSpec("firefox", "Firefox", "Browser", "org.mozilla.firefox", "Firefox", "Tabs", "History", "Search", listOf("web", "bookmarks")),
        SeedSpec("edge", "Microsoft Edge", "Browser", "com.microsoft.emmx", "Edge", "Tabs", "Favorites", "Search", listOf("web", "browser")),
        SeedSpec("duckduckgo", "DuckDuckGo", "Browser", "com.duckduckgo.mobile.android", "DuckDuckGo", "Bookmarks", "Tabs", "Search", listOf("private", "search")),
        SeedSpec("gmail", "Gmail", "Work", "com.google.android.gm", "Gmail", "Compose", "Starred", "Search in mail", listOf("email", "inbox", "reply")),
        SeedSpec("outlook", "Outlook Mail", "Work", "com.microsoft.office.outlook", "Outlook", "Calendar", "New mail", "Search", listOf("email", "work")),
        SeedSpec("docs", "Google Docs", "Work", "com.google.android.apps.docs.editors.docs", "Docs", "Starred", "New document", "Search", listOf("write", "document")),
        SeedSpec("sheets", "Google Sheets", "Work", "com.google.android.apps.docs.editors.sheets", "Sheets", "Starred", "New spreadsheet", "Search", listOf("table", "excel")),
        SeedSpec("slides", "Google Slides", "Work", "com.google.android.apps.docs.editors.slides", "Slides", "Starred", "New presentation", "Search", listOf("deck", "slides")),
        SeedSpec("drive", "Google Drive", "Work", "com.google.android.apps.docs", "Drive", "Files", "Shared", "Search in Drive", listOf("cloud", "files")),
        SeedSpec("notion", "Notion", "Work", "notion.id", "Notion", "Inbox", "Favorites", "Search", listOf("notes", "wiki", "tasks")),
        SeedSpec("obsidian", "Obsidian", "Work", "md.obsidian", "Obsidian", "Search", "Graph", "Search", listOf("markdown", "notes")),
        SeedSpec("keep", "Google Keep", "Work", "com.google.android.keep", "Keep", "Notes", "Reminders", "Search your notes", listOf("notes", "list")),
        SeedSpec("todoist", "Todoist", "Work", "com.todoist", "Todoist", "Today", "Inbox", "Search", listOf("todo", "tasks")),
        SeedSpec("calendar", "Google Calendar", "Work", "com.google.android.calendar", "Calendar", "Schedule", "New event", "Search", listOf("meeting", "event")),
        SeedSpec("zoom", "Zoom", "Work", "us.zoom.videomeetings", "Zoom", "Meetings", "Join", "Search", listOf("video", "call")),
        SeedSpec("teams", "Microsoft Teams", "Work", "com.microsoft.teams", "Teams", "Chat", "Calendar", "Search", listOf("work", "meeting")),
        SeedSpec("meet", "Google Meet", "Work", "com.google.android.apps.tachyon", "Meet", "New", "Meetings", "Search", listOf("call", "video")),
        SeedSpec("pdf_reader", "PDF Reader", "Work", "com.adobe.reader", "Adobe Acrobat", "Recent", "Starred", "Search", listOf("pdf", "docs")),

        // Coding, Dev & AI (12)
        SeedSpec("github", "GitHub", "Dev", "com.github.android", "GitHub", "Notifications", "Repositories", "Search", listOf("git", "pr", "issues")),
        SeedSpec("gitlab", "GitLab", "Dev", "com.gitlab.mobile", "GitLab", "Merge Requests", "Projects", "Search", listOf("ci", "repo")),
        SeedSpec("termux", "Termux Terminal", "Dev", "com.termux", "Termux", "Session", "Keyboard", "Search", listOf("shell", "linux")),
        SeedSpec("chatgpt", "ChatGPT App", "AI", "com.openai.chatgpt", "ChatGPT", "New chat", "Voice", "Message", listOf("ai", "prompt")),
        SeedSpec("gemini", "Gemini App", "AI", "com.google.android.apps.bard", "Gemini", "Chat", "Live", "Ask Gemini", listOf("ai", "prompt")),
        SeedSpec("claude", "Claude App", "AI", "com.anthropic.claude", "Claude", "New chat", "Projects", "Message", listOf("ai", "prompt")),
        SeedSpec("perplexity", "Perplexity", "AI", "ai.perplexity.app.android", "Perplexity", "Discover", "Library", "Ask anything", listOf("search", "ai")),
        SeedSpec("vscode_web", "Code Sandbox", "Dev", "com.android.chrome", "Chrome", "Tabs", "Bookmarks", "Search", listOf("code", "editor")),
        SeedSpec("stackoverflow", "Stack Overflow", "Dev", "com.stackexchange.marvin", "Stack Exchange", "Inbox", "Questions", "Search", listOf("debug", "answers")),
        SeedSpec("postman_api", "API Inspector", "Dev", "com.android.chrome", "Chrome", "Tabs", "History", "Search", listOf("http", "json")),
        SeedSpec("figma", "Figma", "Design", "com.figma.mirror", "Figma", "Recent", "Drafts", "Search", listOf("ui", "design")),
        SeedSpec("canva", "Canva", "Design", "com.canva.editor", "Canva", "Projects", "Templates", "Search", listOf("poster", "design")),

        // Shopping, Food & Travel (16)
        SeedSpec("amazon", "Amazon", "Shopping", "com.amazon.mShop.android.shopping", "Amazon", "Cart", "Orders", "Search Amazon", listOf("shop", "buy", "order")),
        SeedSpec("flipkart", "Flipkart", "Shopping", "com.flipkart.android", "Flipkart", "Cart", "Orders", "Search for products", listOf("shop", "deal")),
        SeedSpec("myntra", "Myntra", "Shopping", "com.myntra.android", "Myntra", "Wishlist", "Bag", "Search", listOf("fashion", "shop")),
        SeedSpec("ebay", "eBay", "Shopping", "com.ebay.mobile", "eBay", "Watchlist", "Selling", "Search on eBay", listOf("auction", "shop")),
        SeedSpec("uber", "Uber Rides", "Travel", "com.ubercab", "Uber", "Services", "Activity", "Where to?", listOf("ride", "cab", "trip")),
        SeedSpec("ola", "Ola Cabs", "Travel", "com.olacabs.customer", "Ola", "Your Rides", "Offers", "Search destination", listOf("cab", "auto")),
        SeedSpec("zomato", "Zomato", "Food", "com.application.zomato", "Zomato", "Delivery", "Dining", "Search", listOf("food", "order")),
        SeedSpec("swiggy", "Swiggy", "Food", "in.swiggy.android", "Swiggy", "Food", "Instamart", "Search", listOf("food", "grocery")),
        SeedSpec("doordash", "DoorDash", "Food", "com.dd.doordash", "DoorDash", "Browse", "Orders", "Search", listOf("food", "delivery")),
        SeedSpec("maps", "Google Maps", "Travel", "com.google.android.apps.maps", "Maps", "Saved", "Contribute", "Search here", listOf("nav", "directions", "gps")),
        SeedSpec("waze", "Waze", "Travel", "com.waze", "Waze", "Saved", "Reports", "Where to?", listOf("traffic", "drive")),
        SeedSpec("airbnb", "Airbnb", "Travel", "com.airbnb.android", "Airbnb", "Trips", "Wishlists", "Where to?", listOf("hotel", "stay")),
        SeedSpec("booking", "Booking.com", "Travel", "com.booking", "Booking.com", "Bookings", "Saved", "Search", listOf("hotel", "flight")),
        SeedSpec("flightradar", "Flight Tracker", "Travel", "com.flightradar24free", "Flightradar24", "Nearby", "Search", "Search", listOf("flights", "plane")),
        SeedSpec("blinkit", "Blinkit", "Shopping", "com.grofers.customerapp", "Blinkit", "Categories", "Cart", "Search", listOf("grocery", "fast")),
        SeedSpec("zepto", "Zepto", "Shopping", "com.zeptoconsumerapp", "Zepto", "Categories", "Cart", "Search", listOf("grocery", "instant")),

        // System Settings & Utilities (24)
        SeedSpec("settings_main", "Android Settings", "System", "com.android.settings", "Settings", "Network & internet", "Battery", "Search settings", listOf("system", "config")),
        SeedSpec("wifi", "Wi-Fi Control", "System", "com.android.settings", "Settings", "Internet", "Wi-Fi", "Search settings", listOf("network", "wifi")),
        SeedSpec("bluetooth", "Bluetooth Devices", "System", "com.android.settings", "Settings", "Connected devices", "Bluetooth", "Search settings", listOf("audio", "pair")),
        SeedSpec("battery", "Battery Saver", "System", "com.android.settings", "Settings", "Battery", "Battery Saver", "Search settings", listOf("power", "charge")),
        SeedSpec("display", "Display & Dark Mode", "System", "com.android.settings", "Settings", "Display", "Dark theme", "Search settings", listOf("brightness", "theme")),
        SeedSpec("sound", "Sound & Vibration", "System", "com.android.settings", "Settings", "Sound & vibration", "Volume", "Search settings", listOf("mute", "ringtone")),
        SeedSpec("storage", "Storage Cleanup", "System", "com.android.settings", "Settings", "Storage", "Free up space", "Search settings", listOf("disk", "space")),
        SeedSpec("apps_mgr", "App Manager", "System", "com.android.settings", "Settings", "Apps", "See all apps", "Search apps", listOf("uninstall", "cache")),
        SeedSpec("permissions", "App Permissions", "System", "com.android.settings", "Settings", "Privacy", "Permission manager", "Search settings", listOf("privacy", "mic")),
        SeedSpec("notifications", "Notifications Hub", "System", "com.android.settings", "Settings", "Notifications", "App notifications", "Search settings", listOf("alerts", "dnd")),
        SeedSpec("hotspot", "Hotspot & Tether", "System", "com.android.settings", "Settings", "Hotspot & tethering", "Wi-Fi hotspot", "Search settings", listOf("tether", "data")),
        SeedSpec("accessibility", "Accessibility Setup", "System", "com.android.settings", "Settings", "Accessibility", "Aurora", "Search settings", listOf("a11y", "service")),
        SeedSpec("location", "GPS / Location", "System", "com.android.settings", "Settings", "Location", "App location permissions", "Search settings", listOf("gps", "maps")),
        SeedSpec("security", "Security & Lock", "System", "com.android.settings", "Settings", "Security & privacy", "Device unlock", "Search settings", listOf("lock", "pin")),
        SeedSpec("clock", "Clock & Alarms", "Utility", "com.google.android.deskclock", "Clock", "Alarm", "Timer", "Search", listOf("wake", "stopwatch")),
        SeedSpec("calculator", "Calculator", "Utility", "com.google.android.calculator", "Calculator", "History", "Scientific", "Search", listOf("math", "calc")),
        SeedSpec("contacts", "Contacts", "Utility", "com.google.android.contacts", "Contacts", "Favorites", "Fix & manage", "Search contacts", listOf("people", "number")),
        SeedSpec("dialer", "Phone Dialer", "Utility", "com.google.android.dialer", "Phone", "Recents", "Keypad", "Search contacts", listOf("call", "phone")),
        SeedSpec("files", "Files Manager", "Utility", "com.google.android.apps.nbu.files", "Files", "Downloads", "Clean", "Search", listOf("folders", "apk")),
        SeedSpec("playstore", "Play Store", "Utility", "com.android.vending", "Play Store", "Manage apps & device", "Updates available", "Search apps", listOf("install", "update")),
        SeedSpec("translate", "Google Translate", "Utility", "com.google.android.apps.translate", "Translate", "Conversation", "Camera", "Enter text", listOf("language", "voice")),
        SeedSpec("weather", "Weather", "Utility", "com.google.android.apps.weather", "Weather", "Today", "Weekly", "Search", listOf("forecast", "rain")),
        SeedSpec("recorder", "Voice Recorder", "Utility", "com.google.android.apps.recorder", "Recorder", "Record", "Transcript", "Search", listOf("audio", "notes")),
        SeedSpec("scanner", "QR / Doc Scanner", "Utility", "com.google.android.apps.docs", "Drive", "Scan", "Files", "Search", listOf("qr", "scan")),

        // Gaming, Chess, Fitness & Finance (18)
        SeedSpec("chesscom", "Chess.com", "Games", "com.chess", "Chess", "Play", "Puzzles", "Search", listOf("chess", "blitz", "board")),
        SeedSpec("lichess", "Lichess", "Games", "org.lichess.mobileapp", "lichess", "Play", "Puzzles", "Search", listOf("chess", "tactics")),
        SeedSpec("play_games", "Play Games", "Games", "com.google.android.play.games", "Play Games", "Library", "Profile", "Search", listOf("scores", "gaming")),
        SeedSpec("steam", "Steam Mobile", "Games", "com.valvesoftware.android.steam.community", "Steam", "Store", "Library", "Search", listOf("pc", "games")),
        SeedSpec("roblox", "Roblox", "Games", "com.roblox.client", "Roblox", "Discover", "Avatar", "Search", listOf("game", "play")),
        SeedSpec("minecraft", "Minecraft", "Games", "com.mojang.minecraftpe", "Minecraft", "Play", "Settings", "Search", listOf("blocks", "craft")),
        SeedSpec("duolingo", "Duolingo", "Learning", "com.duolingo", "Duolingo", "Practice", "Leaderboard", "Search", listOf("language", "streak")),
        SeedSpec("coursera", "Coursera", "Learning", "org.coursera.android", "Coursera", "My Learning", "Explore", "Search", listOf("courses", "study")),
        SeedSpec("kindle", "Kindle Reader", "Learning", "com.amazon.kindle", "Kindle", "Library", "Home", "Search", listOf("books", "read")),
        SeedSpec("khan", "Khan Academy", "Learning", "org.khanacademy.android", "Khan Academy", "Bookmarks", "Explore", "Search", listOf("math", "learn")),
        SeedSpec("strava", "Strava", "Health", "com.strava", "Strava", "Record", "You", "Search", listOf("run", "cycle")),
        SeedSpec("fit", "Google Fit", "Health", "com.google.android.apps.fitness", "Fit", "Journal", "Browse", "Search", listOf("steps", "workout")),
        SeedSpec("samsung_health", "Health Tracker", "Health", "com.sec.android.app.shealth", "Samsung Health", "Together", "Fitness", "Search", listOf("steps", "sleep")),
        SeedSpec("paypal", "PayPal", "Finance", "com.paypal.android.p2pmobile", "PayPal", "Payments", "Activity", "Search", listOf("wallet", "money")),
        SeedSpec("gpay", "Google Pay", "Finance", "com.google.android.apps.nbu.paisa.user", "GPay", "Pay", "Transaction history", "Search", listOf("upi", "pay")),
        SeedSpec("phonepe", "PhonePe", "Finance", "com.phonepe.app", "PhonePe", "History", "To Mobile Number", "Search", listOf("upi", "pay")),
        SeedSpec("tradingview", "TradingView", "Finance", "com.tradingview.tradingviewapp", "TradingView", "Watchlist", "Chart", "Symbol search", listOf("stocks", "crypto")),
        SeedSpec("news", "Google News", "Media", "com.google.android.apps.magazines", "Google News", "Headlines", "Following", "Search", listOf("news", "daily")),
    )

    val allToolkits: List<NavUseCaseToolkit> by lazy {
        val out = ArrayList<NavUseCaseToolkit>(seeds.size + 1)
        out += WhatsAppToolkit.buildToolkitEntry()
        for (s in seeds) {
            out += NavUseCaseToolkit(
                id = "navtk.${s.slug}",
                name = s.name,
                category = s.category,
                appPackageHint = s.pkg,
                appDisplayName = s.appName,
                description = "Single-tool navigation for ${s.name}: open, dismiss popups, jump to ${s.primaryTab} / ${s.secondaryTab}, smart search & scroll-find.",
                tags = s.tags + listOf(s.slug, s.name.lowercase(), s.category.lowercase()),
                recipes = listOf(
                    NavToolkitRecipe(
                        id = "${s.slug}.open",
                        label = "Launch ${s.appName}",
                        description = "Open ${s.appName} and clear popups.",
                        steps = listOf(
                            SmartNavStep(SmartNavOp.OPEN_APP, target = s.pkg),
                            SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true),
                        ),
                    ),
                    NavToolkitRecipe(
                        id = "${s.slug}.primary",
                        label = "Open ${s.primaryTab}",
                        description = "Jump straight to ${s.primaryTab}.",
                        steps = listOf(
                            SmartNavStep(SmartNavOp.OPEN_APP, target = s.pkg),
                            SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true),
                            SmartNavStep(SmartNavOp.SCROLL_UNTIL, target = s.primaryTab, maxScrolls = 4),
                            SmartNavStep(SmartNavOp.TAP_ELEMENT, target = s.primaryTab),
                        ),
                    ),
                    NavToolkitRecipe(
                        id = "${s.slug}.secondary",
                        label = "Open ${s.secondaryTab}",
                        description = "Jump straight to ${s.secondaryTab}.",
                        steps = listOf(
                            SmartNavStep(SmartNavOp.OPEN_APP, target = s.pkg),
                            SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true),
                            SmartNavStep(SmartNavOp.SCROLL_UNTIL, target = s.secondaryTab, maxScrolls = 4),
                            SmartNavStep(SmartNavOp.TAP_ELEMENT, target = s.secondaryTab),
                        ),
                    ),
                    NavToolkitRecipe(
                        id = "${s.slug}.search",
                        label = "Smart Search",
                        description = "Open ${s.appName} & search (${s.searchHint}).",
                        steps = listOf(
                            SmartNavStep(SmartNavOp.OPEN_APP, target = s.pkg),
                            SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true),
                            SmartNavStep(SmartNavOp.SMART_SEARCH, text = s.searchHint, submit = true, clearFirst = true),
                        ),
                    ),
                ),
            )
        }
        out
    }

    val totalToolkitCount: Int get() = allToolkits.size // 1 + 124 = 125 use-case navigation toolkits!
    val totalRecipeCount: Int get() = allToolkits.sumOf { it.recipes.size }

    fun categories(): List<String> = listOf("All") + allToolkits.map { it.category }.distinct().sorted()

    fun resolveToolkit(idOrName: String): NavUseCaseToolkit? {
        val q = idOrName.trim().lowercase()
        return allToolkits.firstOrNull { it.id.equals(q, true) || it.name.equals(q, true) || it.appDisplayName.equals(q, true) }
    }

    fun search(query: String, category: String? = null, limit: Int = 20): List<NavUseCaseToolkit> {
        val cat = category?.trim().orEmpty()
        val pool = if (cat.isNotEmpty() && !cat.equals("All", true)) {
            allToolkits.filter { it.category.equals(cat, true) }
        } else allToolkits
        val q = query.trim().lowercase()
        if (q.isEmpty()) return pool.take(limit)
        return pool.mapNotNull { tk ->
            val hay = "${tk.id} ${tk.name} ${tk.category} ${tk.appDisplayName} ${tk.tags.joinToString(" ")}".lowercase()
            val score = when {
                tk.name.equals(q, true) || tk.id.endsWith(".$q") -> 20
                tk.name.lowercase().startsWith(q) -> 12
                tk.tags.any { it.equals(q, true) } -> 10
                hay.contains(q) -> 5
                else -> 0
            }
            if (score > 0) tk to score else null
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    fun buildRecipeArgs(toolkit: NavUseCaseToolkit, recipe: NavToolkitRecipe, customText: String = ""): JSONObject {
        val arr = JSONArray()
        for (s in recipe.steps) {
            val effectiveText = if (customText.isNotBlank() && s.op in setOf(SmartNavOp.SMART_SEARCH, SmartNavOp.TYPE_TEXT)) customText else s.text
            val effectiveTarget = if (customText.isNotBlank() && s.op == SmartNavOp.SCROLL_UNTIL && recipe.id.endsWith(".search")) customText else s.target
            arr.put(
                JSONObject()
                    .put("op", s.op.name.lowercase())
                    .put("target", effectiveTarget)
                    .put("text", effectiveText)
                    .put("direction", s.direction)
                    .put("submit", s.submit)
                    .put("clearFirst", s.clearFirst)
                    .put("maxScrolls", s.maxScrolls)
                    .put("optional", s.optional),
            )
        }
        return JSONObject()
            .put("goal", "${toolkit.name}: ${recipe.label}")
            .put("steps", arr)
            .put("returnState", true)
    }
}
