package com.masud.musicplayer

/**
 * v7.4.0 pure logic: version, automatic download setup state machine, auto-start decisions,
 * link handoff plan, the one-tap setup and server commands, the plain-language guide in
 * English and Bangla, and the v7.4 What's new text. No Android imports, so every rule here
 * is JVM-tested by Test110.
 */

object AppVersion11 {
    const val VERSION_NAME = "7.4.0"
    const val VERSION_CODE = 31
    const val USER_AGENT = "MusicPlayer/$VERSION_NAME (Android; com.masud.musicplayer)"
    const val TOOL_URL = AppVersion6.TOOL_URL
    const val DOWNLOADER_VERSION = "7.1.0"
}

object AutoSetupMath {
    const val TERMUX_MISSING = "termux_missing"
    const val PERMISSION_NEEDED = "permission_needed"
    const val RUNNING_SETUP = "running_setup"
    const val READY = "ready"
    const val FAILED = "failed"

    /** Minimum time between two automatic server start attempts. */
    const val COOLDOWN_MS = 20_000L
    const val PROBE_TIMEOUT_MS = 900
    const val SERVER_URL = "http://127.0.0.1:" + TermuxSpec.PORT + "/"
    const val SERVER_MARKER = "Music Player Downloader"

    /**
     * Setup state machine: permission needed -> Termux missing -> running setup -> ready.
     * [installed] Termux package present, [allowed] a Termux command was accepted before,
     * [serverUp] the local tool answers on port 8765.
     */
    fun state(installed: Boolean, allowed: Boolean, serverUp: Boolean): String = when {
        !installed -> TERMUX_MISSING
        serverUp -> READY
        !allowed -> PERMISSION_NEEDED
        else -> RUNNING_SETUP
    }

    /** Language key for a state, shown in the status chip. */
    fun stateKey(state: String): String = when (state) {
        TERMUX_MISSING -> "auto_setup_chip_missing"
        PERMISSION_NEEDED -> "auto_setup_chip_permission"
        RUNNING_SETUP -> "auto_setup_chip_running"
        READY -> "auto_setup_chip_ready"
        else -> "auto_setup_chip_need"
    }

    /** True when the app may start the tool itself without a tap. */
    fun shouldAutoStart(installed: Boolean, allowed: Boolean, serverUp: Boolean, nowMs: Long, lastAttemptMs: Long): Boolean {
        if (!installed || !allowed || serverUp) return false
        if (lastAttemptMs <= 0L) return true
        if (nowMs < lastAttemptMs) return true
        return nowMs - lastAttemptMs >= COOLDOWN_MS
    }

    /** True when the Download button should hand the link to the Termux tool by itself. */
    fun shouldUseTermux(installed: Boolean, allowed: Boolean, serverUp: Boolean, userForcedInApp: Boolean): Boolean {
        if (userForcedInApp || !installed) return false
        return allowed || serverUp
    }

    /** Kind and quality sent to the tool for one link. Video 144p to 1440p, else M4A quality. */
    fun handoffPlan(termuxVideo: Boolean, termuxQuality: String, inAppQuality: String): Pair<String, String> {
        if (termuxVideo) {
            val q = if (V6Spec.videoQualities.contains(termuxQuality)) termuxQuality else V6Spec.videoQualities.last()
            return "video" to q
        }
        return "audio" to inAppQuality
    }

    /** One-tap setup command: Python check, tool download if missing, allow external apps, start server. */
    val SETUP_COMMAND: String =
        "(grep -q 'allow-external-apps *= *true' " + TermuxSpec.HOME + "/.termux/termux.properties 2>/dev/null || " +
            "(mkdir -p " + TermuxSpec.HOME + "/.termux && echo 'allow-external-apps = true' >> " + TermuxSpec.HOME + "/.termux/termux.properties)); " +
            "termux-reload-settings; " +
            "command -v python3 >/dev/null 2>&1 || (pkg update -y >/dev/null 2>&1; pkg install -y python git); " +
            "termux-setup-storage; " +
            "[ -f " + TermuxSpec.SCRIPT + " ] || (rm -rf " + TermuxSpec.INSTALL_DIR + " && git clone --depth 1 https://github.com/masudredgaming-dot/music-player " + TermuxSpec.INSTALL_DIR + "); " +
            "bash " + TermuxSpec.INSTALL_DIR + "/downloader/install.sh; " +
            "[ -f " + TermuxSpec.SCRIPT + " ] && (python3 " + TermuxSpec.SCRIPT + " --serve-port " + TermuxSpec.PORT +
            " --status-dir " + TermuxSpec.STATUS_DIR + " >/dev/null 2>&1 &)"

