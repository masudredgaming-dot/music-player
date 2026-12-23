package com.masud.musicplayer

fun main() {
    var pass = 0
    var fail = 0
    fun check(name: String, cond: Boolean, detail: String = "") {
        if (cond) { pass++; println("PASS $name") } else { fail++; println("FAIL $name  $detail") }
    }

    // ---------- version constants ----------
    check("v5 version name", AppVersion.VERSION_NAME == "5.0.0")
    check("v5 version code", AppVersion.VERSION_CODE == 25)
    check("v5 user agent uses version", AppVersion.USER_AGENT.contains("5.0.0"))
    check("v5 whats new version", WhatsNew50.VERSION == "5.0.0")
    check("v5 whats new 11 points", WhatsNew50.points.size == 11, "${WhatsNew50.points.size}")
    val wtxt = WhatsNew50.numberedText()
    check("v5 whats new numbered", wtxt.startsWith("1. ") && wtxt.lines().size == 11)
    check("v5 whats new no em dash", !wtxt.contains("—"))
    check("v5 whats new mentions colour cycle", wtxt.contains("Colour cycle") && wtxt.contains("4.5:1"))

    // ---------- OKLCH palette: 360 steps, contrast >= 4.5:1 ----------
    val darkBgs = intArrayOf(
        0xFF0C0812.toInt(), 0xFF2A1020.toInt(), 0xFF321A28.toInt(), 0xFF4A2238.toInt(),
        0xFF0A1E2A.toInt(), 0xFF2A1614.toInt(), 0xFF101020.toInt()
    )
    val lightBgs = intArrayOf(
        0xFFFFF8FC.toInt(), 0xFFFFCEDC.toInt(), 0xFFFFE6EE.toInt(), 0xFFFFFFFF.toInt(),
        0xFFE6FAF4.toInt(), 0xFFFFEFD8.toInt(), 0xFFDCD0FA.toInt()
    )
    var darkOk = true
    var lightOk = true
    var darkDetail = ""
    var lightDetail = ""
    for (h in 0 until 360) {
        val d = OklchMath.accentForHue(h.toFloat(), true)
        val l = OklchMath.accentForHue(h.toFloat(), false)
        for (bg in darkBgs) {
            val c = OklchMath.contrast(d, bg)
            if (c < 4.5f) { darkOk = false; if (darkDetail.isEmpty()) darkDetail = "h=$h c=$c vs ${Integer.toHexString(bg)}" }
        }
        for (bg in lightBgs) {
            val c = OklchMath.contrast(l, bg)
            if (c < 4.5f) { lightOk = false; if (lightDetail.isEmpty()) lightDetail = "h=$h c=$c vs ${Integer.toHexString(bg)}" }
        }
    }
    check("oklch dark contrast >= 4.5 at all 360 steps", darkOk, darkDetail)
    check("oklch light contrast >= 4.5 at all 360 steps", lightOk, lightDetail)
    check("oklch palette 180 steps", CycleMath.palette(true).size == 180 && CycleMath.palette(false).size == 180)
    check("oklch dark accent is bright", OklchMath.relativeLuminance(CycleMath.colorAtStep(0, true)) > 0.3f)
    check("oklch light accent is deep", OklchMath.relativeLuminance(CycleMath.colorAtStep(0, false)) < 0.2f)
    check("oklch hue wraps 360", OklchMath.accentForHue(0f, true) == OklchMath.accentForHue(360f, true))
    check("oklch negative hue safe", OklchMath.accentForHue(-40f, true) == OklchMath.accentForHue(320f, true))
    check("oklch stage hue offset 120", OklchMath.stageHue(300f) == 60f && OklchMath.stageHue(30f) == 150f)
    check("oklch chroma band constants", OklchMath.CHROMA_MIN == 0.12f && OklchMath.CHROMA_MAX == 0.18f)
    check("cycle step at hue 90", CycleMath.stepForHue(90f) == 45)
    check("cycle step at hue 359", CycleMath.stepForHue(359f) == 0)
    check("cycle phase at half period", kotlin.math.abs(CycleMath.phaseAt(30_000L, 60) - 0.5f) < 0.001f)
    check("cycle phase wraps", kotlin.math.abs(CycleMath.phaseAt(61_500L, 60) - 0.025f) < 0.001f)
    check("cycle hue at 15s of 60s", kotlin.math.abs(CycleMath.hueAtElapsed(15_000L, 60) - 90f) < 0.01f)
    check("cycle hue starts at given hue", kotlin.math.abs(CycleMath.hueAtElapsed(15_000L, 60, 90f) - 180f) < 0.01f)
    check("cycle step at elapsed", CycleMath.stepAtElapsed(15_000L, 60) == 45)
    check("cycle resume fade 0", CycleMath.resumeFade(0L) == 0f)
    check("cycle resume fade end", CycleMath.resumeFade(300L) == 1f && CycleMath.resumeFade(900L) == 1f)
    check("cycle resume fade mid", kotlin.math.abs(CycleMath.resumeFade(150L) - 0.5f) < 0.01f)
    check("cycle resume accent blends", CycleMath.resumeAccent(ArgbMath.rgb(0, 0, 0), ArgbMath.rgb(100, 200, 50), 150L) == ArgbMath.rgb(50, 100, 25))
    check("cycle pauses in background", CycleMath.shouldPause(true, true, false, false))
    check("cycle pauses screen off", CycleMath.shouldPause(false, false, false, false))
    check("cycle pauses low power", CycleMath.shouldPause(false, true, true, false))
    check("cycle pauses battery saver", CycleMath.shouldPause(false, true, false, true))
    check("cycle runs when visible", !CycleMath.shouldPause(false, true, false, false))
    check("cycle periods valid", CycleMath.isValidPeriod(30) && CycleMath.isValidPeriod(60) && CycleMath.isValidPeriod(120) && !CycleMath.isValidPeriod(45))
    check("cycle period normalizes", CycleMath.normalizePeriod(45) == 60 && CycleMath.normalizePeriod(30) == 30)
    check("cycle next period wraps", CycleMath.nextPeriod(120) == 30 && CycleMath.nextPeriod(30) == 60 && CycleMath.nextPeriod(60) == 120)
    check("cycle modes", CycleMath.normalizeMode("x") == CycleMath.MODE_CYCLE &&
        CycleMath.nextMode(CycleMath.MODE_CYCLE) == CycleMath.MODE_OFF &&
        CycleMath.nextMode(CycleMath.MODE_OFF) == CycleMath.MODE_ALBUM &&
        CycleMath.nextMode(CycleMath.MODE_ALBUM) == CycleMath.MODE_CYCLE)

    // ---------- sheet detents ----------
    check("sheet has 3 detents", SheetMath.DETENTS.size == 3)
    check("sheet detent values", SheetMath.DETENTS[0] == 0.25f && SheetMath.DETENTS[1] == 0.55f && SheetMath.DETENTS[2] == 0.92f)
    check("sheet default is half", SheetMath.DEFAULT_INDEX == 1)
    check("sheet height peek", SheetMath.heightPx(2000, 0) == 500)
    check("sheet height half", SheetMath.heightPx(2000, 1) == 1100)
    check("sheet height full", SheetMath.heightPx(2000, 2) == 1840)
    check("sheet fraction at rest", kotlin.math.abs(SheetMath.fractionFor(2000, 1100, 0f) - 0.55f) < 0.001f)
    check("sheet snap nearest half", SheetMath.snapIndex(0.52f) == 1)
    check("sheet snap nearest peek", SheetMath.snapIndex(0.30f) == 0)
    check("sheet snap nearest full", SheetMath.snapIndex(0.86f) == 2)
    check("sheet snap flick up", SheetMath.snapIndex(0.50f, -900f) == 1 && SheetMath.snapIndex(0.60f, -900f) == 2)
    check("sheet snap flick down", SheetMath.snapIndex(0.50f, 900f) == 0)
    check("sheet flick up at top stays", SheetMath.snapIndex(0.95f, -900f) == 2)
    check("sheet flick down at bottom stays", SheetMath.snapIndex(0.20f, 900f) == 0)
    check("sheet rubber band top", kotlin.math.abs(SheetMath.rubberBand(1.0f) - (0.92f + 0.08f * 0.35f)) < 0.001f)
    check("sheet rubber band bottom", kotlin.math.abs(SheetMath.rubberBand(0.05f) - (0.25f - 0.20f * 0.35f)) < 0.001f)
    check("sheet rubber band inside untouched", SheetMath.rubberBand(0.6f) == 0.6f)

    // ---------- edge swipe ----------
    check("edge swipe 20dp zone", EdgeSwipeMath.edgePx(3f) == 60f)
    check("edge start inside", EdgeSwipeMath.isEdgeStart(10f, 3f))
    check("edge start outside", !EdgeSwipeMath.isEdgeStart(80f, 3f))
    check("edge fraction clamps", EdgeSwipeMath.dragFraction(500f, 1000) == 0.5f && EdgeSwipeMath.dragFraction(1500f, 1000) == 1f)
    check("edge completes past 40 percent", EdgeSwipeMath.shouldComplete(0.41f, 0f))
    check("edge not complete below 40 percent", !EdgeSwipeMath.shouldComplete(0.39f, 0f))
    check("edge completes fast flick", EdgeSwipeMath.shouldComplete(0.1f, 801f))
    check("edge not complete slow flick", !EdgeSwipeMath.shouldComplete(0.1f, 799f))
    check("edge exactly 40 percent does not complete", !EdgeSwipeMath.shouldComplete(0.40f, 0f))
    check("edge exactly 800 dp/s does not complete", !EdgeSwipeMath.shouldComplete(0.05f, 800f))
    check("edge parallax 30 percent", EdgeSwipeMath.oldScreenTranslation(1000, 1000f) == -300f)
    check("edge dim 12 percent", kotlin.math.abs(EdgeSwipeMath.oldScreenDim(1f) - 0.88f) < 0.001f)

    // ---------- motion spec ----------
    check("spring presets", MotionSpec.SNAPPY.stiffness == 520f && MotionSpec.SNAPPY.damping == 0.82f &&
        MotionSpec.SMOOTH.stiffness == 300f && MotionSpec.SMOOTH.damping == 0.9f &&
        MotionSpec.GENTLE.stiffness == 160f && MotionSpec.GENTLE.damping == 0.95f)
    check("spring snappy settles", MotionSpec.SNAPPY.isSettled())
    check("spring smooth settles", MotionSpec.SMOOTH.isSettled())
    check("spring gentle settles", MotionSpec.GENTLE.isSettled())
    check("spring starts near zero", kotlin.math.abs(MotionSpec.SNAPPY.value(0f)) < 0.001f)
    check("durations", MotionSpec.MICRO_MS == 120L && MotionSpec.STANDARD_MS == 220L && MotionSpec.LARGE_MS == 380L && MotionSpec.MAX_TWEEN_MS == 400L)
    check("ease in curve ends at 1", MotionSpec.EASE_IN.at(1f) == 1f && kotlin.math.abs(MotionSpec.EASE_IN.at(0f)) < 0.001f)
    check("exit curve rises to 1", MotionSpec.EASE_OUT.at(0.5f) < 0.5f && MotionSpec.EASE_OUT.at(1f) == 1f)
    check("press scale 0.94", MotionSpec.PRESS_SCALE == 0.94f)
    check("particles limit", MotionSpec.MAX_PARTICLES == 24 && MotionSpec.LOW_POWER_PARTICLES == 8)
    check("disc speed and stop", MotionSpec.DISC_REV_PER_SEC == 0.25f && MotionSpec.DISC_STOP_MS == 400L)
    check("sweep 6s", MotionSpec.SWEEP_PERIOD_MS == 6000L)
    check("colour fps 30", MotionSpec.COLOR_FPS == 30 && MotionSpec.COLOR_FRAME_MS == 33L)

    // ---------- sanitizer ----------
    check("sanitizer folder keeps name", V5Sanitizer.folderName("Music+") == "Music+")
    check("sanitizer folder removes slashes", V5Sanitizer.folderName("My/Music") == "My_Music")
    check("sanitizer folder removes control chars", V5Sanitizer.folderName("a\u0000b") == "a_b")
    check("sanitizer folder null fallback", V5Sanitizer.folderName(null) == "Music+")
    check("sanitizer folder dots trimmed", V5Sanitizer.folderName("...") == "Music+")
    check("sanitizer file keeps mp3", V5Sanitizer.fileName("song.mp3") == "song.mp3")
    check("sanitizer file path stripped", V5Sanitizer.fileName("a/b/c.m4a") == "c.m4a")
    check("sanitizer file bad chars", V5Sanitizer.fileName("a:b?.mp3") == "a_b_.mp3")
    check("sanitizer file unknown ext", V5Sanitizer.fileName("song.exe") == "song.exe.mp3")
    check("sanitizer file null fallback", V5Sanitizer.fileName(null) == "audio.mp3")
    check("sanitizer rejects schemes", V5Sanitizer.rejectScheme("javascript:alert(1)") && V5Sanitizer.rejectScheme("file:///etc") && !V5Sanitizer.rejectScheme("https://example.com/a.mp3"))

    // ---------- SHA-256 ----------
    check("sha256 abc", Sha256.of("abc".toByteArray()) == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.of("abc".toByteArray()))
    check("sha256 empty", Sha256.of(ByteArray(0)) == "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
    check("sha256 matches case", Sha256.matches("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
    check("sha256 matches prefix", Sha256.matches("sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
    check("sha256 mismatch", !Sha256.matches("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "0000000000000000000000000000000000000000000000000000000000000000"))
    check("sha256 short rejected", !Sha256.matches("abc", "abc"))
    check("sha256 from notes", Sha256.fromNotes("1. Note\nSHA-256: ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad\n") == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    check("sha256 from notes missing", Sha256.fromNotes("no hash here") == "")

    // ---------- layout maths: 360x640, 393x852, 412x915 ----------
    val sizes = listOf(360f to 640f, 393f to 852f, 412f to 915f)
    sizes.forEach { (w, h) ->
        val l = LayoutMath.nowPlaying(w, h)
        check("layout ${w.toInt()}x${h.toInt()} fits", l.fits, "art=${l.artDp} total=${l.titleDp + l.controlsDp + l.artDp + l.marginDp * 3f} h=$h")
        check("layout ${w.toInt()}x${h.toInt()} art within width", l.artDp > 0f && l.artDp <= w - l.marginDp * 2f)
        check("layout ${w.toInt()}x${h.toInt()} art center inside", l.artCenterYDp > 44f && l.artCenterYDp < h - l.controlsDp - l.titleDp)
        check("layout ${w.toInt()}x${h.toInt()} rows positive", LayoutMath.visibleRows(h - 120f) > 0)
        check("layout ${w.toInt()}x${h.toInt()} sheet half fits", LayoutMath.sheetHeightDp(h, 1) < h && LayoutMath.sheetHeightDp(h, 0) > 0f)
    }
    check("layout visible rows zero height", LayoutMath.visibleRows(0f) == 0)
    check("layout art minimum 88dp", LayoutMath.nowPlaying(200f, 300f).artDp >= 88f)

    // ---------- update security ----------
    val info = UpdateInfo(
        versionName = "5.0.0", tag = "v5.0.0",
        apkUrl = ReleaseParser.apkUrl("v5.0.0", "5.0.0"), sizeBytes = 1L, notes = ""
    )
    check("update url allowed canonical", UpdateSecurity.isAllowedDownloadUrl(info.apkUrl, info))
    check("update url rejects other repo", !UpdateSecurity.isAllowedDownloadUrl("https://github.com/evil/repo/releases/download/v5.0.0/MUSIC-PLAYER-5.0.0-debug.apk", info))
    check("update url rejects http", !UpdateSecurity.isAllowedDownloadUrl("http://github.com/masudredgaming-dot/music-player/releases/download/v5.0.0/MUSIC-PLAYER-5.0.0-debug.apk", info))
    check("update url rejects other file", !UpdateSecurity.isAllowedDownloadUrl("https://github.com/masudredgaming-dot/music-player/releases/download/v5.0.0/other.apk", info))
    check("update url rejects empty", !UpdateSecurity.isAllowedDownloadUrl("", info))
    check("downgrade refused", UpdateSecurity.isDowngrade("4.0.0", "5.0.0"))
    check("upgrade allowed", !UpdateSecurity.isDowngrade("5.1.0", "5.0.0"))
    check("same version not downgrade", !UpdateSecurity.isDowngrade("5.0.0", "5.0.0"))

    // ---------- colour helpers ----------
    check("argb blend midpoint", ArgbMath.blend(ArgbMath.rgb(0, 0, 0), ArgbMath.rgb(200, 100, 50), 0.5f) == ArgbMath.rgb(100, 50, 25))
    check("argb with alpha", ArgbMath.alpha(ArgbMath.withAlpha(-0x1, 0.5f)) in 126..128)
    check("argb lighten white stays", ArgbMath.lighten(ArgbMath.rgb(255, 255, 255), 0.5f) == ArgbMath.rgb(255, 255, 255))

    println("TOTAL PASS=$pass FAIL=$fail")
    if (fail > 0) kotlin.system.exitProcess(1)
}
