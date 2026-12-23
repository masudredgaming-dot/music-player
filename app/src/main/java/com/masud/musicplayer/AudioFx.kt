package com.masud.musicplayer

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Safe, real audio effects bound to the session of the current MediaPlayer.
 *
 * Crash safety rules (v1.8):
 *  - every AudioEffect call goes through a guard that catches any Throwable;
 *  - an effect that throws is switched off and marked unavailable for this session;
 *  - effects are only created after a prepared MediaPlayer exists and its audio session id
 *    is greater than zero, and they are recreated when the session id changes;
 *  - [detach] releases every effect and can be called any number of times.
 */
object AudioFx {

    private const val PREFS = "audio_fx_v17"

    const val PRESET_FLAT = "Flat"
    const val PRESET_BASS = "Bass"
    const val PRESET_VOCAL = "Vocal"
    const val PRESET_ROCK = "Rock"
    const val PRESET_NIGHT = "Night"
    const val PRESET_CUSTOM = "Custom"

    val presetNames = listOf(PRESET_FLAT, PRESET_BASS, PRESET_VOCAL, PRESET_ROCK, PRESET_NIGHT)

    private val presetLevels = mapOf(
        PRESET_FLAT to intArrayOf(0, 0, 0, 0, 0),
        PRESET_BASS to intArrayOf(7, 5, 0, -1, 1),
        PRESET_VOCAL to intArrayOf(-3, -1, 4, 5, 1),
        PRESET_ROCK to intArrayOf(5, 2, -1, 3, 5),
        PRESET_NIGHT to intArrayOf(-5, -3, 1, 0, -4)
    )

    @Volatile var sessionId: Int = -1
        private set

    @Volatile var equalizerSupported: Boolean = false
        private set
    @Volatile var bassSupported: Boolean = false
        private set
    @Volatile var virtualizerSupported: Boolean = false
        private set
    @Volatile var loudnessSupported: Boolean = false
        private set

    /** Set when an effect died with an error, so the UI can show "unavailable". */
    @Volatile var lastError: String? = null
        private set

    private var app: Context? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    private var bandCount: Int = 0
    private var bandMinMb: Int = -1500
    private var bandMaxMb: Int = 1500
    private var bandLevelsMb = IntArray(5)

    @Volatile var preset: String = PRESET_FLAT
        private set

    // Live transport values owned by Player, persisted here so they survive a restart.
    var playbackSpeed: Float = 1f
        private set
    var playbackPitch: Float = 1f
        private set
    var playbackBalance: Float = 0f
        private set

    // Replay gain normaliser.
    @Volatile var normaliseOn: Boolean = false
        private set
    @Volatile var replayGainDb: Float = 0f
        private set

