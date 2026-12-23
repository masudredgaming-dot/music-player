package com.masud.musicplayer

/** Real screen or action that a guide row can open. Mapped to real code in GuideActivity. */
enum class GuideAction {
    NONE,
    OPEN_NOW_PLAYING,
    OPEN_LIBRARY,
    OPEN_PLAYLISTS,
    OPEN_HOME,
    OPEN_SETTINGS,
    OPEN_SOUND_SCREEN,
    OPEN_SOUND_SHEET,
    OPEN_DESIGN_STUDIO,
    OPEN_DOWNLOAD,
    OPEN_SLEEP_DIALOG,
    OPEN_QUEUE,
    OPEN_UNFAV,
    OPEN_FAVORITES,
    OPEN_PERMISSIONS,
    OPEN_UPDATES,
    OPEN_STATS,
    OPEN_SEARCH
}

/** Animated demo styles drawn in code by [GuideDemoView]. */
enum class GuideDemo {
    EQ, RING, SWITCH, SPECTRUM, DOWNLOAD, PROGRESS, SPHERE, PLAY_MORPH, THEME_SWATCH,
    SLIDE_CARD, SEARCH, CLEAN_TEXT, SLEEP_MOON, FAVORITE, UNFAV, QUEUE, PLAYLIST,
    BACKUP, UPDATE, HAPTIC, WIDGET, NOTIFICATION, CROSSFADE, SHUFFLE, REFRESH, FOLDER,
    PERMISSION
}

data class GuideFeature(
    val id: String,
    val group: String,
    val nameBn: String,
    val nameEn: String,
    val whatBn: String,
    val howBn: String,
    val demo: GuideDemo,
    val iconRes: Int,
    val action: GuideAction = GuideAction.NONE,
    val actionLabel: String = "দেখাও"
)

/**
 * The local content for the Bengali Feature Guide (v2.6).
 * Every line here matches real code in this app. Update the lists each release.
 */
object GuideData {

    const val APP_VERSION = "3.0.0"

    val groups: List<String> = listOf(
        "নতুন (v3.0.0)",
        "গান ও লাইব্রেরি",
        "প্লেব্যাক",
        "সাউন্ড",
        "ডাউনলোড",
        "ডিজাইন ও অ্যানিমেশন",
        "আপডেট, উইজেট ও সিস্টেম"
    )

    val whatsNew: List<String> = listOf(
        "নতুন আধুনিক অ্যাপ আইকন: গাঢ় গোলাপি-বেগুনি-নীল-সোনালি রিংয়ের ভিতরে সাদা গানের নোট, গভীর অন্ধকার টাইলের উপরে। অ্যান্ড্রয়েড ১৩+ এ thematic আইকনেও কাজ করে, আর চালুর সময়ের স্প্ল্যাশ চিহ্নও একই রকম।",
        "নতুন Listening Stats স্ক্রিন: মোট শোনার সময়, বাজানো গানের সংখ্যা, টপ ৫ শিল্পী, অ্যালবাম ও গান, ৭ দিনের বার চার্ট আর ৩০ দিনের মোট। সব তথ্য ফোনেই থাকে, Reset করা যায়।",
        "লম্বা গানের (১০ মিনিট বা বেশি) জন্য Resume memory: মিক্স বা পডকাস্ট যেখানে ছেড়েছেন সেখান থেকেই আবার শুরু হয়। সেটিংসে বন্ধ করা যায়, আর গানের মেনুতে 'Start from beginning' আছে।",
        "A-B repeat: Now Playing-এ A-B বাটনে চাপ দিয়ে আগে A তারপর B ঠিক করুন, গান ওই দুটোর মধ্যে লুপ হবে। আবার চাপ দিলে বন্ধ। সাধারণ seek ও next গান আগের মতোই কাজ করে।",
        "অ্যাপ আইকন চেপে ধরে রাখলে শর্টকাট: Play All, Shuffle All, Favorites, Downloads আর Search।",
        "Global Search: একটাই বক্সে গান, অ্যালবাম, শিল্পী, প্লেলিস্ট আর ফোল্ডার খোঁজা যায়। ফলাফল দলবদ্ধভাবে আসে, আর সাম্প্রতিক খোঁজা মনে রাখে।",
        "প্রতিটি গানের মেনুতে Play next ও Add to queue, লাইব্রেরিতে একাধিক গান বেছে Play next, Add to queue, প্লেলিস্ট, Favorites বা Unfav করা যায়। Queue-তে বাকি সময় দেখা যায় আর পুরো queue নতুন প্লেলিস্ট হিসেবে সেভ করা যায়।",
        "Batch downloads: একসাথে অনেকগুলো লিংক পেস্ট বা শেয়ার করুন। তারা ক্রম অনুযায়ী queue-তে যোগ হবে, প্রত্যেকের নিজের progress, cancel আর retry থাকবে।",
        "Sleep timer আপগ্রেড: ১০, ১৫, ৩০, ৪৫, ৬০, ৯০ মিনিট, End of current song, End of queue, fade out আর Now Playing-এ ছোট বাকি সময়ের চিপ।",
        "মোট ৮টি রঙিন থিম প্রিসেট (নতুন ৪টি: Galaxy Violet, Forest Mint, Candy Rose, Golden Amber) আর নতুন Animations সুইচ। বন্ধ করলে সব স্থির থাকে, তবু সুন্দর দেখায়।",
        "নতুন Downloads folder সেটিং: আগের Music+ থাকল, অথবা নতুন ডাউনলোডের জন্য অন্য ফোল্ডার বেছে নিন বা নাম বদলান।",
        "হোম স্ক্রিনে নতুন 'নতুন কী' কার্ড: আপডেটের পর একবার v3.0.0-এর নোটগুলো নম্বর দিয়ে দেখায়।",
        "বাগ ও এরর ঠিক: প্লেয়ার অবস্থা আরও নির্ভরযোগ্য, লক স্ক্রিনের progress ঠিক সময়ে হালনাগাদ, অ্যান্ড্রয়েড ১৩/১৪ নোটিফিকেশন আরও নিরাপদ, queue ও ডাউনলোডের ছোট সমস্যা ঠিক। আগের সব ফিচার আগের মতোই কাজ করে।",
        "সংস্করণ 3.0.0 (versionCode 23)। আগের সব ফিচার ও গাইড আগের মতোই কাজ করে, আর প্রতিটি APK একই ডিবাগ চাবিতে সই করা থাকে।"
    )