    /** Starts only the status server when the tool is already installed. */
    val SERVER_COMMAND: String =
        "[ -f " + TermuxSpec.SCRIPT + " ] && (python3 " + TermuxSpec.SCRIPT + " --serve-port " + TermuxSpec.PORT +
            " --status-dir " + TermuxSpec.STATUS_DIR + " >/dev/null 2>&1 &)"

    fun setupIntent(): TermuxSpec.TermuxIntent = TermuxSpec.intentFor(SETUP_COMMAND, true)

    fun serverIntent(): TermuxSpec.TermuxIntent = TermuxSpec.intentFor(SERVER_COMMAND, true)

    /** Plain-language guide steps. Both languages, no em dash. */
    fun guideSteps(bangla: Boolean): String = if (bangla) {
        "১. লিংক পেস্ট করুন বা অন্য অ্যাপ থেকে শেয়ার করুন।\n" +
            "২. ডাউনলোড ট্যাপ করুন। অ্যাপ নিজেই লিংক আর কোয়ালিটি Termux-এর টুলে পাঠায়; Termux মোড আপনাআপনি চালু থাকে।\n" +
            "৩. ফাইল Music+ ফোল্ডারে সেভ হয়, আর শতাংশ, গতি আর বাকি সময় এই স্ক্রিনে লাইভ দেখায়।\n\n" +
            "একবার যা দরকার: ফোনে Termux ইনস্টল আর একবার অটো সেটআপ। এই দুই ধাপ শেষ হলে পরে আর কিছু করতে হয় না।\n\n" +
            "অটো সেটআপ নিজে কাজ না করলে নিচের Copy বাটনে সেটআপ কমান্ড কপি করুন, Termux খুলে পেস্ট করে একবার Enter চাপুন।"
    } else {
        "1. Paste a link or share one from another app.\n" +
            "2. Tap Download. The app sends the link and quality to the tool in Termux by itself; Termux mode turns on automatically.\n" +
            "3. The file is saved in the Music+ folder, and percent, speed and time left show live on this screen.\n\n" +
            "One time only: install Termux on the phone and run Auto setup once. After that you do not need to touch Termux.\n\n" +
            "If Auto setup cannot send the command, tap Copy setup command below, open Termux, paste it and press Enter once."
    }
}