    /** Optional extra gain (dB) supplied by the volume normaliser. */
    var normaliseGainDb: Float = 0f
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun addListener(l: () -> Unit) { listeners.addIfAbsent(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    private fun notifyChanged() {
        try {
            listeners.forEach { it() }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private val changeNotifier: () -> Unit = { notifyChanged() }

    fun saveTransport(speed: Float, pitch: Float, balance: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2f)
        playbackPitch = pitch.coerceIn(0.5f, 2f)
        playbackBalance = balance.coerceIn(-1f, 1f)
        save()
    }

    fun init(context: Context) {
        if (app == null) {
            synchronized(this) {
                if (app == null) {
                    app = context.applicationContext
                    try {
                        load()
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                }
            }
        }
    }

    private fun prefs() = contextRef().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun contextRef(): Context =
        app ?: throw IllegalStateException("AudioFx.init must be called first")

    private fun safePrefs(): android.content.SharedPreferences? =
        try {
            app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }

    // ---- attach / detach ----

    /**
     * Binds the effects to a MediaPlayer audio session and applies the saved settings.
     * Must only be called after the player is prepared and has a real session id.
     */
    @Synchronized
    fun attach(session: Int) {
        try {
            if (app == null) return
            if (session <= 0) return
            if (session == sessionId && equalizer != null) {
                applyAll()
                if (!VisualizerBus.available) VisualizerBus.attach(contextRef(), session)
                notifyChanged()
                return
            }
            detachInternal()
            sessionId = session
            lastError = null
            // v2.4: real audio visualizer data on the same session (fails quietly).
            try { VisualizerBus.attach(contextRef(), session) } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            equalizer = try {
                val eq = Equalizer(0, session)
                equalizerSupported = true
                eq
            } catch (t: Throwable) {
                equalizerSupported = false
                lastError = "Equalizer unavailable"
                null
            }
            bassBoost = try {
                val b = BassBoost(0, session)
                bassSupported = true
                b
            } catch (t: Throwable) {
                bassSupported = false
                null
            }
            virtualizer = try {
                val v = Virtualizer(0, session)
                virtualizerSupported = true
                v
            } catch (t: Throwable) {
                virtualizerSupported = false
                null
            }
            loudness = try {
                val l = LoudnessEnhancer(session)
                loudnessSupported = true
                l
            } catch (t: Throwable) {
                loudnessSupported = false
                null
            }

            val eq = equalizer
            if (eq != null) {
                try {
                    bandCount = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    if (range != null && range.size >= 2) {
                        bandMinMb = range[0].toInt()
                        bandMaxMb = range[1].toInt()
                    }
                    if (bandCount <= 0) {
                        bandCount = 0
                        equalizerSupported = false
                    }
                    if (bandLevelsMb.size != bandCount && bandCount > 0) {
                        val old = bandLevelsMb
                        bandLevelsMb = IntArray(bandCount) { i -> old.getOrElse(i) { 0 }.coerceIn(bandMinMb, bandMaxMb) }
                    }
                } catch (t: Throwable) {
                    bandCount = 0
                    equalizerSupported = false
                    lastError = "Equalizer unavailable"
                    try { eq.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    equalizer = null
                }
            }
            applyAll()
        } catch (t: Throwable) {
            lastError = t.message ?: "Audio effect error"
            disableBrokenEffects()
        }
        notifyChanged()
    }

    /** Releases every effect. Safe to call many times, from any thread. */
    @Synchronized
    fun detach() {
        detachInternal()
        notifyChanged()
    }

    private fun detachInternal() {
        try { equalizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { equalizer?.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { bassBoost?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { bassBoost?.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { virtualizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { virtualizer?.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { loudness?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { loudness?.release() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        sessionId = -1
        bandCount = 0
        try { VisualizerBus.detach() } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun disableBrokenEffects() {
        try { equalizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { bassBoost?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { virtualizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        try { loudness?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    private fun applyAll() {
        val eq = equalizer
        if (eq != null && equalizerSupported) {
            try {
                val count = bandCount
                for (i in 0 until count) {
                    eq.setBandLevel(i.toShort(), bandLevelsMb.getOrElse(i) { 0 }.toShort())
                }
                eq.enabled = eqOn
            } catch (t: Throwable) {
                equalizerSupported = false
                try { eq.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
        val bass = bassBoost
        if (bass != null && bassSupported) {
            try {
                bass.setStrength(strengthBassMb())
                bass.enabled = bassOn
            } catch (t: Throwable) {
                bassSupported = false
                try { bass.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
        val virt = virtualizer
        if (virt != null && virtualizerSupported) {
            try {
                virt.setStrength(strengthVirtualMb())
                virt.enabled = virtualizerOn
            } catch (t: Throwable) {
                virtualizerSupported = false
                try { virt.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
        val loud = loudness
        if (loud != null && loudnessSupported) {
            try {
                loud.setTargetGain(effectiveLoudGainMb())
                loud.enabled = loudOn || (normaliseOn && replayGainDb != 0f)
            } catch (t: Throwable) {
                loudnessSupported = false
                try { loud.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            }
        }
    }

    private fun effectiveLoudGainMb(): Int {
        val extra = if (normaliseOn) (replayGainDb * 100f).toInt() else 0
        return (loudGainMb + extra).coerceIn(-1500, 1500)
    }

    // ---- equalizer ----

    fun bandCount(): Int = if (bandCount > 0) bandCount else 5

    /** Real centre frequency of the device band, in Hz (the API reports milliHertz). */
    fun bandFreqHz(index: Int): Int = try {
        if (equalizer == null || !equalizerSupported) {
            fallbackFreq(index)
        } else {
            val mhz = equalizer?.getCenterFreq(index.toShort()) ?: 0
            if (mhz > 0) mhz / 1000 else fallbackFreq(index)
        }
    } catch (t: Throwable) {
        fallbackFreq(index)
    }

    private fun fallbackFreq(index: Int): Int {
        val table = intArrayOf(60, 230, 910, 3600, 14000)
        return table.getOrElse(index) { 1000 }
    }

    fun bandLevelMb(index: Int): Int = bandLevelsMb.getOrElse(index) { 0 }

    fun bandLevelDb(index: Int): Float = bandLevelMb(index) / 100f

    fun bandMinDb(): Int = bandMinMb / 100
    fun bandMaxDb(): Int = bandMaxMb / 100

    /** Writes one band and stores it, so the curve survives the next song. */
    @Synchronized
    fun setBandLevelMb(index: Int, millibels: Int) {
        if (index !in 0 until bandLevelsMb.size) return
        val clamped = millibels.coerceIn(bandMinMb, bandMaxMb)
        bandLevelsMb[index] = clamped
        val wasCustom = preset == PRESET_CUSTOM
        try {
            if (equalizerSupported && equalizer != null) {
                equalizer?.setBandLevel(index.toShort(), clamped.toShort())
            }
        } catch (t: Throwable) {
            equalizerSupported = false
            try { equalizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        preset = PRESET_CUSTOM
        save()
        // Only notify once when the preset label changes; dragging stays smooth.
        if (!wasCustom) notifyChanged()
    }

    @Synchronized
    fun applyPreset(name: String) {
        val custom = customPresets().firstOrNull { it.first == name }?.second
        val target = custom ?: presetLevels[name] ?: intArrayOf(0, 0, 0, 0, 0)
        val count = bandCount()
        for (i in 0 until count) {
            val pos = if (count <= 1) 0f else i * (target.size - 1).toFloat() / (count - 1)
            val low = pos.toInt().coerceIn(0, target.size - 1)
            val high = (low + 1).coerceAtMost(target.size - 1)
            val frac = pos - low
            val db = target[low] + (target[high] - target[low]) * frac
            if (i in bandLevelsMb.indices) {
                bandLevelsMb[i] = (db * 100).toInt().coerceIn(bandMinMb, bandMaxMb)
            }
        }
        preset = name
        try {
            val eq = equalizer
            if (eq != null && equalizerSupported) {
                for (i in 0 until count) {
                    eq.setBandLevel(i.toShort(), bandLevelsMb.getOrElse(i) { 0 }.toShort())
                }
            }
        } catch (t: Throwable) {
            equalizerSupported = false
        }
        // Applying a preset also switches the equalizer on so the change is audible.
        if (!eqOn && equalizerSupported) {
            eqOn = true
            try { equalizer?.enabled = true } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        save()
        notifyChanged()
    }

    @Volatile var eqOn: Boolean = false
        private set

    /**
     * Master sound switch. Off turns off every effect too, so the Equalizer switch and the
     * effect rows always show the same state. On enables the equalizer.
     */
    @Synchronized
    fun setEqOn(enabled: Boolean) {
        eqOn = enabled
        if (!enabled) {
            bassOn = false
            virtualizerOn = false
            loudOn = false
            normaliseOn = false
            try { bassBoost?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { virtualizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
            try { loudness?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        try {
            if (equalizerSupported && equalizer != null) equalizer?.enabled = enabled else if (enabled && equalizer != null) {
                // Try to re-enable a previously failed effect once.
                equalizer?.enabled = true
                equalizerSupported = true
            }
        } catch (t: Throwable) {
            equalizerSupported = false
            try { equalizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        save()
        notifyChanged()
    }

    /** Any effect row turned ON also switches the master equalizer ON so states match. */
    private fun wakeEqualToOn() {
        if (eqOn || !equalizerSupported || equalizer == null) return
        try {
            equalizer?.enabled = true
            eqOn = true
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    // ---- bass boost ----

    @Volatile var bassOn: Boolean = false
        private set
    var bassStrength: Int = 400
        private set

    @Synchronized
    fun setBassOn(enabled: Boolean) {
        bassOn = enabled
        if (enabled) wakeEqualToOn()
        try {
            bassBoost?.setStrength(strengthBassMb())
            bassBoost?.enabled = enabled
        } catch (t: Throwable) {
            bassSupported = false
            try { bassBoost?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        save()
        notifyChanged()
    }

    @Synchronized
    fun setBassStrength(strength: Int) {
        bassStrength = strength.coerceIn(0, 1000)
        try {
            if (bassSupported) bassBoost?.setStrength(strengthBassMb())
        } catch (t: Throwable) {
            bassSupported = false
        }
        save()
        notifyChanged()
    }

    private fun strengthBassMb(): Short = bassStrength.coerceIn(0, 1000).toShort()

    // ---- virtualizer ----

    @Volatile var virtualizerOn: Boolean = false
        private set
    var virtualizerStrength: Int = 400
        private set

    @Synchronized
    fun setVirtualizerOn(enabled: Boolean) {
        virtualizerOn = enabled
        if (enabled) wakeEqualToOn()
        try {
            virtualizer?.setStrength(strengthVirtualMb())
            virtualizer?.enabled = enabled
        } catch (t: Throwable) {
            virtualizerSupported = false
            try { virtualizer?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        save()
        notifyChanged()
    }

    @Synchronized
    fun setVirtualizerStrength(strength: Int) {
        virtualizerStrength = strength.coerceIn(0, 1000)
        try {
            if (virtualizerSupported) virtualizer?.setStrength(strengthVirtualMb())
        } catch (t: Throwable) {
            virtualizerSupported = false
        }
        save()
        notifyChanged()
    }

    private fun strengthVirtualMb(): Short = virtualizerStrength.coerceIn(0, 1000).toShort()

    // ---- loudness enhancer ----

    @Volatile var loudOn: Boolean = false
        private set
    var loudGainMb: Int = 300
        private set

    @Synchronized
    fun setLoudOn(enabled: Boolean) {
        loudOn = enabled
        if (enabled) wakeEqualToOn()
        try {
            loudness?.setTargetGain(effectiveLoudGainMb())
            loudness?.enabled = enabled || (normaliseOn && replayGainDb != 0f)
        } catch (t: Throwable) {
            loudnessSupported = false
            try { loudness?.enabled = false } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
        save()
        notifyChanged()
    }

    @Synchronized
    fun setLoudGainMb(gain: Int) {
        loudGainMb = gain.coerceIn(0, 1000)
        try {
            if (loudnessSupported) loudness?.setTargetGain(effectiveLoudGainMb())
        } catch (t: Throwable) {
            loudnessSupported = false
        }
        save()
        notifyChanged()
    }

    // ---- volume normaliser (ReplayGain) ----

    @Synchronized
    fun setNormaliseOn(enabled: Boolean) {
        normaliseOn = enabled
        if (enabled) wakeEqualToOn()
        applyAll()
        save()
        notifyChanged()
    }

    @Synchronized
    fun setReplayGain(db: Float) {
        replayGainDb = db.coerceIn(-24f, 24f)
        applyAll()
    }

    // ---- per-song speed and pitch memory ----

    fun songOverride(songId: Long): FloatArray? {
        val p = safePrefs() ?: return null
        val raw = p.getString("song_speed_v18", null) ?: return null
        return try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.getLong("id") == songId) {
                    return floatArrayOf(
                        o.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2f),
                        o.optDouble("pitch", 1.0).toFloat().coerceIn(0.5f, 2f)
                    )
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun saveSongOverride(songId: Long, speed: Float, pitch: Float) {
        val p = safePrefs() ?: return
        try {
            val arr = JSONArray(p.getString("song_speed_v18", "[]") ?: "[]")
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.getLong("id") != songId) out.put(o)
            }
            out.put(
                JSONObject().put("id", songId)
                    .put("speed", speed.coerceIn(0.5f, 2f).toDouble())
                    .put("pitch", pitch.coerceIn(0.5f, 2f).toDouble())
            )
            // Keep the store bounded.
            val trimmed = JSONArray()
            val start = (out.length() - 400).coerceAtLeast(0)
            for (i in start until out.length()) trimmed.put(out.get(i))
            p.edit().putString("song_speed_v18", trimmed.toString()).apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    // ---- custom presets ----

    fun customPresets(): List<Pair<String, IntArray>> {
        val p = safePrefs() ?: return emptyList()
        val raw = p.getString("custom_presets", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Pair<String, IntArray>>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name", "").takeIf { it.isNotBlank() } ?: continue
                val bands = o.optJSONArray("bands") ?: JSONArray()
                val values = IntArray(bands.length()) { bands.optInt(it, 0) }
                if (values.isNotEmpty()) out.add(name to values)
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeCustomPresets(list: List<Pair<String, IntArray>>) {
        val p = safePrefs() ?: return
        val arr = JSONArray()
        list.forEach { (name, bands) ->
            arr.put(JSONObject().put("name", name).put("bands", JSONArray(bands.toList())))
        }
        p.edit().putString("custom_presets", arr.toString()).apply()
    }

    fun allPresetNames(): List<String> {
        val names = ArrayList<String>(presetNames)
        names.addAll(customPresets().map { it.first })
        names.add(PRESET_CUSTOM)
        return names
    }

    fun saveCustomPreset(name: String): Boolean {
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return false
        if (clean == PRESET_CUSTOM || clean in presetNames) return false
        val count = bandCount()
        val bands = IntArray(count) { i -> bandLevelsMb.getOrElse(i) { 0 } }
        val list = customPresets().filter { it.first != clean }.toMutableList()
        list.add(clean to bands)
        writeCustomPresets(list)
        preset = clean
        save()
        notifyChanged()
        return true
    }

    fun renameCustomPreset(oldName: String, newName: String): Boolean {
        val clean = newName.trim().take(28)
        if (clean.isEmpty() || clean == PRESET_CUSTOM || clean in presetNames || clean == oldName) return false
        val list = customPresets().map {
            if (it.first == oldName) clean to it.second else it
        }
        if (list.none { it.first == clean }) return false
        writeCustomPresets(list)
        if (preset == oldName) preset = clean
        save()
        notifyChanged()
        return true
    }

    fun deleteCustomPreset(name: String) {
        writeCustomPresets(customPresets().filter { it.first != name })
        if (preset == name) {
            preset = PRESET_FLAT
            applyPreset(PRESET_FLAT)
        } else {
            save()
        }
        notifyChanged()
    }

    // ---- per audio output profiles ----

    /** "bt", "wired" or "speaker", based on the outputs Android currently reports. */
    fun currentOutputProfile(context: Context): String {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "speaker"
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            classifyOutputs(devices)
        } catch (_: Throwable) {
            "speaker"
        }
    }

    private fun classifyOutputs(devices: Array<AudioDeviceInfo>?): String {
        if (devices == null) return "speaker"
        var wired = false
        for (d in devices) {
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                26, // TYPE_BLE_HEADSET (API 31)
                27  // TYPE_BLE_SPEAKER (API 31)
                -> return "bt"
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE
                -> wired = true
            }
        }
        return if (wired) "wired" else "speaker"
    }

    /** Saves the current curve for the old output and loads the curve for the new one. */
    @Synchronized
    fun onOutputChanged(context: Context) {
        try {
            val p = safePrefs() ?: return
            val newProfile = currentOutputProfile(context)
            val stored = p.getString("output_profile", null)
            if (stored == null) {
                // First run: adopt the current settings as this output's profile.
                p.edit()
                    .putString("output_profile", newProfile)
                    .putString("profile_${newProfile}_bands", bandLevelsMb.joinToString(","))
                    .putString("profile_${newProfile}_preset", preset)
                    .apply()
                return
            }
            val oldProfile = stored
            if (newProfile == oldProfile) return
            // Save current curve under the old profile.
            p.edit()
                .putString("profile_${oldProfile}_bands", bandLevelsMb.joinToString(","))
                .putString("profile_${oldProfile}_preset", preset)
                .putString("output_profile", newProfile)
                .apply()
            val savedBands = p.getString("profile_${newProfile}_bands", null)
            val savedPreset = p.getString("profile_${newProfile}_preset", null)
            if (savedBands != null) {
                val values = savedBands.split(',').mapNotNull { it.trim().toIntOrNull() }
                if (values.isNotEmpty()) {
                    val target = bandCount()
                    bandLevelsMb = IntArray(target) { i ->
                        val v = values.getOrElse(i) { 0 }
                        v.coerceIn(bandMinMb, bandMaxMb)
                    }
                }
                preset = savedPreset ?: PRESET_CUSTOM
                applyAll()
            } else {
                preset = PRESET_FLAT
                for (i in bandLevelsMb.indices) bandLevelsMb[i] = 0
                applyAll()
            }
            save()
            notifyChanged()
        } catch (t: Throwable) {
            CrashLog.handled(context, t, "AudioFx output profile")
        }
    }

    /** Reloads saved values after a backup restore. */
    @Synchronized
    fun reloadFromPrefs() {
        try {
            if (app == null) return
            load()
            applyAll()
            notifyChanged()
        } catch (t: Throwable) {
            lastError = t.message ?: "Reload failed"
        }
    }

    /** True when at least one real effect is available on this device. */
    fun anySupported(): Boolean = equalizerSupported || bassSupported || virtualizerSupported || loudnessSupported

    /** Short line for the control bar. */
    fun summary(): String {
        val parts = ArrayList<String>(4)
        parts.add(preset)
        if (eqOn) parts.add("EQ on")
        if (bassOn) parts.add("Bass")
        if (loudOn || (normaliseOn && replayGainDb != 0f)) parts.add("Loud")
        return parts.joinToString(" • ")
    }

    // ---- reset (v2.3) ----

    /** Clears every stored per-song speed/pitch tweak. */
    fun clearSongOverrides() {
        try {
            safePrefs()?.edit()?.remove("song_speed_v18")?.apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    /** Puts EQ bands, bass, virtualizer, loudness, normalizer and speed/pitch/balance back to normal. */
    @Synchronized
    fun resetAll() {
        preset = PRESET_FLAT
        for (i in bandLevelsMb.indices) bandLevelsMb[i] = 0
        eqOn = false
        bassOn = false
        virtualizerOn = false
        loudOn = false
        normaliseOn = false
        bassStrength = 0
        virtualizerStrength = 0
        loudGainMb = 0
        playbackSpeed = 1f
        playbackPitch = 1f
        playbackBalance = 0f
        clearSongOverrides()
        applyAll()
        save()
        notifyChanged()
    }

    /**
     * Called when a new song starts. When "Reset custom tweaks on next song" is on
     * (default), manual EQ curve, effect toggles and speed/pitch go back to normal and a
     * manual (Custom) curve drops to Flat. A named preset the user picked stays.
     */
    @Synchronized
    fun onSongStart(context: Context) {
        try {
            if (!UserData.optBool(context, UserData.OPT_AUTO_RESET_SOUND, true)) return
            val changedTransport = playbackSpeed != 1f || playbackPitch != 1f || playbackBalance != 0f
            playbackSpeed = 1f
            playbackPitch = 1f
            playbackBalance = 0f
            clearSongOverrides()
            if (preset == PRESET_CUSTOM) {
                preset = PRESET_FLAT
                for (i in bandLevelsMb.indices) bandLevelsMb[i] = 0
                eqOn = false
                bassOn = false
                virtualizerOn = false
                loudOn = false
                applyAll()
            }
            if (changedTransport || preset == PRESET_FLAT) {
                save()
                notifyChanged()
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }

    // ---- persistence ----

    private fun load() {
        val p = prefs()
        eqOn = p.getBoolean("eq_on", false)
        bassOn = p.getBoolean("bass_on", false)
        virtualizerOn = p.getBoolean("virt_on", false)
        loudOn = p.getBoolean("loud_on", false)
        normaliseOn = p.getBoolean("normalise_on", false)
        bassStrength = p.getInt("bass_strength", 400).coerceIn(0, 1000)
        virtualizerStrength = p.getInt("virt_strength", 400).coerceIn(0, 1000)
        loudGainMb = p.getInt("loud_gain", 300).coerceIn(0, 1000)
        preset = p.getString("preset", PRESET_FLAT) ?: PRESET_FLAT
        playbackSpeed = p.getFloat("speed", 1f).coerceIn(0.5f, 2f)
        playbackPitch = p.getFloat("pitch", 1f).coerceIn(0.5f, 2f)
        playbackBalance = p.getFloat("balance", 0f).coerceIn(-1f, 1f)
        val raw = p.getString("bands", null)
        val values = raw.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
        if (values.isNotEmpty()) {
            bandLevelsMb = IntArray(values.size) { values[it].coerceIn(bandMinMb, bandMaxMb) }
        }
    }

    private fun save() {
        val p = safePrefs() ?: return
        try {
            p.edit()
                .putBoolean("eq_on", eqOn)
                .putBoolean("bass_on", bassOn)
                .putBoolean("virt_on", virtualizerOn)
                .putBoolean("loud_on", loudOn)
                .putBoolean("normalise_on", normaliseOn)
                .putInt("bass_strength", bassStrength)
                .putInt("virt_strength", virtualizerStrength)
                .putInt("loud_gain", loudGainMb)
                .putString("preset", preset)
                .putString("bands", bandLevelsMb.joinToString(","))
                .putFloat("speed", playbackSpeed)
                .putFloat("pitch", playbackPitch)
                .putFloat("balance", playbackBalance)
                .apply()
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
    }
}