    private val legacyWhatsNew: List<String> = listOf(
        "ইন-অ্যাপ আপডেট সিস্টেম ঠিক করা হয়েছে: GitHub API কাজ না করলে Atom ফিড থেকে চেক হয়, চেক আটকে থাকলে সময়মতো ছেড়ে দেয়, আর ভুল হলে বাংলায় পরিষ্কার বার্তা দেখায়।",
        "নতুন 'সব আপডেট' স্ক্রিন: v2.6.0 থেকে পুরোনো সব রিলিজ, তারিখ, সাইজ, নম্বর দেওয়া নোট, 'আপনার ফোনে আছে' আর 'নতুন' ব্যাজ, Download APK ও Source ZIP বাটন একসাথে দেখা যায়।",
        "APK ডাউনলোডের পরে সাইজ, প্যাকেজ, ভার্সন আর সই যাচাই হয়। অনুমতি না থাকলে সেটিংস খোলে আর ফিরে এলে ইনস্টল নিজেই চলে। দরকারে 'ব্রাউজারে ডাউনলোড' কাজ করে।",
        "আরও রঙিন ডিজাইন: গোলাপি, বেগুনি, নীল আর সোনালি অ্যাকসেন্ট গ্রেডিয়েন্ট শিরোনাম, হোম কার্ড, বাটন, নেভিগেশন পিল আর সেটিংস কার্ডে।",
        "গান চললে Now Playing আরও সুন্দর: অ্যালবাম কভারের রঙে বদলানো গ্রেডিয়েন্ট স্টেজ, ভাসমান আলোর কণা, ঘূর্ণায়মান গ্লো রিং, ডিস্কে আলোর প্রতিফলন, জ্বলজ্বলে শিরোনাম, ঢেউ খেলানো সাউন্ড বার আর বেসের সাথে হালকা স্পন্দন। লো পাওয়ার মোডে সব স্থির ও হালকা থাকে।",
        "সংস্করণ 2.6.0 (versionCode 22)। আগের সব ফিচার ও গাইড আগের মতোই কাজ করে, আর প্রতিটি APK একই ডিবাগ চাবিতে সই করা থাকে।"
    )