/** v7.4.0 language keys (English and Bangla), added to LangStrings by V6Core. */
object V10Extra {
    val keys: Map<String, Pair<String, String>> = mapOf(
        "new_v74" to ("New in v7.4.0" to "নতুন (v7.4.0)"),
        "auto_setup" to ("Auto setup" to "অটো সেটআপ"),
        "auto_setup_chip_ready" to ("Downloader ready" to "ডাউনলোডার প্রস্তুত"),
        "auto_setup_chip_need" to ("Setup needed" to "সেটআপ দরকার"),
        "auto_setup_chip_running" to ("Setting up..." to "সেটআপ চলছে..."),
        "auto_setup_chip_permission" to ("Permission needed" to "অনুমতি দরকার"),
        "auto_setup_chip_missing" to ("Termux missing" to "Termux নেই"),
        "auto_setup_sent" to (
            "Auto setup started in Termux. This can take 1 to 3 minutes." to
                "Termux-এ অটো সেটআপ শুরু হয়েছে। ১ থেকে ৩ মিনিট লাগতে পারে।"
            ),
        "auto_setup_denied" to (
            "Termux did not accept the command yet. The setup command was copied: paste it once in Termux, or open the guide." to
                "Termux এখনো কমান্ড নেয়নি। সেটআপ কমান্ড কপি করা হয়েছে: Termux-এ একবার পেস্ট করুন, বা গাইড খুলুন।"
            ),
        "auto_setup_copied" to (
            "Setup command copied. Paste it in Termux and press Enter once." to
                "সেটআপ কমান্ড কপি হয়েছে। Termux-এ পেস্ট করে একবার Enter চাপুন।"
            ),
        "auto_setup_ready" to ("Downloader ready" to "ডাউনলোডার প্রস্তুত"),
        "auto_setup_waiting" to (
            "Setting up in Termux, please wait..." to
                "Termux-এ সেটআপ চলছে, অপেক্ষা করুন..."
            ),
        "auto_setup_auto_on" to (
            "Downloader is ready. Links now go to Termux automatically." to
                "ডাউনলোডার প্রস্তুত। লিংক এখন নিজে থেকেই Termux-এ যাবে।"
            ),
        "guide_title" to ("How download works" to "ডাউনলোড কীভাবে কাজ করে"),
        "guide_copy" to ("Copy setup command" to "সেটআপ কমান্ড কপি করুন"),
        "guide_open_termux" to ("Open Termux" to "Termux খুলুন"),
        "guide_ok" to ("Got it" to "বুঝেছি"),
        "how_download_works" to ("How download works" to "ডাউনলোড কীভাবে কাজ করে")
    )
}

