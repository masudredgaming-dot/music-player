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

    const val APP_VERSION = "7.4.0"

    val groups: List<String> = listOf(
        "নতুন (v7.4.0)",
        "নতুন (v7.3.0)",
        "নতুন (v7.2.0)",
        "নতুন (v7.1.0)",
        "নতুন (v7.0.0)",
        "নতুন (v6.0.0)",
        "নতুন (v5.0.0)",
        "নতুন (v4.0.0)",
        "নতুন (v3.0.0)",
        "গান ও লাইব্রেরি",
        "প্লেব্যাক",
        "সাউন্ড",
        "ডাউনলোড",
        "ডিজাইন ও অ্যানিমেশন",
        "আপডেট, উইজেট ও সিস্টেম"
    )

    val whatsNew: List<String> = listOf(
        "এক-ট্যাপ অটো সেটআপ: Download স্ক্রিনের Auto setup বাটন RUN_COMMAND দিয়ে Termux-এ Python দেখা বা ইনস্টল, টুল ডাউনলোড, allow-external-apps আর স্টেটাস সার্ভার চালু একসাথে করে; স্টেটাস চিপ অনুমতি দরকার, Termux নেই, সেটআপ চলছে বা ডাউনলোডার প্রস্তুত দেখায়।",
        "অটো-স্টার্ট ও নিজে থেকে লিংক পাঠানো: অ্যাপ বা Download খুললে 127.0.0.1:8765 দেখে টুল না চললে Termux দিয়ে নিজেই চালু করে (২০ সেকেন্ড বিরতি), আর প্রস্তুত হলে Termux মোড নিজেই চালু হয়ে লিংক ও কোয়ালিটি টুলে পাঠায়।",
        "নতুন How download works গাইড English ও বাংলায় ৩ ধাপে, Copy setup command ফলব্যাক, আর Test110-এ সেটআপ স্টেট মেশিন, অটো-স্টার্ট, লিংক হ্যান্ডঅফ আর কমান্ড পরীক্ষা। সংস্করণ 7.4.0 (versionCode 31)।",
        "চারটি হোম স্ক্রিন widget: এখন চলছে (4x2), প্রিমিয়াম প্লেয়ার (4x4), মিনি প্লেয়ার (2x1) আর কুইক প্লে (4x2)। গান চললে প্রগ্রেস প্রতি সেকেন্ডে সরে, থেমে থাকলে টিক বন্ধ, লো পাওয়ারে ৫ সেকেন্ডে ধীর।",
        "widget বাটন আসল প্লেয়ার অ্যাকশন চালায় (play/pause, next, prev, shuffle, like, শর্টকাট) আর শুধু আর্ট বা শিরোনামে ট্যাপে এখন চলছে খোলে। widget এখনকার থিম, ১২টি প্রিসেট আর লাইট/ডার্ক মানে, রিবুট ও অ্যাপ আপডেটের পরেও আপডেট হয়।",
        "সেটিংসে নতুন হোম স্ক্রিন widget সারি: English ও বাংলায় যোগ করার ধাপ আর লঞ্চারে এখন চলছে widget বসানোর বাটন। নতুন WidgetsCore.kt-এ সব widget নিয়ম, Test100-এ widget পরীক্ষা। সংস্করণ 7.3.0 (versionCode 30)।",
        "প্রতি গানের ব্লুম: কভারের পেছনের রঙ এখন কভার বিটম্যাপ থেকে নেওয়া হয় আর প্রতি গানে ক্যাশ থাকে; সাদা-কালো কভারে থিমের অ্যাকসেন্ট ব্যবহার হয়।",
        "এক গ্লাস ডায়ালগ বিল্ডার: আগের ৩৬টি ডায়ালগ এখন এক জায়গা দিয়ে তৈরি, শিরোনাম-বার্তা-বাটন খোলার সময়ই বাছাই করা ভাষায় অনূদিত হয়।",
        "রেন্ডার সময় অনুবাদ: প্রতি লেআউট পাসে লেখা আবার দেখা হয়, তাই পরে বসানো লেবেলও সঠিক ভাষায় আসে; ডায়ালগ, এরর, অনুমতি আর আপডেটের লম্বা বার্তাও অনূদিত।",
        "নতুন গাইড গ্রুপ নতুন (v7.2.0), নতুন কী কার্ড দুই ভাষায়, আর Test90-এ সব কী, ডায়ালগ ম্যাপিং, ব্লুম রঙ ও ক্যাশ কী, রো স্ট্রিপ নিয়ম আর হার্ডকোড লেখার স্ক্যান। সংস্করণ 7.2.0 (versionCode 29)।",
        "Full English ও বাংলা: এখন আগের সব স্ক্রিন আর লেখাও বাছাই করা ভাষায় দেখা যায়, দুই ভাষার প্রতিটি কী Test80 যাচাই করে।",
        "Aurora Glass redesign: গ্লাস কার্ড, অ্যাকসেন্ট গ্রেডিয়েন্ট রিম, স্বচ্ছ গ্লাস ট্যাব বার, কভারের পেছনে ক্যাশ করা ব্লুম, আর ১২টি থিমের নতুন রূপ।",
        "লাইব্রেরি আর সেটিংসে স্ক্রলে ছোট হওয়া শিরোনাম, প্লেলিস্টের ২ থেকে ৪ টাইলের কোলাজ কভার (লিস্ট ও ডিটেইল দুই জায়গায়), আর Termux মাল্টি-জব প্রগ্রেস: প্রতি জব আলাদা পোর্ট ৮৭৬৫ থেকে ৮৭৭২-এ চলে।",
        "নতুন গাইড গ্রুপ নতুন (v7.1.0), নতুন বার্তা দুই ভাষায়, আর Test80-এ মাল্টি-জব পোর্ট, পোল URL, কোলাজ স্লট আর রেন্ডার হেল্পার পরীক্ষা। সংস্করণ 7.1.0 (versionCode 28)।",
        "আগের v7.0.0-র সবকিছু আছে: Termux ব্যাকগ্রাউন্ড ডাউনলোড, লাইভ প্রগ্রেস ও Cancel, কারাওকে লিরিক্স, শোনার স্ট্রিক আর Aurora Glass টোকেন।",
        "Termux ব্যাকগ্রাউন্ড ডাউনলোড: Download music স্ক্রিনে নতুন Termux কার্ড। লিংক, ধরন আর কোয়ালিটি Termux-এর ওপেন সোর্স টুলে পাঠান; অ্যাপ বন্ধ করলেও ডাউনলোড Termux-এ চলতে থাকে।",
        "লাইভ প্রগ্রেস: অ্যাপ প্রতি সেকেন্ডে 127.0.0.1-এর প্রগ্রেস সার্ভার থেকে আসল শতাংশ, গতি, বাকি সময় আর শিরোনাম এনে প্রগ্রেস কার্ড আর নোটিফিকেশনে দেখায়, সঙ্গে Cancel বাটন।",
        "Termux মোডে ভিডিও: yt-dlp দিয়ে MP4 ভিডিও ১৪৪p থেকে ১৪৪০p পর্যন্ত নামানো যায়। অ্যাপের নিজের গ্রিডে আগের মতো আসল অডিও ফরম্যাটই থাকে।",
        "সেটআপ হেল্পার: একটি কপি বাটনে একবারের সেটআপ কমান্ড কপি হয়, allow-external-apps নোটসহ। কার্ড দেখায় Termux ইনস্টল আছে কি না আর সংযোগ অনুমোদিত কি না।",
        "আবার খুললে পুনরায় পোলিং: সক্রিয় জব আইডি সেভ থাকে, তাই Download music আবার খুললে প্রগ্রেস আবার দেখায়। শেষ হওয়া জব আইডি মুছে যায়।",
        "ডাউনলোডার টুল 7.0.0: download.py-তে জব আইডি, প্রতি জবের JSON স্টেটাস ফাইল আর ৮৭৬৫ পোর্টের লোকাল প্রগ্রেস সার্ভার যোগ হয়েছে। shared storage-এর Music/Music+ ফোল্ডারে সেভ হয়, না পারলে অ্যাপ ফোল্ডারে।",
        "Aurora Glass ডিজাইন সিস্টেম: নতুন স্পেসিং, টাইপ স্কেল, কর্নার রেডিয়াস, গ্লাস কার্ড আলফা আর অ্যালবাম রঙের সঙ্গে চলা অ্যাকসেন্ট গ্রেডিয়েন্ট। ডিফল্ট থিমে নিয়ন-পিঙ্ক আর কালো গ্লাসের পরিচয় আগের মতোই আছে।",
        "কারাওকে লিরিক হাইলাইট: সিংক করা লিরিক্সে চলতি লাইনটি গানের সময়ের সঙ্গে ভরে ওঠে।",
        "শোনার স্ট্রিক: লিসেনিং স্ট্যাটসে চলতি আর সেরা দৈনিক স্ট্রিক দেখা যায়।",
        "স্মার্ট প্লেলিস্ট কভার, নতুন Termux বার্তা English ও বাংলায়, আর Test70-এ ১০০টি নতুন পরীক্ষা। সংস্করণ 7.0.0 (versionCode 27)।"
    )

    val features: List<GuideFeature> = listOf(
        GuideFeature(
            "autosetup_v74", "নতুন (v7.4.0)", "অটো সেটআপ", "One-tap Auto setup",
            "Download স্ক্রিনের Auto setup বাটন এক ট্যাপে Termux-এ পুরো সেটআপ চালায়: Python দেখা বা ইনস্টল, ডাউনলোডার টুল না থাকলে ডাউনলোড, allow-external-apps সেট আর 127.0.0.1:8765-এ স্টেটাস সার্ভার চালু। চিপ দেখায় অনুমতি দরকার, Termux নেই, সেটআপ চলছে বা ডাউনলোডার প্রস্তুত।",
            "Download খুলে Auto setup ট্যাপ করুন। প্রথমবার Termux কমান্ড না নিলে সেটআপ কমান্ড কপি হয়: Termux খুলে একবার পেস্ট করে Enter চাপুন। ফোনে পরীক্ষা করা হয়নি (NOT DEVICE-TESTED)।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_download, GuideAction.NONE
        ),
        GuideFeature(
            "autostart_v74", "নতুন (v7.4.0)", "নিজে থেকে লিংক ডাউনলোড", "Auto-start and Link Handoff",
            "Termux আর সেটআপ আগে করা থাকলে অ্যাপ খোলার সময় বা Download খোলার সময় অ্যাপ নিজেই সার্ভার চালু করে। ডাউনলোডার প্রস্তুত হলে Termux মোড নিজেই চালু হয় আর Download বাটন লিংক ও কোয়ালিটি (M4A বা MP4 ১৪৪p থেকে ১৪৪০p) টুলে পাঠায়।",
            "একবার সেটআপের পরে শুধু লিংক পেস্ট করে Download ট্যাপ করুন। শতাংশ, গতি আর বাকি সময় এই স্ক্রিনে লাইভ দেখাবে।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_download, GuideAction.NONE
        ),
        GuideFeature(
            "guide_v74", "নতুন (v7.4.0)", "ডাউনলোড কীভাবে কাজ করে", "How download works",
            "তিন ধাপের সহজ গাইড English ও বাংলায়: লিংক পেস্ট করুন, ডাউনলোড ট্যাপ করুন, ফাইল Music+ ফোল্ডারে সেভ হয়। সঙ্গে একবার কী দরকার আর Copy setup command ফলব্যাক।",
            "Download স্ক্রিনে How download works ট্যাপ করুন। গাইড থেকে সেটআপ কমান্ড কপি করা বা Termux খোলা যায়।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_book, GuideAction.NONE
        ),
        GuideFeature(
            "widgets_v73", "নতুন (v7.3.0)", "হোম স্ক্রিন widget", "Premium Live Widgets",
            "চারটি আসল widget: এখন চলছে (4x2, আর্ট শিরোনাম প্রগ্রেস সময় Prev Play-Pause Next), প্রিমিয়াম প্লেয়ার (4x4, ব্লুমসহ বড় আর্ট সিক বার শাফল Prev Play-Pause Next প্রিয় আর পরের গান), মিনি প্লেয়ার (2x1) আর কুইক প্লে (4x2, প্রিয় সাম্প্রতিক প্লেলিস্ট শর্টকাট)। সব বাটন আসল প্লেয়ার অ্যাকশন চালায়।",
            "হোম স্ক্রিনের খালি জায়গায় চেপে ধরে Widgets > MUSIC PLAYER বেছে widget বসান। সেটিংসের হোম স্ক্রিন widget সারিতেও ধাপ আছে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_play, GuideAction.NONE
        ),
        GuideFeature(
            "live_v73", "নতুন (v7.3.0)", "লাইভ widget আপডেট", "Live Widget Updates",
            "গান বা প্লে অবস্থা বদলালেই widget আপডেট হয়। গান চলাকালে প্রগ্রেস বার আর সময় প্রতি সেকেন্ডে সরে, থেমে থাকলে টিক বন্ধ, স্ক্রিন বন্ধ থাকলে টিক থামে, লো পাওয়ারে ৫ সেকেন্ডে ধীর। ৩০ মিনিটে ব্যাকআপ আপডেট, রিবুট ও অ্যাপ আপডেটের পরেও আপডেট হয়।",
            "গান চালিয়ে হোম স্ক্রিনে widget দেখুন। প্রগ্রেস নিজে সরে কি না দেখুন। ফোনে পরীক্ষা করা হয়নি (NOT DEVICE-TESTED)।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_play, GuideAction.NONE
        ),
        GuideFeature(
            "widgettheme_v73", "নতুন (v7.3.0)", "থিম ও দুই ভাষার widget", "Theme and Bangla Widgets",
            "widget গ্লাস পটভূমি এখনকার থিমের রঙ, ১২টি প্রিসেট আর লাইট বা ডার্ক মোড মানে। widget নাম, বর্ণনা আর সেটিংসের সারি English ও বাংলায় আছে। আর্ট ছোট করে ক্যাশে রাখা হয় যাতে Binder সীমার নিচে থাকে।",
            "দেখার ধরন বদলে হোম স্ক্রিনে widget দেখুন। ভাষা বাংলা করলে widget লেখাও বাংলায় আসে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_play, GuideAction.NONE
        ),
        GuideFeature(
            "bloom_v72", "নতুন (v7.2.0)", "প্রতি গানের ব্লুম", "Per-track Bloom Colour",
            "কভারের বিটম্যাপ থেকে প্রধান রঙ বের করে ব্লুম তৈরি হয়; রঙ আর বিটম্যাপ প্রতি গানে আলাদা ক্যাশ থাকে, তাই একই গানে আবার হিসাব করতে হয় না। গাঢ়, খুব হালকা বা সাদা-কালো কভারে অ্যাকসেন্ট রঙ ব্যবহার হয়।",
            "হোম বা এখন চলছে স্ক্রিন খুলুন। কভার বদলালে ব্লুমের রঙও বদলাবে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "dialog_v72", "নতুন (v7.2.0)", "গ্লাস ডায়ালগ বিল্ডার", "One Glass Dialog Builder",
            "আগের AlertDialog জায়গাগুলো এখন GlassDialog.Builder ব্যবহার করে। শিরোনাম, বার্তা, বাটন আর লিস্টের লেখা বাছাই করা ভাষায় অনূদিত হয়, আর ডায়ালগ খোলার সময় আবার অনুবাদ বসে।",
            "যেকোনো ডায়ালগ খুলুন, যেমন প্লেলিস্ট মুছুন বা স্লিপ টাইমার। ভাষা বদলালে দুই ভাষাতেই দেখুন।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "bilingual_v71", "নতুন (v7.1.0)", "পুরো English ও বাংলা", "Full English & বাংলা",
            "আগের সব স্ক্রিনের লেখা, ডায়ালগ, টোস্ট আর খালি অবস্থার বার্তা এখন Language সুইচ অনুযায়ী বাংলা বা English দেখায়। প্রতিটি অনুবাদ Localizer টেবিলে রাখা আছে; English-এ ফিরলে আগের লেখাই ফিরে আসে।",
            "Settings > Language / ভাষা ট্যাপ করে বাংলা বা English বাছুন। স্ক্রিন সঙ্গে সঙ্গে বদলে যাবে।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "aurora_v71", "নতুন (v7.1.0)", "Aurora Glass লুক ও ব্লুম", "Aurora Glass Look & Bloom",
            "গ্লাস কার্ডে নতুন অ্যাকসেন্ট রিম আর শিন যোগ হয়েছে, ট্যাব বার স্বচ্ছ কাচের মতো, কভারের পেছনে অ্যাকসেন্ট রঙের স্থির ব্লুম (একটি ছোট ক্যাশ করা বিটম্যাপ) দেখা যায়, আর লাইব্রেরি ও সেটিংসে শিরোনাম স্ক্রলে ছোট হয়।",
            "থিম প্রিসেট বদলে দেখুন। লো পাওয়ার ইফেক্ট চালু থাকলে ব্লুম হালকা আর গতিবিধি স্থির থাকে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "collage_v71", "নতুন (v7.1.0)", "প্লেলিস্ট কোলাজ কভার", "Playlist Collage Cover",
            "নিজের কভার ছাড়া প্লেলিস্টে গানের আর্টওয়ার্ক থেকে ২, ৩ বা ৪ টাইলের কোলাজ আঁকা হয়। গানের আইডি দিয়ে ক্যাশ হয়, তাই স্ক্রলে বারবার আঁকতে হয় না, আর গান যোগ বা বাদ দিলে কোলাজ নিজেই বদলায়।",
            "Playlist ট্যাবে দুই বা বেশি গানের প্লেলিস্ট খুলুন। লিস্টের কভার আর ডিটেইল হেডারে একই কোলাজ দেখাবে।",
            GuideDemo.DOWNLOAD, R.drawable.ic_playlist, GuideAction.NONE
        ),
        GuideFeature(
            "termux_multi_v71", "নতুন (v7.1.0)", "Termux মাল্টি-জব প্রগ্রেস", "Termux Multi-Job Progress",
            "প্রতিটি Termux জব আলাদা পোর্ট পায়, ৮৭৬৫ থেকে ৮৭৭২ পর্যন্ত, আর প্রতিটি কার্ড নিজের জবের পোর্ট থেকে শতাংশ, গতি, বাকি সময় আর শিরোনাম পড়ে। একই স্টেটাস ফোল্ডার ব্যবহার হয়, তাই /jobs সব জব একসঙ্গে দেখায়।",
            "Termux মোডে একটি ডাউনলোড শুরু করে আরেকটি শুরু করুন। দুই কার্ডই আলাদা প্রগ্রেস দেখাবে, প্রতিটির নিজের Cancel বাটন থাকবে।",
            GuideDemo.PROGRESS, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "polish_v71", "নতুন (v7.1.0)", "v5 ও v6-র বাকি কাজ", "v5 & v6 Finishing Touches",
            "ড্র্যাগের সঙ্গে চলা শিট স্ক্রিম, খোলা রোর অ্যাকশন স্ট্রিপ, আরও স্ক্রিনে এজ-ব্যাক আর লাইভ রিকালার। প্রতিটি নতুন নিয়ম (মরফ, স্ক্রল কোলাপ্স, ব্লুম, স্ক্রিম, ট্যাব ট্রান্সলুসেন্সি) খাঁটি হিসাব হিসেবে V8Core.kt-তে আছে আর Test80-এ যাচাই হয়।",
            "এই সেটআপে অ্যানিমেশন দেখতে সেটিংসে অ্যানিমেশন চালু রাখুন।",
            GuideDemo.RING, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "termux_bridge_v7", "নতুন (v7.0.0)", "Termux ব্যাকগ্রাউন্ড ডাউনলোড", "Termux Background Download",
            "Download music স্ক্রিনের Termux কার্ড থেকে লিংক Termux-এ পাঠানো যায়। Termux RUN_COMMAND সার্ভিসের মাধ্যমে ওপেন সোর্স টুলটি ব্যাকগ্রাউন্ডে ডাউনলোড চালায়, এমনকি অ্যাপ বন্ধ করলেও।",
            "Termux কার্ডে Connect চেপে একবারের সেটআপ কমান্ড কপি করে Termux-এ চালান। তারপর Use Termux mode চালু করে ডাউনলোড ট্যাপ করুন, অথবা প্রিভিউ কার্ড থেকে Send to Termux চাপুন।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "termux_progress_v7", "নতুন (v7.0.0)", "লাইভ প্রগ্রেস ও Cancel", "Live Progress & Cancel",
            "অ্যাপ 127.0.0.1:8765-এর প্রগ্রেস সার্ভার থেকে প্রতি সেকেন্ডে শতাংশ, গতি, বাকি সময় আর শিরোনাম পড়ে কার্ড আর নোটিফিকেশনে দেখায়। পোলিং না হলেও 'Termux-এ চলছে' দেখায়।",
            "Termux মোডে ডাউনলোড শুরু করুন। প্রগ্রেস কার্ড আর নোটিফিকেশনে Cancel চাপলে Termux-এ স্টপ কমান্ড যায়; শেষ হলে অ্যাপ লাইব্রেরি স্ক্যান করে গানটি দেখায়।",
            GuideDemo.PROGRESS, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "termux_video_v7", "নতুন (v7.0.0)", "Termux-এ ভিডিও ১৪৪p–১৪৪০p", "Video 144p–1440p in Termux",
            "Termux মোডে vidio কোয়ালিটির গ্রিডে ১৪৪p, ২৪০p, ৩৬০p, ৪৮০p, ৭২০p, ১০৮০p আর ১৪৪০p MP4 দেখা যায়, যা yt-dlp নামায়।",
            "Termux মোড চালু করুন। কোয়ালিটি গ্রিডে নিচের দিকে ভিডিও অপশন আসবে; একটি বেছে Download চাপুন। ইন-অ্যাপ ডাউনলোড আগের মতো অডিও M4A-ই রাখে।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "karaoke_v7", "নতুন (v7.0.0)", "কারাওকে লিরিক হাইলাইট", "Karaoke Lyric Highlight",
            "সিংক করা লিরিক্সে চলতি লাইনটি গানের সময়ের সঙ্গে অ্যাকসেন্ট রঙে ভরে ওঠে, আর লাইন বদলালে স্ক্রিন নিজেই মাঝখানে সরায়।",
            "গান চালিয়ে Now Playing > More > Lyrics খুলুন। .lrc ফাইল বা এমবেডেড টাইমস্ট্যাম্প থাকলে কারাওকে হাইলাইট চলবে।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "aurora_v7", "নতুন (v7.0.0)", "Aurora Glass লুক", "Aurora Glass Look",
            "v7-এর ডিজাইন টোকেন: নতুন স্পেসিং, টাইপ স্কেল, কর্নার রেডিয়াস, গ্লাস কার্ড আলফা আর অ্যালবাম রঙের সঙ্গে চলা অ্যাকসেন্ট গ্রেডিয়েন্ট।",
            "ডিফল্ট থিমে নিয়ন-পিঙ্ক আর কালো গ্লাসের পরিচয় আগের মতোই আছে। বাকি ১২টি থিম আগের মতোই কাজ করে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "streak_v7", "নতুন (v7.0.0)", "শোনার স্ট্রিক", "Listening Streak",
            "লিসেনিং স্ট্যাটসে চলতি দৈনিক স্ট্রিক আর সেরা স্ট্রিক দেখা যায়, আপনার শোনার দিনগুলো থেকে হিসাব করে।",
            "Home > Listening Stats খুলুন। সপ্তাহের হিসাবের পাশে স্ট্রিক দেখা যাবে।",
            GuideDemo.RING, R.drawable.ic_back, GuideAction.NONE
        ),
        GuideFeature(
            "download_fix_v6", "নতুন (v6.0.0)", "ডাউনলোড ফোল্ডার ফিক্স", "Download Folder Fix",
            "Android 10+ আর Music+ ফোল্ডারে লেখা নিষেধ করে না। অ্যাপ এখন Music/Music+ (MediaStore), আপনি বেছানো ফোল্ডার (SAF), বা নিজের Music+ ফোল্ডারে সেভ করে; একটাতে না পারলে পরেরটিতে নিজেই সেভ হয়।",
            "Download music খুলে যেকোনো লিংক পেস্ট করে ডাউনলোড করুন। জায়গা বদলাতে Change চাপুন, আর ফ্রি স্পেস পাশে দেখা যাবে।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "link_preview_v6", "নতুন (v6.0.0)", "লিংক প্রিভিউ", "Link Preview",
            "লিংক দিলেই ডাউনলোডের আগে আসল শিরোনাম, থাম্বনেইল আর সাইটের নাম গ্লাস কার্ডে দেখা যায়, সঙ্গে Rename বাটন।",
            "Download music-এ একটি লিংক পেস্ট করুন। প্রিভিউ কার্ড আসবে; নাম বদলাতে Rename চাপুন। নেটওয়ার্ক না থাকলে কার্ড সৎভাবে সাইটের নাম দেখায়।",
            GuideDemo.SEARCH, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "download_manager_v6", "নতুন (v6.0.0)", "ব্যাকগ্রাউন্ড ডাউনলোড ম্যানেজার", "Background Download Manager",
            "ডাউনলোড ব্যাকগ্রাউন্ডে প্রগ্রেস নোটিফিকেশনসহ চলে। Pause, Continue, Cancel আর শেষ হলে Open করা যায়; বাতিল বা paused ডাউনলোড Retry/Continue দিয়ে শুরু জায়গা থেকেই চালু হয়।",
            "ডাউনলোড শুরু করে অ্যাপ থেকে বেরিয়ে যান; নোটিফিকেশন বারে প্রগ্রেস দেখবেন। Download স্ক্রিনে Pause, Continue, Cancel আর Retry বাটন আছে।",
            GuideDemo.PROGRESS, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "downloader_tool_v6", "নতুন (v6.0.0)", "ওপেন সোর্স ডাউনলোডার টুল", "Open-Source Downloader Tool",
            "রিপোর downloader ফোল্ডারে Python 3 আর yt-dlp-এর একটি MIT টুল আছে: CLI, Termux install.sh আর ছোট লোকাল ওয়েব পেজ। এটি ভিডিও (MP4) আর অডিও (M4A/MP3) নামায় এবং অ্যাপের সঙ্গে একই sites.json শেয়ার করে।",
            "Download music স্ক্রিনের নিচে 'ওপেন সোর্স ডাউনলোডার টুল' সারি ট্যাপ করলে GitHub পেজ খোলে। Termux-এ README দেখে install.sh চালান।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.NONE, "দেখাও"
        ),
        GuideFeature(
            "language_switch_v6", "নতুন (v6.0.0)", "ভাষা সুইচ: English / বাংলা", "Language Switch: English / বাংলা",
            "সেটিংসে Language সারি থেকে English বা বাংলা বাছলেই সঙ্গে সঙ্গে বদলায় আর সেভ থাকে। নতুন সব লেখা দুই ভাষায় আছে।",
            "সেটিংস > নতুন (v6.0.0) > Language ট্যাপ করুন। English আর বাংলার মধ্যে বদল হবে, আর অ্যাপ খুললে আগের বাছাই থাকবে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_settings, GuideAction.OPEN_SETTINGS, "সেটিংস খুলুন"
        ),
        GuideFeature(
            "sites_v6", "নতুন (v6.0.0)", "নতুন সাইট: Vimeo ও Dailymotion", "New Sites: Vimeo & Dailymotion",
            "অ্যাপের ডাউনলোডার এখন Vimeo আর Dailymotion লিংকও চিনে, আর shared sites.json অনুযায়ী সব সাইটের তালিকা, কোয়ালিটি আর ফাইলের নাম একই নিয়মে চলে।",
            "Download music-এ Vimeo বা Dailymotion লিংক পেস্ট করুন। সাইট শনাক্ত হবে; উপলব্ধ না হলে কার্ডটি ওপেন সোর্স টুল ব্যবহারের পরামর্শ দেবে।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
        GuideFeature(
            "motion_engine", "নতুন (v5.0.0)", "Motion Engine ও স্প্রিং", "Motion Engine & Springs",
            "চাপ, পেজ, শিট আর স্লাইডারে একটাই ফিজিক্স স্প্রিং ইঞ্জিন কাজ করে, তাই প্রতিটি নড়াচড়া নরম আর দ্রুত লাগে।",
            "কোনো বাটনে চাপ দিলে সেটি ০.৯৪-এ ছোট হয়ে ছাড়লে স্প্রিং দিয়ে আগের জায়গায় ফেরে। Animations সুইচ বন্ধ থাকলে সব সোজা শেষ অবস্থায় যায়।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_palette, GuideAction.OPEN_SETTINGS, "সেটিংস খুলুন"
        ),
        GuideFeature(
            "color_cycle", "নতুন (v5.0.0)", "৩৬০° Colour Cycle", "360° Colour Cycle",
            "রং নিজে থেকেই পুরো ৩৬০ ডিগ্রি ঘোরে, ৩০, ৬০ বা ১২০ সেকেন্ডে এক পাক। লেখা সবসময় পড়া যায়।",
            "সেটিংস > নতুন (v5.0.0) > Colour cycle ট্যাপ করে Off, Album বা Cycle 360 বাছুন। Period ট্যাপে ৩০, ৬০, ১২০ সেকেন্ড।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_palette, GuideAction.OPEN_SETTINGS, "সেটিংস খুলুন"
        ),
        GuideFeature(
            "living_now_playing", "নতুন (v5.0.0)", "জীবন্ত Now Playing", "Living Now Playing",
            "স্টেজের রং accent-এর সঙ্গে মেলে, রেকর্ড ঘোরে, ঝিলিক চলে আর কণা ভেসে ওঠে।",
            "একটি গান চালান আর Now Playing খুলুন। Low power চালু করলে কণা আর নড়াচড়া থেমে যায়।",
            GuideDemo.SPECTRUM, R.drawable.ic_music, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "push_edge_back", "নতুন (v5.0.0)", "Push transition ও Edge back", "Push Transitions & Edge Back",
            "নতুন স্ক্রিন ডান দিক থেকে ঢোকে আর বাঁ ধার থেকে টেনে পিছনে ফেরা যায়।",
            "স্ক্রিনের বাঁ ধার থেকে ২০ dp-এর ভেতরে আঙুল রেখে ডানে টানুন। ৪০% পার হলে বা খুব দ্রুত টানলে পিছনে ফিরবে।",
            GuideDemo.SLIDE_CARD, R.drawable.ic_library, GuideAction.OPEN_LIBRARY, "লাইব্রেরি খুলুন"
        ),
        GuideFeature(
            "sheet_swipe", "নতুন (v5.0.0)", "শিট Detent ও Row Swipe", "Sheet Detents & Row Swipe",
            "Sound শিট peek, half আর full-এ আটকায়। গানের সারি বাঁ দিকে টানলে Play next আর Favorite আসে।",
            "Sound খুলে হাতল ধরে উপরে-নিচে টানুন। গানের সারি বাঁ দিকে অর্ধেক টানলে Play next, পুরো টানলে Favorite চলে।",
            GuideDemo.QUEUE, R.drawable.ic_playlist, GuideAction.OPEN_SOUND_SHEET, "Sound শিট খুলুন"
        ),
        GuideFeature(
            "shared_morph", "নতুন (v5.0.0)", "Shared element morph", "Shared Element Morph",
            "মিনি প্লেয়ারের গোল ছবি বড় হয়ে Now Playing-এর রেকর্ডে মিশে যায়, বন্ধ করলে ছোট হয়ে ফেরে।",
            "গান চালিয়ে নিচের মিনি প্লেয়ারে চাপ দিন, তারপর পিছনে ফিরুন। মাঝপথে গান বদলালেও morph ঠিক থাকে।",
            GuideDemo.PLAY_MORPH, R.drawable.ic_music, GuideAction.OPEN_NOW_PLAYING, "Now Playing খুলুন"
        ),
        GuideFeature(
            "safe_updates_v5", "নতুন (v5.0.0)", "নিরাপদ আপডেট (SHA-256)", "Safer Updates (SHA-256)",
            "আপডেট শুধু নির্দিষ্ট GitHub release লিংক থেকে নামে, SHA-256 মিললে তবেই ইনস্টল হয়, আর পুরোনো ভার্সনে নামতে দেয় না।",
            "সেটিংস > সব আপডেট-এ যান। নতুন রিলিজ এলে আপডেট বাটনে চাপ দিন; ফাইল যাচাই না হলে অ্যাপ স্পষ্ট বাংলা বার্তা দেখাবে।",
            GuideDemo.UPDATE, R.drawable.ic_download, GuideAction.OPEN_UPDATES, "সব আপডেট"
        ),
        GuideFeature(
            "bug_sweep_v5", "নতুন (v5.0.0)", "বাগ ও নিরাপত্তা মেরামত", "Bug & Safety Sweep",
            "Force unwrap সরানো হয়েছে, Player-এর queue এক মালিকের অধীনে, আর ব্যাকগ্রাউন্ড কাজ নিরাপদ executor-এ চলে।",
            "এটি ভেতরের উন্নতি, আলাদা বাটন নেই। কোনো সমস্যা হলে Download/appcrash.txt ফাইল পাঠান।",
            GuideDemo.REFRESH, R.drawable.ic_refresh
        ),
        GuideFeature(
            "download_consent", "নতুন (v5.0.0)", "ডাউনলোডার Consent", "Downloader Consent",
            "প্রথমবার ডাউনলোড খুললে একটি consent স্ক্রিন আপনার দায়িত্ব বোঝায়। রাজি হলেই ডাউনলোড চালু হয়।",
            "ডাউনলোড স্ক্রিন প্রথমবার খুলুন, বার্তাটি পড়ে 'আমি বুঝেছি' চাপুন। একবার রাজি হলে আর দেখাবে না।",
            GuideDemo.DOWNLOAD, R.drawable.ic_download, GuideAction.OPEN_DOWNLOAD, "ডাউনলোড খুলুন"
        ),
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
        ),
        // ---------------- v4.0.0 ----------------
        GuideFeature(
            "auto_dj", "নতুন (v4.0.0)", "Auto DJ ও Play similar", "Auto DJ & Play Similar",
            "Queue শেষ হলে নিজে থেকেই একই শিল্পী, তারপর একই অ্যালবাম, তারপর পছন্দের গান যোগ করে বাজনা চালু রাখে। Unfav গান কখনো নিজে থেকে যোগ হয় না।",
            "যেকোনো গানের মেনুতে 'Play similar (Auto DJ)' ট্যাপ করুন, অথবা সেটিংস > নতুন (v4.0.0) > Auto DJ সুইচ চালু রাখুন।",
            GuideDemo.QUEUE, R.drawable.ic_star, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "recent_plays_v4", "নতুন (v4.0.0)", "Recent plays", "Recent Plays History",
            "Listening Stats-এ শেষ কয়েকটি বাজানো গান আর কখন বাজেছিল (just now, 12 min ago ইত্যাদি) দেখা যায়।",
            "হোমের Listening Stats কার্ড বা সেটিংস > Listening stats খুলুন, নিচে RECENT PLAYS তালিকা দেখুন।",
            GuideDemo.PROGRESS, R.drawable.ic_clock, GuideAction.OPEN_STATS, "স্ট্যাটস খুলুন"
        ),
        GuideFeature(
            "notif_like", "নতুন (v4.0.0)", "Notification থেকে Favorite", "Favorite from Notification",
            "গান চলার সময় নোটিফিকেশনের Favorite বাটনে চাপ দিলেই গানটি পছন্দের তালিকায় যোগ বা বাদ হয়, অ্যাপ খোলার দরকার নেই।",
            "গান চালান, নোটিফিকেশন বড় করে খুলুন (নিচে টেনে), তারপর Favorite বাটনে চাপ দিন।",
            GuideDemo.FAVORITE, R.drawable.ic_heart, GuideAction.NONE, ""
        ),
        GuideFeature(
            "home_search", "নতুন (v4.0.0)", "হোম সার্চ ও গ্রিটিং", "Home Search Bar & Greeting",
            "হোমের উপরে নতুন সার্চ বক্স, এক চাপে Global Search খোলে। আর সময় অনুযায়ী Good morning, Good afternoon, Good evening বা Good night দেখায়।",
            "হোম ট্যাবে উপরের 'Search songs, artists, albums, folders' বক্সে চাপ দিন, অথবা লেখাটি দেখুন।",
            GuideDemo.SEARCH, R.drawable.ic_search, GuideAction.OPEN_SEARCH, "সার্চ খুলুন"
        ),
        GuideFeature(
            "cache_cleaner", "নতুন (v4.0.0)", "Cache পরিষ্কার", "Cache Cleaner",
            "অ্যাপের অস্থায়ী ফাইল (আর্টওয়ার্ক প্রিভিউ ইত্যাদি) কত জায়গা নিয়েছে দেখে এক চাপে মুছে ফেলে। আপনার গান, ডাউনলোড, প্লেলিস্ট বা পছন্দের তালিকায় হাত দেয় না।",
            "সেটিংস > নতুন (v4.0.0) > Cache & temp files ট্যাপ করুন। কত MB ছাড়ল তা বার্তায় দেখাবে।",
            GuideDemo.CLEAN_TEXT, R.drawable.ic_download, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "themes12", "নতুন (v4.0.0)", "১২টি প্রিমিয়াম থিম", "12 Premium Theme Presets",
            "নতুন ৪টি: Royal Crimson, Rose Gold, Cyber Lime আর Electric Cobalt. মোট ১২টি রঙিন প্রিসেট, প্রতিটির আলাদা ডার্ক ও লাইট রং। নতুন ঝলমলে ব্যাকগ্রাউন্ডে নক্ষত্র আর হালকা আলোর রেখা।",
            "সেটিংস > Theme preset ট্যাপ করুন, তারপর পছন্দের প্রিসেট বাছুন। Animations বন্ধ থাকলে সব স্থির থাকে।",
            GuideDemo.THEME_SWATCH, R.drawable.ic_palette, GuideAction.OPEN_SETTINGS, "সেটিংসে যান"
        ),
        GuideFeature(
            "swipe_queue", "নতুন (v4.0.0)", "Now Playing নতুন ইশারা", "Swipe Up for Queue",
            "Now Playing-এ রেকর্ডের উপর আঙুল উপরে টানলে সরাসরি Queue খোলে। আগের মতোই ট্যাপে play/pause, বাঁয়ে next, ডানে previous।",
            "গান চালিয়ে Now Playing খুলুন, তারপর রেকর্ডের উপর আঙুল নিচ থেকে উপরে টানুন।",
            GuideDemo.QUEUE, R.drawable.ic_queue, GuideAction.OPEN_QUEUE, "Queue খুলুন"
        ),
        GuideFeature(
            "guide_fix_v4", "নতুন (v4.0.0)", "গাইড ক্র্যাশ ঠিক", "Guide Crash Fix",
            "আগের সংস্করণে গাইড খুললেই অ্যাপ বন্ধ হয়ে যেত। এখন গাইড, এর সার্চ, প্রতিটি ডেমো আর প্রতিটি বাটন নিরাপদে চলে।",
            "সেটিংস > গাইড (Feature Guide) ট্যাপ করে নিশ্চিন্তে ব্যবহার করুন।",
            GuideDemo.REFRESH, R.drawable.ic_refresh, GuideAction.NONE, ""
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