    val features: List<GuideFeature> = listOf(
        GuideFeature(
            "songs", "গান ও লাইব্রেরি", "সব গান ও সার্চ", "Songs & Search",
            "ফোনের সব গান এক জায়গায় দেখুন, নাম-শিল্পী-অ্যালবাম দিয়ে খুঁজুন আর সাজান।",
            "লাইব্রেরি ট্যাবে Songs বেছে নিন, উপরের বক্সে লিখে সার্চ করুন, Sort চেপে সাজান।",
            GuideDemo.SEARCH, R.drawable.ic_library, GuideAction.OPEN_LIBRARY, "লাইব্রেরি খুলুন"
        ),
        GuideFeature(
            "groups", "গান ও লাইব্রেরি", "অ্যালবাম, শিল্পী ও ফোল্ডার", "Albums, Artists & Folders",
            "একই অ্যালবাম, শিল্পী বা ফোল্ডারের সব গান আলাদা করে দেখুন।",
            "লাইব্রেরি ট্যাবে Albums, Artists বা Folders ট্যাপ করুন, তারপর একটি গ্রুপে ট্যাপ করুন।",
            GuideDemo.PLAYLIST, R.drawable.ic_playlist, GuideAction.OPEN_LIBRARY, "লাইব্রেরি খুলুন"
        ),
        GuideFeature(
            "addmusic", "গান ও লাইব্রেরি", "অ্যাড মিউজিক ও Music+", "Add Music & Music+",
            "ফোন থেকে গান বেছে Music+ ফোল্ডারে কপি করুন, বা Music+ ফোল্ডার তৈরি করুন।",
            "লাইব্রেরি ট্যাবে + Add Music বা Music+ Folder বাটন ট্যাপ করুন।",
            GuideDemo.FOLDER, R.drawable.ic_add, GuideAction.OPEN_LIBRARY, "লাইব্রেরি খুলুন"
        ),
        GuideFeature(
            "cleantitle", "গান ও লাইব্রেরি", "নাম ও শিল্পী পরিষ্কার", "Clean Titles & Artists",
            "ফাইলের নাম থেকে _ দাগ, Official/Topic শব্দ আর Unknown artist নিজে থেকেই মুছে যায়।",
            "কিছু করতে হবে না। গান লোড হলেই সব স্ক্রিনে পরিষ্কার নাম দেখা যায়।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_music, GuideAction.OPEN_LIBRARY, "গান দেখুন"
        ),
        GuideFeature(
            "duplicates", "গান ও লাইব্রেরি", "ডুপ্লিকেট গান খোঁজা", "Find Duplicate Songs",
            "একই নাম আর একই দৈর্ঘ্যের একাধিক কপি খুঁজে বের করে।",
            "সেটিংসে Find duplicate songs ট্যাপ করুন, তারপর যেকোনো কপি ট্যাপ করে একবার চালান।",
            GuideDemo.SEARCH, R.drawable.ic_library, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "hidden", "গান ও লাইব্রেরি", "ফোল্ডার লুকানো", "Hidden Folders",
            "যে ফোল্ডারের গান লাইব্রেরিতে চান না, সেটি লুকিয়ে রাখুন।",
            "লাইব্রেরি > Folders-এ ফোল্ডারে চেপে ধরে Hide folder দিন। ফেরাতে সেটিংস > Hidden folders ব্যবহার করুন।",
            GuideDemo.FOLDER, R.drawable.ic_library, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "rescan", "গান ও লাইব্রেরি", "লাইব্রেরি রিস্ক্যান", "Rescan Library",
            "ফোনে নতুন যোগ করা গান খুঁজে লাইব্রেরিতে আনে।",
            "সেটিংসে Rescan library ট্যাপ করুন। নতুন গান এলে গানের সংখ্যা বাড়বে।",
            GuideDemo.REFRESH, R.drawable.ic_library, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "playpause", "প্লেব্যাক", "প্লে, পজ ও ট্র্যাক বদল", "Play, Pause & Track Change",
            "গান চালু, থামানো আর পরের বা আগের গানে যাওয়া।",
            "Now Playing-তে বড় গোল বাটন চাপুন, পাশের বাটনে আগের/পরের গান নিন। হেডসেটের বাটনও কাজ করে।",
            GuideDemo.PLAY_MORPH, R.drawable.ic_play, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "shuffle", "প্লেব্যাক", "শাফল ও রিপিট", "Shuffle & Repeat",
            "গান এলোমেলো করে বাজান, বা একটি/সব গান বারবার চালান।",
            "Now Playing-তে নিচের Shuffle আর Repeat আইকন ট্যাপ করুন। Repeat তিনবার ঘোরে: Off, All, One।",
            GuideDemo.SHUFFLE, R.drawable.ic_shuffle, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "queue", "প্লেব্যাক", "কিউ তালিকা", "Queue",
            "এখন কোন গান কোন ক্রমে বাজবে তা দেখুন আর বদলান।",
            "Now Playing-তে Queue আইকন ট্যাপ করুন। গান লম্বা চেপে Play next দিয়ে পরে চালাতে পারেন।",
            GuideDemo.QUEUE, R.drawable.ic_queue, GuideAction.OPEN_QUEUE, "কিউ খুলুন"
        ),
        GuideFeature(
            "seek", "প্লেব্যাক", "সিক বার ও সময় প্রিভিউ", "Seek Bar & Time Preview",
            "গানের যেকোনো জায়গায় লাফ দিতে পারেন, আঙুল তোলার আগেই সময় দেখা যায়।",
            "Now Playing-তে সিক বার ধরে ডান/বাঁয়ে টানুন। উপরে 'Jump to ...' লেখা দেখাবে।",
            GuideDemo.PROGRESS, R.drawable.ic_play, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "gestures", "প্লেব্যাক", "ডিস্কের অঙ্গভঙ্গি", "Disc Gestures",
            "ডিস্কে ট্যাপ, বাঁয়ে/ডানে টান আর নিচে টেনে বন্ধ করা।",
            "ডিস্কে ট্যাপ = প্লে/পজ, বাঁয়ে টান = পরের গান, ডানে টান = আগের গান, নিচে টান = Now Playing বন্ধ।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_play, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "sleep", "প্লেব্যাক", "স্লিপ টাইমার", "Sleep Timer",
            "নির্দিষ্ট সময় পরে গান নিজে থেকেই ধীরে কমে বন্ধ হয়ে যায়।",
            "সেটিংস > Sleep timer ট্যাপ করুন। 5, 30, 60 মিনিট বা নিজের সময় দিন; বন্ধ করতে Turn off দিন।",
            GuideDemo.SLEEP_MOON, R.drawable.ic_clock, GuideAction.OPEN_SLEEP_DIALOG, "টাইমার খুলুন"
        ),
        GuideFeature(
            "crossfade", "প্লেব্যাক", "ক্রসফেড ও গ্যাপলেস", "Crossfade & Gapless",
            "গান বদলের মাঝে মিশে যাওয়া শব্দ, বা ফাঁক ছাড়া একটানা বাজানো।",
            "সেটিংসে Crossfade বা Gapless সুইচ চালু করুন। একটি চালু করলে আরেকটি নিজে বন্ধ হয়।",
            GuideDemo.CROSSFADE, R.drawable.ic_repeat, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "favorites", "প্লেব্যাক", "প্রিয় গান", "Favorites",
            "পছন্দের গান হার্ট দিয়ে সেভ করে প্রিয় তালিকা থেকে চালান।",
            "Now Playing-তে হার্ট ট্যাপ করুন, বা হোমের Favorites ট্যাপ করে তালিকা দেখুন।",
            GuideDemo.FAVORITE, R.drawable.ic_heart, GuideAction.OPEN_FAVORITES, "প্রিয় তালিকা খুলুন"
        ),
        GuideFeature(
            "unfav", "প্লেব্যাক", "আনফেভ (ব্লক)", "Unfav (Blocked)",
            "যে গান নিজে থেকে চালাতে চান না, সেটি অটোপ্লে থেকে ব্লক করুন।",
            "গানের সারিতে Unfav আইকন ট্যাপ করুন, বা Now Playing-তে Block চাপুন। ব্লক গান শুধু নিজে ট্যাপ করলে একবার বাজে।",
            GuideDemo.UNFAV, R.drawable.ic_unfav, GuideAction.OPEN_UNFAV, "ব্লক তালিকা খুলুন"
        ),
        GuideFeature(
            "lyrics", "প্লেব্যাক", "লিরিক্স ও ট্যাগ এডিট", "Lyrics & Edit Tags",
            "গানের সাথে থাকা লিরিক্স দেখুন আর নাম-শিল্পী-অ্যালবাম এডিট করুন।",
            "Now Playing-তে More (...) ট্যাপ করে Lyrics বা Edit tags বেছে নিন। লিরিক্স .lrc ফাইল বা ট্যাগ থেকে আসে।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_edit, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "normalise", "সাউন্ড", "ভলিউম নরমালাইজার", "Volume Normalizer (ReplayGain)",
            "প্রতিটি গানের শব্দ সমান করে, যাতে হঠাৎ জোরে বা আস্তে না লাগে।",
            "Now Playing-তে Sound বাটনে ট্যাপ করে Normalizer চালু করুন। ReplayGain তথ্য থাকলে সেই অনুযায়ী শব্দ ঠিক হয়।",
            GuideDemo.EQ, R.drawable.ic_tune, GuideAction.OPEN_SOUND_SHEET, "সাউন্ড শিট খুলুন"
        ),
        GuideFeature(
            "eq", "সাউন্ড", "ইকুয়ালাইজার ও প্রিসেট", "Equalizer & Presets",
            "ব্যান্ডের উচ্চতা টেনে শব্দের স্বাদ বদলান, বা তৈরি প্রিসেট বেছে নিন।",
            "সাউন্ড বার ট্যাপ করে বক্ররেখা টানুন, বা Flat, Bass, Vocal, Rock, Night চাপুন। নিজের প্রিসেটও সেভ করা যায়।",
            GuideDemo.EQ, R.drawable.ic_tune, GuideAction.OPEN_SOUND_SCREEN, "সাউন্ড খুলুন"
        ),
        GuideFeature(
            "bass", "সাউন্ড", "বেস, ভার্চুয়ালাইজার ও লাউডনেস", "Bass, Virtualizer & Loudness",
            "গভীর বেস, চারপাশের শব্দ আর জোরে শোনার আলাদা ইফেক্ট।",
            "সাউন্ড শিটে প্রতিটি ইফেক্টের সুইচ চালু করে নিচের স্লাইডার দিয়ে মাত্রা ঠিক করুন।",
            GuideDemo.SPECTRUM, R.drawable.ic_tune, GuideAction.OPEN_SOUND_SHEET, "সাউন্ড শিট খুলুন"
        ),
        GuideFeature(
            "reset", "সাউন্ড", "সাউন্ড রিসেট ও অটো রিসেট", "Sound Reset & Auto Reset",
            "সব সাউন্ড সেটিং আগের মতো করা, আর নতুন গানে নিজে থেকেই ঠিক হওয়া।",
            "সাউন্ড শিটে 'Reset sound to normal' চাপুন। 'Next song starts normal' চালু থাকলে নতুন গান সাধারণ শব্দে শুরু হয়; বেছে নেওয়া প্রিসেট থাকে।",
            GuideDemo.SWITCH, R.drawable.ic_tune, GuideAction.OPEN_SOUND_SHEET, "সাউন্ড শিট খুলুন"
        ),
        GuideFeature(
            "transport", "সাউন্ড", "স্পিড, পিচ ও ব্যালান্স", "Speed, Pitch & Balance",
            "গানের গতি, কণ্ঠের পিচ আর বাঁ/ডান দিকের শব্দ আলাদা করে বদলান।",
            "সাউন্ড শিটের Playback অংশে Speed, Pitch, Balance স্লাইডার টানুন।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_tune, GuideAction.OPEN_SOUND_SHEET, "সাউন্ড শিট খুলুন"
        ),
        GuideFeature(
            "download", "ডাউনলোড", "লিংক থেকে গান ডাউনলোড", "Download from Links",
            "YouTube, Facebook, Instagram, TikTok, SoundCloud, X বা সরাসরি লিংক থেকে গান নামান।",
            "হোমের Download music বা সেটিংসের Download music from links ট্যাপ করুন, লিংক বসিয়ে Quality বেছে Download চাপুন।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "share", "ডাউনলোড", "শেয়ার করে ডাউনলোড", "Share to App",
            "অন্য অ্যাপ থেকে লিংক শেয়ার করে সরাসরি এই অ্যাপে ডাউনলোড শুরু করুন।",
            "YouTube বা ব্রাউজারে Share চেপে MUSIC PLAYER বেছে নিন। লিংক নিয়ে ডাউনলোড স্ক্রিন নিজে খুলবে।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "presets", "ডিজাইন ও অ্যানিমেশন", "থিম প্রিসেট", "Theme Presets",
            "Midnight Neon, Sunset Glow, Deep Ocean আর Mono Steel — চার রকম রং ও মেজাজ।",
            "সেটিংস বা ডিজাইন স্টুডিওতে থিম প্রিসেট বেছে নিন। Dark আর Light দুটোতেই আলাদা রূপ সেভ থাকে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_palette, GuideAction.OPEN_DESIGN_STUDIO, "ডিজাইন স্টুডিও"
        ),
        GuideFeature(
            "design", "ডিজাইন ও অ্যানিমেশন", "ডিজাইন স্টুডিও", "Design Studio",
            "অ্যাকসেন্ট রং, রঙের গভীরতা, কোণের গোলত্ব, ছায়ার গভীরতা আর লেখার আকার বদলান।",
            "সেটিংস > Design Studio খুলুন, স্লাইডার নাড়ুন — নিচের লাইভ প্রিভারে সঙ্গে সঙ্গে পরিবর্তন দেখায়।",
            GuideDemo.SPHERE, R.drawable.ic_palette, GuideAction.OPEN_DESIGN_STUDIO, "স্টুডিও খুলুন"
        ),
        GuideFeature(
            "coverglow", "ডিজাইন ও অ্যানিমেশন", "কভার কালার গ্লো", "Cover Colour Accent Glow",
            "গানের কভার ছবি থেকে রং নিয়ে বাটন, রিং, প্রগ্রেস আর নোটিফিকেশনের রং বদলায়।",
            "সেটিংস > Accent from album cover সুইচ চালু রাখুন (শুরুতে চালু থাকে)। বন্ধ করলে থিমের রং ব্যবহার হয়।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_palette, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "visualizer", "ডিজাইন ও অ্যানিমেশন", "লাইভ অডিও ভিজ্যুয়ালাইজার", "Real Audio Visualizer",
            "গানের আসল শব্দ অনুযায়ী Now Playing-এর স্পেকট্রাম, গ্লো রিং আর মিনি বারের নাচ।",
            "গান চালান, Now Playing খুলুন। ফোন ভিজ্যুয়ালাইজার না দিলে স্পেকট্রাম নিজে লুকিয়ে যায়, অন্য কিছু বন্ধ হয় না।",
            GuideDemo.SPECTRUM, R.drawable.ic_music, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "ring", "ডিজাইন ও অ্যানিমেশন", "গ্লো রিং ও 3D বল", "Glow Ring & 3D Spheres",
            "গান চললে রঙিন রিং ঘোরে, আর গোল আইকনগুলো চকচকে 3D বলের মতো দেখায়।",
            "হোম, Now Playing বা মিনি প্লেয়ারে গান চালালেই রিং ঘুরবে। রিং বন্ধ করতে সেটিংসে Rotating glow ring সুইচ দিন।",
            GuideDemo.RING, R.drawable.ic_music, GuideAction.OPEN_HOME, "হোমে দেখুন"
        ),
        GuideFeature(
            "motion", "ডিজাইন ও অ্যানিমেশন", "স্মুথ অ্যানিমেশন", "Smooth Animations",
            "প্লে/পজ ফ্লিপ, মিনি প্লেয়ার খোলা, শিট টেনে বন্ধ আর কার্ডের স্প্রিং নড়াচড়া।",
            "মিনি প্লেয়ারে ট্যাপ করে Now Playing খুলুন, নিচে টেনে বন্ধ করুন, সাউন্ড শিটের হাতল নিচে টানুন।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_play, GuideAction.OPEN_HOME, "হোমে দেখুন"
        ),
        GuideFeature(
            "lowpower", "ডিজাইন ও অ্যানিমেশন", "লো পাওয়ার ইফেক্ট", "Low Power Effects",
            "দুর্বল ফোনে ব্যাটারি ও RAM বাঁচাতে অ্যানিমেশন আর ভিজ্যুয়ালাইজার কমায়।",
            "সেটিংসে Low power effects সুইচ চালু করুন। ব্যাকগ্রাউন্ড স্থির হয়, রিং ঘোরা আর স্পেকট্রাম বন্ধ হয়।",
            GuideDemo.SWITCH, R.drawable.ic_settings, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "haptics", "ডিজাইন ও অ্যানিমেশন", "হ্যাপটিক ফিডব্যাক", "Haptic Feedback",
            "বাটনে চাপ দিলে ছোট্ট কম্পন অনুভব হয়।",
            "সেটিংসে Haptic feedback সুইচ চালু বা বন্ধ করুন। চালু থাকলে সব কার্ড ও বাটনে ছোট টিক হয়।",
            GuideDemo.HAPTIC, R.drawable.ic_settings, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "guide", "আপডেট, উইজেট ও সিস্টেম", "গাইড (এই পেজ)", "Feature Guide",
            "অ্যাপের প্রতিটি ফিচারের বাংলা ব্যাখ্যা, লাইভ ডেমো আর সরাসরি খোলার বাটন।",
            "সেটিংসের উপরে অথবা Now Playing-এর More মেনু থেকে গাইড খুলুন; উপরের বক্সে লিখে সার্চ করুন।",
            GuideDemo.SEARCH, R.drawable.ic_library, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "updates", "আপডেট, উইজেট ও সিস্টেম", "আপডেট চেক ও ব্যানার", "Updates & Banner",
            "GitHub-এ নতুন সংস্করণ এলে অ্যাপ নিজেই জানায় আর ডাউনলোড করে ইনস্টল করতে দেয়।",
            "নতুন ভার্সন এলে উপরের ব্যানারে 'এখনই আপডেট' ট্যাপ করুন। API কাজ না করলে Atom ফিড থেকে চেক হয়, আর ভুল হলে বাংলায় কারণ দেখায়।",
            GuideDemo.UPDATE, R.drawable.ic_download, GuideAction.OPEN_UPDATES, "সব আপডেট খুলুন"
        ),
        GuideFeature(
            "all_updates", "আপডেট, উইজেট ও সিস্টেম", "সব আপডেট ও APK", "All Updates & APK",
            "সব রিলিজ এক জায়গায় দেখুন, নম্বর দেওয়া নোট পড়ুন আর যেকোনো সংস্করণের APK ডাউনলোড করুন।",
            "সেটিংস > সব আপডেট (Check for updates) অথবা উপরের আপডেট ব্যানারে ট্যাপ করুন। নতুন রিলিজে Download APK, পুরোনোতে ব্রাউজার ডাউনলোড, আর Source ZIP আলাদা বাটনে আছে।",
            GuideDemo.UPDATE, R.drawable.ic_refresh, GuideAction.OPEN_UPDATES, "সব আপডেট খুলুন"
        ),
        GuideFeature(
            "backup", "আপডেট, উইজেট ও সিস্টেম", "ব্যাকআপ ও রিস্টোর", "Backup & Restore",
            "প্লেলিস্ট, প্রিয় গান, সেটিংস আর ডিজাইন একটি ফাইলে সেভ করে পরে ফেরত আনুন।",
            "সেটিংস > Backup settings & playlists দিয়ে ফাইল সেভ করুন; Restore from backup দিয়ে সেই ফাইল বেছে নিন।",
            GuideDemo.BACKUP, R.drawable.ic_download, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "widget", "আপডেট, উইজেট ও সিস্টেম", "হোম উইজেট", "Home Screen Widgets",
            "হোম স্ক্রিনে ছোট বা বড় প্লেয়ার উইজেট রেখে সরাসরি প্লে, পজ, আগের-পরের গান চালান।",
            "হোম স্ক্রিনে খালি জায়গায় চেপে ধরে Widgets > MUSIC PLAYER বেছে ছোট বা বড় উইজেট রাখুন।",
            GuideDemo.WIDGET, R.drawable.ic_play, GuideAction.NONE
        ),
        GuideFeature(
            "notification", "আপডেট, উইজেট ও সিস্টেম", "নোটিফিকেশন ও লক স্ক্রিন", "Notification & Lock Screen Controls",
            "গান চললে নোটিফিকেশন ও লক স্ক্রিন থেকে প্লে, পজ, আগের-পরের গান আর সিক করা যায়।",
            "গান চালান, তারপর নোটিফিকেশন প্যানেল বা লক স্ক্রিন খুলুন। নোটিফিকেশনের রং থিমের অ্যাকসেন্ট অনুযায়ী বদলায়।",
            GuideDemo.NOTIFICATION, R.drawable.ic_music, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "auto", "আপডেট, উইজেট ও সিস্টেম", "অ্যান্ড্রয়েড অটো ব্রাউজিং", "Android Auto Browsing",
            "গাড়ির স্ক্রিনে গান, অ্যালবাম, শিল্পী আর প্লেলিস্ট ব্রাউজ করে চালান।",
            "ফোন Android Auto-তে যুক্ত থাকলে গাড়ির স্ক্রিনে MUSIC PLAYER খুলে Songs, Albums, Artists বা Playlists বেছে নিন।",
            GuideDemo.PLAYLIST, R.drawable.ic_library, GuideAction.NONE
        ),
        GuideFeature(
            "permissions", "আপডেট, উইজেট ও সিস্টেম", "পারমিশন", "Permissions",
            "গান পড়া আর নোটিফিকেশনের অনুমতি দেখুন বা বদলান।",
            "সেটিংস > Permissions ট্যাপ করলে ফোনের অ্যাপ সেটিংস খুলবে; সেখানে অনুমতি চালু বা বন্ধ করুন।",
            GuideDemo.PERMISSION, R.drawable.ic_settings, GuideAction.OPEN_PERMISSIONS, "পারমিশন খুলুন"
        ),
        // ---------------- v3.0.0 ----------------
        GuideFeature(
            "app_icon", "নতুন (v3.0.0)", "নতুন অ্যাপ আইকন", "New App Icon",
            "নতুন আধুনিক আইকন: গোলাপি, বেগুনি, নীল আর সোনালি রঙের জ্বলজ্বলে রিংয়ের ভিতরে সাদা গানের নোট, গভীর অন্ধকার টাইলে। চালুর স্প্ল্যাশ চিহ্নও একই।",
            "হোম স্ক্রিন বা অ্যাপ ড্রয়ার খুলে MUSIC PLAYER আইকনটি দেখুন। অ্যান্ড্রয়েড ১৩+ এর themed আইকনেও এটি কাজ করে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_star, GuideAction.NONE, ""
        ),
        GuideFeature(
            "stats", "নতুন (v3.0.0)", "Listening Stats", "Listening Stats",
            "কত সময় গান শুনেছেন, কতটি গান বাজিয়েছেন, টপ ৫ শিল্পী, অ্যালবাম ও গান, ৭ দিনের বার চার্ট আর ৩০ দিনের মোট দেখায়। তথ্য ফোনেই থাকে।",
            "হোমের Listening Stats কার্ড বা সেটিংস > Listening stats ট্যাপ করুন। Reset চেপে সব মুছে ফেলতে পারেন।",
            GuideDemo.PROGRESS, R.drawable.ic_star, GuideAction.OPEN_STATS, "স্ট্যাটস খুলুন"
        ),
        GuideFeature(
            "resume", "নতুন (v3.0.0)", "Resume memory", "Resume Long Tracks",
            "১০ মিনিট বা তার বেশি লম্বা গান, মিক্স বা পডকাস্ট যেখানে ছেড়েছেন সেখান থেকেই পরের বার শুরু হয়।",
            "এমন গান চালিয়ে মাঝপথে থামিয়ে আবার চালান। সেটিংস > Resume long tracks থেকে বন্ধ করা যায়, আর গানের মেনুতে Start from beginning আছে।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_clock, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "ab_repeat", "নতুন (v3.0.0)", "A-B repeat", "A-B Repeat",
            "গানের যেকোনো অংশ A থেকে B পর্যন্ত বারবার লুপ করে শোনা যায়।",
            "Now Playing-এ উপরে A-B বাটনে চাপ দিন: প্রথম চাপে A ঠিক হয়, দ্বিতীয় চাপে B (তখনই লুপ শুরু), তৃতীয় চাপে মুছে যায়। চিপে A-B ধরা থাকলে ট্যাপ করেও মোছা যায়।",
            GuideDemo.RING, R.drawable.ic_repeat, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "shortcuts", "নতুন (v3.0.0)", "অ্যাপ শর্টকাট", "Launcher Shortcuts",
            "অ্যাপ আইকন চেপে ধরে রাখলে Play All, Shuffle All, Favorites, Downloads আর Search শর্টকাট পাওয়া যায়।",
            "হোম স্ক্রিনে MUSIC PLAYER আইকনটি এক সেকেন্ড চেপে ধরে শর্টকাট বেছে নিন।",
            GuideDemo.SPHERE, R.drawable.ic_play, GuideAction.OPEN_HOME, "হোমে যান"
        ),
        GuideFeature(
            "global_search", "নতুন (v3.0.0)", "Global search", "Global Search",
            "একটাই সার্চ বক্সে গান, অ্যালবাম, শিল্পী, প্লেলিস্ট আর ফোল্ডার খুঁজে পাওয়া যায়, আর সাম্প্রতিক খোঁজা মনে থাকে।",
            "সেটিংস > Global search বা লঞ্চার শর্টকাট থেকে খুলুন, লিখতে শুরু করুন। গানের ফলাফল চেপে ধরে Play next বা Add to queue করা যায়।",
            GuideDemo.SEARCH, R.drawable.ic_search, GuideAction.OPEN_SEARCH, "সার্চ খুলুন"
        ),
        GuideFeature(
            "queue_actions", "নতুন (v3.0.0)", "Play next ও Add to queue", "Play Next & Add to Queue",
            "যেকোনো গানের তালিকায় গান চেপে ধরে Play next (পরের গান হিসেবে) বা Add to queue (লাইনের শেষে) করা যায়।",
            "হোম, লাইব্রেরি, অ্যালবাম, প্লেলিস্ট বা সার্চে গান চেপে ধরুন। লাইব্রেরিতে একাধিক গান বেছে উপরের queue বাটন থেকেও করা যায়।",
            GuideDemo.QUEUE, R.drawable.ic_queue, GuideAction.OPEN_LIBRARY, "লাইব্রেরি খুলুন"
        ),
        GuideFeature(
            "queue_extras", "নতুন (v3.0.0)", "Queue: বাকি সময় ও প্লেলিস্ট", "Queue Remaining Time & Save",
            "Queue স্ক্রিনে দেখা যায় এখনকার গানসহ বাকি সব গানের মোট সময়, আর পুরো queue নতুন প্লেলিস্ট হিসেবে সেভ করা যায়।",
            "Now Playing থেকে queue খুলুন। উপরে বাকি সময় দেখাবে, Save চেপে queue-র সব গান একটি নতুন প্লেলিস্টে রাখুন, Clear upcoming দিয়ে বাকি গান মুছুন।",
            GuideDemo.QUEUE, R.drawable.ic_playlist, GuideAction.OPEN_QUEUE, "Queue খুলুন"
        ),
        GuideFeature(
            "batch_download", "নতুন (v3.0.0)", "Batch downloads", "Batch Downloads",
            "একসাথে অনেকগুলো লিংক দিলে সবগুলোই ক্রম অনুযায়ী queue-তে যোগ হয়, প্রত্যেকের আলাদা progress, cancel আর retry থাকে।",
            "Downloads স্ক্রিনে একাধিক লিংক লাইনে লাইনে পেস্ট করুন (বা শেয়ার করুন)। বক্সে কতটি লিংক পেয়েছে দেখাবে, তারপর Download audio চাপুন।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "sleep_v3", "নতুন (v3.0.0)", "নতুন Sleep timer", "Sleep Timer Upgrades",
            "১০, ১৫, ৩০, ৪৫, ৬০ বা ৯০ মিনিট, End of current song, End of queue, fade out আর Now Playing-এ বাকি সময়ের চিপ।",
            "সেটিংস > Sleep timer ট্যাপ করুন অথবা Now Playing-এর মেনুতে Sleep timer নিন। চালু থাকলে Now Playing-এ ছোট চিপে বাকি সময় দেখায়।",
            GuideDemo.SLEEP_MOON, R.drawable.ic_moon, GuideAction.OPEN_SLEEP_DIALOG, "টাইমার দিন"
        ),
        GuideFeature(
            "themes8", "নতুন (v3.0.0)", "৮টি থিম প্রিসেট", "8 Theme Presets",
            "Midnight Neon, Sunset Glow, Deep Ocean, Mono Steel ছাড়াও নতুন Galaxy Violet, Forest Mint, Candy Rose আর Golden Amber।",
            "সেটিংস > Theme preset ট্যাপ করে যেকোনো প্রিসেট বেছে নিন। প্রতিটির নিজের অ্যাকসেন্ট আর ব্যাকগ্রাউন্ড রঙ আছে, Dark ও Light দুই মোডেই সুন্দর দেখায়।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_palette, GuideAction.OPEN_SETTINGS, "থিম বদলান"
        ),
        GuideFeature(
            "animations", "নতুন (v3.0.0)", "Animations সুইচ", "Animations Switch",
            "একটি সুইচ দিয়ে সব মোশন বন্ধ করা যায়: অ্যানিমেশন, রিং, কণা আর Now Playing-এর ইফেক্ট সব স্থির হয়ে যায়, দেখতে তখনও সুন্দর লাগে।",
            "সেটিংস > Animations ট্যাপ করে On বা Off করুন। Low power মোড আগের মতোই আলাদা আছে।",
            GuideDemo.SWITCH, R.drawable.ic_vibe, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "downloads_folder", "নতুন (v3.0.0)", "Downloads folder", "Downloads Folder Setting",
            "নতুন ডাউনলোড কোন ফোল্ডারে সেভ হবে তা বাছা যায়। আগের Music+ থাকল, অথবা নাম বদলে Music/MySongs-এর মতো ফোল্ডার দেওয়া যায়।",
            "সেটিংস > Downloads folder ট্যাপ করুন, নতুন নাম লিখে Save চাপুন। আগের ফাইল যেখানে আছে সেখানেই থাকে, শুধু নতুন ডাউনলোড নতুন ফোল্ডারে যায়।",
            GuideDemo.FOLDER, R.drawable.ic_folder, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "whats_new_card", "নতুন (v3.0.0)", "নতুন কী কার্ড", "What's New Card",
            "আপডেটের পর হোম স্ক্রিনে একবার v3.0.0-এর নতুন সব কিছু নম্বর দেওয়া নোট হিসেবে দেখায়।",
            "অ্যাপ আপডেট করে খুললেই হোমের উপরে কার্ডটি দেখাবে। ✕ চাপলে আর দেখাবে না।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_star, GuideAction.OPEN_HOME, "হোমে যান"
        ),
        GuideFeature(
            "bug_sweep", "নতুন (v3.0.0)", "বাগ ও এরর ঠিক", "Bug & Error Sweep",
            "ছোট থেকে বড় সমস্যা ঠিক করা হয়েছে: প্লেয়ার অবস্থা এক জায়গা থেকে আসে, লক স্ক্রিনের progress ঠিক সময়ে বদলায়, ডাউনলোড ব্যর্থ হলে সঠিক বাংলা কারণ দেখায় আর কখনো ঝুলে থাকে না, Android 13/14-এ নোটিফিকেশন নিরাপদ।",
            "আগের মতোই ব্যবহার করুন। আপডেটের পর সব ফিচার আরও মসৃণভাবে কাজ করবে।",
            GuideDemo.REFRESH, R.drawable.ic_refresh, GuideAction.OPEN_UPDATES, "আপডেট দেখুন"
        )
    )

    /** Search by Bengali or English name, explanation, steps and group. */
    fun search(query: String): List<GuideFeature> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return features
        return features.filter { f ->
            f.id.lowercase().contains(q) ||
                f.nameBn.lowercase().contains(q) ||
                f.nameEn.lowercase().contains(q) ||
                f.whatBn.lowercase().contains(q) ||
                f.howBn.lowercase().contains(q) ||
                f.group.lowercase().contains(q)
        }
    }

    fun grouped(list: List<GuideFeature>): List<GuideFeature> {
        val order = groups.withIndex().associate { it.value to it.index }
        return list.sortedBy { order[it.group] ?: 99 }
    }
}