/** v7.4.0 What's new card text (English, 12 points, no em dash). */
object WhatsNew74 {
    const val VERSION = AppVersion11.VERSION_NAME
    val points: List<String> = listOf(
        "One-tap Auto setup on the Download screen. It opens Termux through RUN_COMMAND and runs the whole setup: check or install Python, download the downloader tool if it is missing, allow external apps, and start the status server on 127.0.0.1:8765.",
        "Clear live states in the Download card: permission needed, Termux missing, setting up, and downloader ready. The status chip updates by itself as the setup finishes.",
        "Auto-start: when the app opens, or when Download is opened, and permission was given before, the app checks 127.0.0.1:8765 and starts the tool through Termux by itself when it is not running. Attempts have a 20 second cooldown.",
        "Automatic link handoff: when the tool is ready, Termux mode turns on by itself and the Download button sends the pasted link and the chosen quality (M4A or MP4 144p to 1440p) to the tool. Live percent, speed and time left still come from the status server.",
        "If the tool is not ready, the Download button keeps the in-app downloader and shows the Auto setup button. You never need to type Python or run a terminal command by hand.",
        "New How download works guide in English and Bangla with 3 simple steps, what is needed once (Termux installed and one Auto setup), and a Copy setup command button as the fallback when RUN_COMMAND is not allowed.",
        "Honest RUN_COMMAND limit: Termux only accepts RUN_COMMAND after allow-external-apps = true is set once inside Termux. The Auto setup command sets that line for next time, and when Termux refuses the first command the app copies the setup command and explains the one paste step.",
        "The setup command is idempotent: it checks Python, installs git and python only when missing, clones the tool only when the script is missing, runs install.sh for yt-dlp, and starts only the status server when it is already installed.",
        "The old one-time setup dialog and Copy setup commands stay behind the guide as a fallback. No manual Python step is needed after the first setup.",
        "Settings, widgets, player, themes, languages and all earlier downloads work as before. Personal app only, no premium, ads or analytics.",
        "Version 7.4.0 (versionCode 31). Same package com.masud.musicplayer, same fixed debug key, framework-only Kotlin with empty dependencies, build.sh unchanged.",
        "Tests: Test26, Test30, Test40, Test50, Test60, Test70, Test80, Test90 and Test100 stay green. New Test110 covers the setup state machine, auto-start decisions, link handoff, commands, guide strings and wiring."
    )
    val pointsBn: List<String> = listOf(
        "Download স্ক্রিনে এক-ট্যাপ অটো সেটআপ। RUN_COMMAND দিয়ে Termux খুলে পুরো সেটআপ নিজেই চালায়: Python দেখা বা ইনস্টল, টুল না থাকলে ডাউনলোড, বাইরের অ্যাপের অনুমতি, আর 127.0.0.1:8765-এ স্টেটাস সার্ভার চালু।",
        "Download কার্ডে স্পষ্ট লাইভ অবস্থা: অনুমতি দরকার, Termux নেই, সেটআপ চলছে, আর ডাউনলোডার প্রস্তুত। সেটআপ শেষ হলে স্টেটাস চিপ নিজেই বদলায়।",
        "অটো-স্টার্ট: অ্যাপ খুললে বা Download খুললে, আগে অনুমতি দেওয়া থাকলে, অ্যাপ 127.0.0.1:8765 দেখে আর টুল না চললে Termux দিয়ে নিজেই চালু করে। পরপর চেষ্টার মাঝে ২০ সেকেন্ড বিরতি থাকে।",
        "নিজে থেকে লিংক পাঠানো: টুল প্রস্তুত থাকলে Termux মোড নিজেই চালু হয় আর Download বাটন পেস্ট করা লিংক ও বাছাই করা কোয়ালিটি (M4A বা MP4 ১৪৪p থেকে ১৪৪০p) টুলে পাঠায়। শতাংশ, গতি আর বাকি সময় আগের মতো স্টেটাস সার্ভার থেকে আসে।",
        "টুল প্রস্তুত না থাকলে Download বাটন অ্যাপের নিজের ডাউনলোডারই ব্যবহার করে আর অটো সেটআপ বাটন দেখায়। Python বা টার্মিনাল কমান্ড নিজে হাতে লিখতে হয় না।",
        "নতুন How download works গাইড English ও বাংলায়, ৩টি সহজ ধাপ, একবার কী দরকার (Termux ইনস্টল আর একবার অটো সেটআপ), আর RUN_COMMAND না চললে ফলব্যাক Copy setup command বাটন।",
        "সৎ RUN_COMMAND সীমা: Termux-এ একবার allow-external-apps = true না থাকলে RUN_COMMAND নেয় না। অটো সেটআপ কমান্ড পরের জন্য ওই লাইন যোগ করে; প্রথম কমান্ড Termux না নিলে অ্যাপ সেটআপ কমান্ড কপি করে একবার পেস্টের ধাপ বলে দেয়।",
        "সেটআপ কমান্ড বারবার চালানো যায়: Python দেখে, দরকার হলেই git আর python ইনস্টল করে, স্ক্রিপ্ট না থাকলেই টুল ক্লোন করে, yt-dlp-র জন্য install.sh চালায়, আর টুল আগে থেকে থাকলে শুধু স্টেটাস সার্ভার চালু করে।",
        "আগের একবারের সেটআপ ডায়ালগ আর Copy setup commands গাইডের ভেতরে ফলব্যাক হিসেবে থাকে। প্রথম সেটআপের পরে আর Python নিয়ে কাজ করতে হয় না।",
        "সেটিংস, widget, প্লেয়ার, থিম, ভাষা আর আগের সব ডাউনলোড আগের মতোই কাজ করে। শুধু ব্যক্তিগত ব্যবহার, প্রিমিয়াম, বিজ্ঞাপন বা অ্যানালিটিক্স নেই।",
        "সংস্করণ 7.4.0 (versionCode 31)। একই প্যাকেজ com.masud.musicplayer, একই ফিক্সড কী, খালি dependencies-সহ framework-only Kotlin, build.sh অপরিবর্তিত।",
        "পরীক্ষা: Test26, Test30, Test40, Test50, Test60, Test70, Test80, Test90 আর Test100 পাস থাকে। নতুন Test110 সেটআপ স্টেট মেশিন, অটো-স্টার্ট সিদ্ধান্ত, লিংক হ্যান্ডঅফ, কমান্ড, গাইডের লেখা আর ওয়্যারিং পরীক্ষা করে।"
    )

    fun numberedText(): String = points.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    fun numberedTextBn(): String = pointsBn.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
}
