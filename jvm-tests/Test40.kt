package com.masud.musicplayer

fun main() {
    var pass = 0
    var fail = 0
    fun check(name: String, cond: Boolean, detail: String = "") {
        if (cond) { pass++; println("PASS $name") } else { fail++; println("FAIL $name  $detail") }
    }

    // ---------- version 4.0.0 ----------
    check("4.0.0 newer than 3.0.0", ReleaseParser.isNewer("4.0.0", "3.0.0"))
    check("3.0.0 not newer than 4.0.0", !ReleaseParser.isNewer("3.0.0", "4.0.0"))
    check("versionFromTag v4.0.0", ReleaseParser.versionFromTag("v4.0.0") == "4.0.0")

    // ---------- AutoDjMath ----------
    val t = listOf(
        AutoDjMath.Track(1L, "Arijit", "Aashiqui", false),
        AutoDjMath.Track(2L, "arijit", "  Other Album ", false),
        AutoDjMath.Track(3L, "Neha", "Aashiqui", false),
        AutoDjMath.Track(4L, "Neha", "Album X", true),
        AutoDjMath.Track(5L, "Sonu", "Album Y", false),
        AutoDjMath.Track(6L, "Sonu", "Album Y", false),
        AutoDjMath.Track(7L, "New", "Album Z", false)
    )
    val cur = AutoDjMath.Track(1L, "Arijit", "Aashiqui", false)
    val b1 = AutoDjMath.nextBatch(cur, t, avoid = setOf(1L), favoriteIds = emptySet(), limit = 10)
    check("autodj artist first", b1.isNotEmpty() && b1[0] == 2L, b1.toString())
    check("autodj same album second", b1.size > 1 && b1[1] == 3L, b1.toString())
    check("autodj skips blocked", !b1.contains(4L), b1.toString())
    check("autodj no duplicates", b1.size == b1.toSet().size)
    check("autodj avoids queued", !b1.contains(1L))
    check("autodj includes everything else", b1.containsAll(listOf(5L, 6L, 7L)), b1.toString())

    val b2 = AutoDjMath.nextBatch(cur, t, avoid = setOf(1L, 2L), favoriteIds = setOf(6L), limit = 2)
    check("autodj respects avoid", !b2.contains(2L), b2.toString())
    check("autodj respects limit", b2.size == 2, b2.toString())
    check("autodj favorite preferred in fallback", b2[0] == 3L && b2[1] == 6L, b2.toString())

    val b3 = AutoDjMath.nextBatch(cur, t, avoid = setOf(1L, 2L, 3L), favoriteIds = setOf(7L), limit = 3)
    check("autodj favorites before others", b3.first() == 7L, b3.toString())
    check("autodj fallback skips blocked", !b3.contains(4L) && b3.size == 3, b3.toString())

    check("autodj empty library", AutoDjMath.nextBatch(cur, emptyList(), setOf(1L), setOf(), 5).isEmpty())
    check("autodj limit zero", AutoDjMath.nextBatch(cur, t, setOf(1L), setOf(), 0).isEmpty())
    check("autodj null current still returns songs", AutoDjMath.nextBatch(null, t, setOf(), setOf(), 5).size == 5)
    check("autodj normalize", AutoDjMath.normalize("  Arijit   Singh ") == "arijit singh")
    check("autodj all avoided returns empty", AutoDjMath.nextBatch(cur, t, t.map { it.id }.toSet(), setOf(), 5).isEmpty())
    check("autodj only blocked returns empty", AutoDjMath.nextBatch(null, listOf(AutoDjMath.Track(9L, "x", "y", true)), setOf(), setOf(), 5).isEmpty())

    // shouldExtend rules
    check("autodj extends when on", AutoDjMath.shouldExtend(true, false, true))
    check("autodj stays off when disabled", !AutoDjMath.shouldExtend(false, false, true))
    check("autodj no extend on repeat one", !AutoDjMath.shouldExtend(true, true, true))
    check("autodj no extend without current", !AutoDjMath.shouldExtend(true, false, false))

    // ---------- HistoryMath ----------
    val now = 1_700_000_000_000L
    var h = HistoryMath.add(emptyList(), 5L, now)
    check("history add first", h.size == 1 && h[0].songId == 5L && h[0].atMs == now)
    h = HistoryMath.add(h, 6L, now + 1000L)
    check("history newest first", h[0].songId == 6L && h[1].songId == 5L)
    var hh = emptyList<HistoryMath.Entry>()
    for (i in 1..80) hh = HistoryMath.add(hh, i.toLong(), now + i * 1000L)
    check("history capped at max", hh.size == HistoryMath.MAX, "${hh.size}")
    check("history keeps newest", hh[0].songId == 80L && hh.last().songId == 80L - HistoryMath.MAX + 1)
    check("history add different max", HistoryMath.add(h, 9L, now + 2000L, max = 2).map { it.songId } == listOf(9L, 6L))
    check("history add max zero", HistoryMath.add(h, 9L, now, 0).isEmpty())
    check("history latest sorts and limits", HistoryMath.latest(listOf(
        HistoryMath.Entry(1L, now), HistoryMath.Entry(2L, now + 5000L), HistoryMath.Entry(3L, now + 2000L)
    ), 2).map { it.songId } == listOf(2L, 3L))
    check("history latest zero limit", HistoryMath.latest(h, 0).isEmpty())

    check("history label just now", HistoryMath.relativeLabel(now, now) == "just now")
    check("history label future safe", HistoryMath.relativeLabel(now + 5000L, now) == "just now")
    check("history label 12 min", HistoryMath.relativeLabel(now - 12 * 60_000L, now) == "12 min ago")
    check("history label 59 min", HistoryMath.relativeLabel(now - 59 * 60_000L, now) == "59 min ago")
    check("history label 3 hr", HistoryMath.relativeLabel(now - 3 * 3_600_000L, now) == "3 hr ago")
    check("history label yesterday", HistoryMath.relativeLabel(now - 30 * 3_600_000L, now) == "yesterday")
    check("history label days", HistoryMath.relativeLabel(now - 3 * 86_400_000L, now) == "3 days ago")

    // ---------- StorageMath ----------
    check("bytes 0", StorageMath.formatBytes(0) == "0 B")
    check("bytes 512", StorageMath.formatBytes(512) == "512 B")
    check("bytes negative safe", StorageMath.formatBytes(-5) == "0 B")
    check("bytes 1 KB", StorageMath.formatBytes(1024) == "1.0 KB")
    check("bytes 2.5 MB", StorageMath.formatBytes(2_621_440) == "2.5 MB", StorageMath.formatBytes(2_621_440))
    check("bytes 1.50 GB", StorageMath.formatBytes(1_610_612_736L) == "1.50 GB", StorageMath.formatBytes(1_610_612_736L))

    // ---------- ThemePresets (12) ----------
    check("theme count 12", ThemePresets.all.size == 12, "${ThemePresets.all.size}")
    check("theme ids unique", ThemePresets.all.map { it.id }.toSet().size == 12)
    check("theme new crimson", ThemePresets.find(ThemePresets.CRIMSON).label == "Royal Crimson")
    check("theme new rose", ThemePresets.find(ThemePresets.ROSE).label == "Rose Gold")
    check("theme new lime", ThemePresets.find(ThemePresets.LIME).label == "Cyber Lime")
    check("theme new cobalt", ThemePresets.find(ThemePresets.COBALT).label == "Electric Cobalt")
    check("theme next from gold", ThemePresets.next(ThemePresets.GOLD).id == ThemePresets.CRIMSON)
    check("theme next wraps from cobalt", ThemePresets.next(ThemePresets.COBALT).id == ThemePresets.NEON)
    check("theme next from mono", ThemePresets.next(ThemePresets.MONO).id == ThemePresets.GALAXY)
    check("theme accent differs dark and light", ThemePresets.all.all { ThemePresets.accent(it.id, true) != ThemePresets.accent(it.id, false) })
    check("theme labels non blank", ThemePresets.all.all { it.label.isNotBlank() && it.blurb.isNotBlank() })

    // ---------- WhatsNew40 ----------
    val w = WhatsNew40
    check("whats new 40 version", w.VERSION == "4.0.0")
    check("whats new 40 points", w.points.size == 11, "${w.points.size}")
    val txt = w.numberedText()
    check("whats new 40 numbered", txt.startsWith("1. ") && txt.lines().size == 11 && txt.lines().last().startsWith("11. "))
    check("whats new 40 no em dash", !txt.contains("—"))
    check("whats new 40 mentions guide fix", txt.contains("Guide crash fixed"))
    check("whats new 40 mentions auto dj", txt.contains("Auto DJ") && txt.contains("Play similar"))
    check("whats new 40 mentions recent plays", txt.contains("Recent plays"))
    check("whats new 40 mentions notification", txt.contains("Notification"))
    check("whats new 40 mentions search and greeting", txt.contains("search bar") && txt.contains("greets"))
    check("whats new 40 mentions cache", txt.contains("Cache"))
    check("whats new 40 mentions themes", txt.contains("12 in total") && txt.contains("Royal Crimson") && txt.contains("Electric Cobalt"))
    check("whats new 40 mentions backdrop and stars", txt.contains("stars") && txt.contains("aurora"))
    check("whats new 40 mentions swipe up", txt.contains("Swipe up"))
    check("whats new 40 mentions version 4.0.0", txt.contains("Version 4.0.0") && txt.contains("versionCode 24"))
    check("whats new 40 no Korean", !txt.contains("기본"))
    check("whats new 40 no empty lines", w.points.all { it.isNotBlank() })

    println("TOTAL PASS=$pass FAIL=$fail")
    if (fail > 0) kotlin.system.exitProcess(1)
}
