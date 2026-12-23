package com.masud.musicplayer

fun main() {
    var pass = 0
    var fail = 0
    fun check(name: String, cond: Boolean, detail: String = "") {
        if (cond) { pass++; println("PASS $name") } else { fail++; println("FAIL $name  $detail") }
    }

    // ---------- version compare + release parsing (v3.0.0) ----------
    check("3.0.0 newer than 2.6.0", ReleaseParser.isNewer("3.0.0", "2.6.0"))
    check("2.6.0 not newer than 3.0.0", !ReleaseParser.isNewer("2.6.0", "3.0.0"))
    check("3.0.0 equal not newer", !ReleaseParser.isNewer("3.0.0", "3.0.0"))
    check("3.0.1 newer than 3.0.0", ReleaseParser.isNewer("3.0.1", "3.0.0"))
    check("3.10.0 newer than 3.0.0", ReleaseParser.isNewer("3.10.0", "3.0.0"))
    check("versionFromTag v3.0.0", ReleaseParser.versionFromTag("v3.0.0") == "3.0.0")
    check("compare equal", ReleaseParser.compareVersions("3.0", "3.0.0") == 0)
    check("formatSize 1.8 MB", ReleaseParser.formatSize(1891642) == "1.8 MB")
    val notes = ReleaseParser.numberedNotes("1. First\n2. Second\n- Third")
    check("numbered notes parsed", notes == listOf("First", "Second", "Third"), notes.toString())

    // ---------- StatsMath ----------
    val t0 = 1_700_000_000_000L
    val day = StatsMath.dayKey(t0)
    var snap = StatsMath.Snapshot()
    snap = StatsMath.addListening(snap, t0, 60_000L)
    snap = StatsMath.addListening(snap, t0, 30_000L)
    check("stats total accumulates", snap.totalMs == 90_000L, "${snap.totalMs}")
    check("stats day bucket", snap.days[day] == 90_000L, "${snap.days}")
    snap = StatsMath.addListening(snap, t0 + 2 * StatsMath.DAY_MS, 45_000L)
    check("stats two days", snap.days.size == 2 && snap.totalMs == 135_000L)
    var old = StatsMath.Snapshot(days = mapOf((day - 60) to 5_000L, (day - 59) to 7_000L))
    old = StatsMath.addListening(old, t0, 1_000L)
    check("stats trims old days", !old.days.containsKey(day - 60) && !old.days.containsKey(day - 59) && old.days.containsKey(day), old.days.toString())
    old = StatsMath.addListening(old, t0, 0L)
    check("stats ignores zero delta", old.totalMs == 1_000L)

    var plays = StatsMath.Snapshot()
    plays = StatsMath.addPlay(plays, 11L)
    plays = StatsMath.addPlay(plays, 11L)
    plays = StatsMath.addPlay(plays, 22L)
    check("stats plays total", plays.plays == 3)
    check("stats song play count", plays.songPlays[11L] == 2 && plays.songPlays[22L] == 1)

    val days = mapOf(day to 20_000L, (day - 1) to 10_000L, (day - 6) to 5_000L, (day - 7) to 99_000L)
    val week = StatsMath.lastNDays(days, day, 7)
    check("last 7 days length", week.size == 7)
    check("last 7 days oldest first", week.first().first == day - 6 && week.last().first == day)
    check("last 7 days values", week.last().second == 20_000L && week[5].second == 10_000L && week.first().second == 5_000L)
    check("last 7 days zero fill", week[3].second == 0L)
    check("sum last 7 days", StatsMath.sumLastDays(days, day, 7) == 35_000L)
    check("sum last 30 days includes older", StatsMath.sumLastDays(days, day, 30) == 134_000L)
    check("sum last 0 days", StatsMath.sumLastDays(days, day, 0) == 0L)

    check("format 2h 14m", StatsMath.formatListening(2L * 3600_000L + 14L * 60_000L) == "2h 14m")
    check("format 3h", StatsMath.formatListening(3L * 3600_000L + 20_000L) == "3h")
    check("format 14m", StatsMath.formatListening(14L * 60_000L + 40_000L) == "14m")
    check("format 45s", StatsMath.formatListening(45_000L) == "45s")
    check("format 0", StatsMath.formatListening(0L) == "0m")
    check("format negative", StatsMath.formatListening(-5_000L) == "0m")

    val top = StatsMath.topN(mapOf(1L to 5, 2L to 9, 3L to 5, 4L to 0, 5L to 12), 3)
    check("topN order and size", top == listOf(5L to 12, 2L to 9, 1L to 5), top.toString())
    check("topN zero excluded", StatsMath.topN(mapOf(4L to 0), 5).isEmpty())
    check("topN n larger", StatsMath.topN(mapOf(1L to 1), 5).size == 1)
    val bars = StatsMath.barFractions(listOf(0L, 50L, 100L))
    check("bar fractions", bars[0] == 0.02f && bars[1] == 0.5f && bars[2] == 1f, bars.toString())
    check("bar fractions all zero", StatsMath.barFractions(listOf(0L, 0L)).all { it == 0f })
    check("bar fractions small gets visible min", StatsMath.barFractions(listOf(1L, 1000L))[0] >= 0.02f)
    check("day letter is one char", StatsMath.dayLetter(day).length == 1)

    // ---------- AbRepeatMath ----------
    var ab = AbRepeatMath.Range()
    check("AB off by default", !ab.hasA && !ab.isActive)
    check("AB shouldLoop false when off", !AbRepeatMath.shouldLoop(ab, 999_999L))
    ab = AbRepeatMath.setA(ab, 30_000L, 200_000L)
    check("AB A set", ab.hasA && ab.aMs == 30_000L && !ab.isActive)
    ab = AbRepeatMath.setB(ab, 45_000L, 200_000L)
    check("AB B set active", ab.isActive && ab.aMs == 30_000L && ab.bMs == 45_000L)
    check("AB loop before B false", !AbRepeatMath.shouldLoop(ab, 44_999L))
    check("AB loop at B true", AbRepeatMath.shouldLoop(ab, 45_000L))
    check("AB loop after B true", AbRepeatMath.shouldLoop(ab, 90_000L))
    check("AB fractions", AbRepeatMath.fractions(ab, 200_000L) == (0.15f to 0.225f))

    var bad = AbRepeatMath.setA(AbRepeatMath.Range(), 0L, 200_000L)
    bad = AbRepeatMath.setB(bad, 500L, 200_000L)
    check("AB B too close rejected", !bad.isActive && bad.hasA)
    check("AB short track rejected", !AbRepeatMath.setA(AbRepeatMath.Range(), 0L, 500L).hasA)
    check("AB setA clamps near end", AbRepeatMath.setA(AbRepeatMath.Range(), 250_000L, 200_000L).aMs == 199_000L)
    check("AB setB clamps to duration", AbRepeatMath.setB(ab, 999_999L, 200_000L).bMs == 200_000L)

    var cyc = AbRepeatMath.Range()
    var res = AbRepeatMath.cycle(cyc, 10_000L, 100_000L)
    check("AB cycle 1 sets A", res.first.hasA && !res.first.isActive)
    cyc = res.first
    res = AbRepeatMath.cycle(cyc, 25_000L, 100_000L)
    check("AB cycle 2 sets B active", res.first.isActive && res.first.bMs == 25_000L)
    cyc = res.first
    res = AbRepeatMath.cycle(cyc, 30_000L, 100_000L)
    check("AB cycle 3 clears", !res.first.hasA && !res.first.isActive)
    cyc = AbRepeatMath.setA(AbRepeatMath.Range(), 20_000L, 100_000L)
    res = AbRepeatMath.cycle(cyc, 20_500L, 100_000L)
    check("AB cycle B too close stays at A", !res.first.isActive && res.first.hasA)
    check("AB label active", AbRepeatMath.setB(AbRepeatMath.Range(30_000L), 45_000L, 200_000L).label == "A-B 0:30 – 0:45")
    check("AB clock hours", AbRepeatMath.clock(3_725_000L) == "1:02:05")
    check("AB clock minutes", AbRepeatMath.clock(65_000L) == "1:05")
    check("AB fractions null when off", AbRepeatMath.fractions(AbRepeatMath.Range(), 200_000L) == null)

    // ---------- SleepTimerMath ----------
    check("sleep presets", SleepTimerMath.presets.toList() == listOf(10, 15, 30, 45, 60, 90))
    check("sleep fade off", SleepTimerMath.fadeMs(600_000L, false) == 0L)
    val fade = SleepTimerMath.fadeMs(600_000L, true)
    check("sleep fade capped 8s", fade == 8_000L, "$fade")
    val shortFade = SleepTimerMath.fadeMs(6_000L, true)
    check("sleep short total fade within total", shortFade in 1..6_000L, "$shortFade")
    check("sleep delay positive", SleepTimerMath.delayBeforeFade(600_000L, 8_000L) == 592_000L)
    check("sleep delay never negative", SleepTimerMath.delayBeforeFade(1_000L, 8_000L) == 0L)
    check("sleep end of song", SleepTimerMath.shouldStopAtSongEnd(SleepTimerMath.MODE_END_OF_SONG) && !SleepTimerMath.shouldStopAtSongEnd(SleepTimerMath.MODE_TIME))
    check("sleep end of queue stops when no next", SleepTimerMath.shouldStopAtQueueEnd(SleepTimerMath.MODE_END_OF_QUEUE, false))
    check("sleep end of queue continues with next", !SleepTimerMath.shouldStopAtQueueEnd(SleepTimerMath.MODE_END_OF_QUEUE, true))
    check("sleep end of queue mode only", !SleepTimerMath.shouldStopAtQueueEnd(SleepTimerMath.MODE_TIME, false))
    check("sleep format 1:05", SleepTimerMath.formatRemaining(65_000L) == "1:05")
    check("sleep format 0:00", SleepTimerMath.formatRemaining(0L) == "0:00")
    check("sleep format rounds up", SleepTimerMath.formatRemaining(1_200L) == "0:02")
    check("sleep format hours", SleepTimerMath.formatRemaining(3_725_000L) == "1:02:05")
    check("sleep label time", SleepTimerMath.label(SleepTimerMath.MODE_TIME, 65_000L) == "Sleep in 1:05")
    check("sleep label song", SleepTimerMath.label(SleepTimerMath.MODE_END_OF_SONG, 0L) == "Sleep: end of this song")
    check("sleep label queue", SleepTimerMath.label(SleepTimerMath.MODE_END_OF_QUEUE, 0L) == "Sleep: end of queue")
    check("sleep label off empty", SleepTimerMath.label(SleepTimerMath.MODE_OFF, 0L).isEmpty())
    check("sleep modeForMinutes", SleepTimerMath.modeForMinutes(15) == SleepTimerMath.MODE_TIME && SleepTimerMath.modeForMinutes(0) == SleepTimerMath.MODE_OFF)

    // ---------- QueueMath ----------
    val durations = listOf(100_000L, 200_000L, 300_000L, 400_000L)
    check("queue remaining from index 0", QueueMath.remainingMs(durations, 0) == 900_000L)
    check("queue remaining from index 1", QueueMath.remainingMs(durations, 1) == 700_000L)
    check("queue remaining from last", QueueMath.remainingMs(durations, 3) == 0L)
    check("queue remaining empty", QueueMath.remainingMs(emptyList(), 0) == 0L)
    check("queue remaining negative index", QueueMath.remainingMs(durations, -1) == 1_000_000L)
    check("queue upcoming indices", QueueMath.upcomingIndices(4, 1) == listOf(0, 2, 3))
    check("queue upcoming empty", QueueMath.upcomingIndices(0, 0).isEmpty())
    check("queue upcoming all when none playing", QueueMath.upcomingIndices(2, -1) == listOf(0, 1))

    val batch = QueueMath.parseBatchLinks(
        "https://youtu.be/abc12345678\nhttps://facebook.com/x/videos/1\n  https://youtu.be/abc12345678  \r\nnot a link https://www.tiktok.com/@a/video/123.\nftp://nope http://")
    check("batch finds http links", batch.size == 3, batch.toString())
    check("batch keeps order", batch[0].startsWith("https://youtu.be/abc") && batch[1].contains("facebook"))
    check("batch removes duplicates", batch.count { it.contains("abc12345678") } == 1)
    check("batch strips trailing dot", batch[2] == "https://www.tiktok.com/@a/video/123", batch[2])
    check("batch empty text", QueueMath.parseBatchLinks("   \n  ").isEmpty())
    check("batch single link", QueueMath.parseBatchLinks("https://example.com/a.mp3").size == 1)

    // ---------- ResumeMath ----------
    check("resume 10 min boundary", ResumeMath.isLongTrack(600_000L) && !ResumeMath.isLongTrack(599_999L))
    check("resume valid middle", ResumeMath.shouldResume(600_000L, 120_000L))
    check("resume ignores short track", !ResumeMath.shouldResume(300_000L, 120_000L))
    check("resume ignores near start", !ResumeMath.shouldResume(600_000L, 10_000L))
    check("resume ignores near end", !ResumeMath.shouldResume(600_000L, 590_000L))
    check("resume position valid", ResumeMath.resumePosition(600_000L, 120_000L) == 120_000L)
    check("resume position invalid is zero", ResumeMath.resumePosition(600_000L, 10_000L) == 0L)
    check("resume position short track zero", ResumeMath.resumePosition(200_000L, 100_000L) == 0L)
    check("resume save valid", ResumeMath.positionToSave(600_000L, 120_000L) == 120_000L)
    check("resume save near end -1", ResumeMath.positionToSave(600_000L, 599_000L) == -1L)

    // ---------- Themes ----------
    check("8 theme presets", ThemePresets.all.size == 12, "${ThemePresets.all.size}")
    check("theme ids unique", ThemePresets.all.map { it.id }.toSet().size == 12)
    check("new theme galaxy", ThemePresets.find(ThemePresets.GALAXY).label == "Galaxy Violet")
    check("new theme forest", ThemePresets.find(ThemePresets.FOREST).label == "Forest Mint")
    check("new theme candy", ThemePresets.find(ThemePresets.CANDY).label == "Candy Rose")
    check("new theme gold", ThemePresets.find(ThemePresets.GOLD).label == "Golden Amber")
    check("theme find fallback", ThemePresets.find("nope").id == ThemePresets.NEON)
    check("theme next wraps", ThemePresets.next(ThemePresets.COBALT).id == ThemePresets.NEON)
    check("theme next advances", ThemePresets.next(ThemePresets.MONO).id == ThemePresets.GALAXY)
    check("theme accent differs dark/light", ThemePresets.accent(ThemePresets.GALAXY, true) != ThemePresets.accent(ThemePresets.GALAXY, false))
    check("theme labels non blank", ThemePresets.all.all { it.label.isNotBlank() && it.blurb.isNotBlank() })

    // ---------- What's new ----------
    check("whats new version", WhatsNew30.VERSION == "3.0.0")
    check("whats new notes count", WhatsNew30.notes.size == 13, "${WhatsNew30.notes.size}")
    val txt = WhatsNew30.numberedText()
    check("whats new numbered text", txt.startsWith("1. ") && txt.lines().size == 13 && txt.lines().last().startsWith("13. "))
    check("whats new has icon and stats", txt.contains("icon") && txt.contains("Listening Stats") && txt.contains("A-B repeat"))
    check("whats new no em dash", !txt.contains("—"))
    check("whats new covers all v3 features", txt.contains("Resume memory") && txt.contains("Global search") && txt.contains("Batch downloads") && txt.contains("Sleep timer") && txt.contains("Animations") && txt.contains("Downloads folder") && txt.contains("shortcuts"))

    println("TOTAL PASS=$pass FAIL=$fail")
    if (fail > 0) kotlin.system.exitProcess(1)
}
