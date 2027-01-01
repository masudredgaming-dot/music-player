package com.masud.musicplayer

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL

/**
 * v7.4.0 automatic download setup: probes the local tool on 127.0.0.1:8765, starts the tool
 * or runs the full setup through Termux RUN_COMMAND, and reports simple states. All network
 * work happens on a background thread; callbacks arrive on the main thread.
 */
object AutoSetupManager {
    private const val PREFS = "auto_setup_v74"
    private const val KEY_LAST_SERVER = "last_server_attempt"
    private const val KEY_LAST_SETUP = "last_setup_attempt"
    private const val KEY_PROBED = "probed_once"

    private val main = Handler(Looper.getMainLooper())
    @Volatile
    private var busy = false

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastServerAttempt(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_SERVER, 0L)
    fun lastSetupAttempt(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_SETUP, 0L)

    private fun markServerAttempt(ctx: Context, at: Long) {
        prefs(ctx).edit().putLong(KEY_LAST_SERVER, at).apply()
    }

    private fun markSetupAttempt(ctx: Context, at: Long) {
        prefs(ctx).edit().putLong(KEY_LAST_SETUP, at).apply()
    }

    /** Blocking probe of the local status server. Call from a background thread. */
    fun probeServer(): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(AutoSetupMath.SERVER_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = AutoSetupMath.PROBE_TIMEOUT_MS
            conn.readTimeout = AutoSetupMath.PROBE_TIMEOUT_MS
            conn.instanceFollowRedirects = false
            if (conn.responseCode != 200) return false
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            body.contains(AutoSetupMath.SERVER_MARKER)
        } catch (_: Throwable) {
            false
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) { }
        }
    }

    /** Current state from the device: checks Termux installed, prior permission and server. */
    fun currentState(ctx: Context, onResult: (String) -> Unit) {
        val app = ctx.applicationContext
        val installed = TermuxBridge.isInstalled(app)
        val allowed = TermuxBridge.isConnected(app)
        if (!installed) {
            main.post { onResult(AutoSetupMath.state(false, false, false)) }
            return
        }
        AppExecutors.bg {
            val up = probeServer()
            main.post { onResult(AutoSetupMath.state(installed, allowed, up)) }
        }
    }

    /**
     * App open / Download open: if Termux is installed and was allowed before and the tool is
     * not answering, start the status server through Termux by itself (with a cooldown).
     * Returns the observed state on the main thread.
     */
    fun autoStartIfPossible(ctx: Context, onState: ((String) -> Unit)? = null) {
        val app = ctx.applicationContext
        val installed = TermuxBridge.isInstalled(app)
        val allowed = TermuxBridge.isConnected(app)
        if (!installed) {
            main.post { onState?.invoke(AutoSetupMath.state(false, false, false)) }
            return
        }
        AppExecutors.bg {
            val up = probeServer()
            var state = AutoSetupMath.state(installed, allowed, up)
            if (AutoSetupMath.shouldAutoStart(installed, allowed, up, System.currentTimeMillis(), lastServerAttempt(app))) {
                markServerAttempt(app, System.currentTimeMillis())
                if (TermuxBridge.runIntent(app, AutoSetupMath.serverIntent()) == TermuxBridge.SendResult.SENT) {
                    state = AutoSetupMath.RUNNING_SETUP
                    // Give the tool a moment to bind, then report what we see.
                    Thread.sleep(1200L)
                    if (probeServer()) state = AutoSetupMath.READY
                }
            }
            val finalState = state
            main.post { onState?.invoke(finalState) }
        }
    }

    /**
     * One-tap Auto setup. Sends the full setup command to Termux when allowed, otherwise
     * copies the command and tells the user the one paste step. Polls the server briefly and
     * reports states. [onCopied] is called when the command was copied to the clipboard.
     */
    fun runAutoSetup(ctx: Context, onState: (String) -> Unit, onCopied: () -> Unit) {
        if (busy) return
        val app = ctx.applicationContext
        if (!TermuxBridge.isInstalled(app)) {
            onState(AutoSetupMath.TERMUX_MISSING)
            return
        }
        busy = true
        val wasAllowed = TermuxBridge.isConnected(app)
        AppExecutors.bg {
            val alreadyUp = probeServer()
            if (alreadyUp) {
                busy = false
                main.post { onState(AutoSetupMath.READY) }
                return@bg
            }
            markSetupAttempt(app, System.currentTimeMillis())
            val result = TermuxBridge.runIntent(app, AutoSetupMath.setupIntent())
            if (result == TermuxBridge.SendResult.SENT) {
                TermuxBridge.markConnected(app)
                main.post { onState(AutoSetupMath.RUNNING_SETUP) }
            } else {
                busy = false
                main.post {
                    copySetupCommand(app)
                    onCopied()
                    onState(AutoSetupMath.PERMISSION_NEEDED)
                }
                return@bg
            }
            // If this is the first command, Termux may refuse it until allow-external-apps is
            // set once inside Termux. Copy the command so the user only has to paste once.
            if (!wasAllowed) {
                copySetupCommand(app)
                main.post { onCopied() }
            }
            // Poll for the setup to finish (install can take 1 to 3 minutes). Stop early when ready.
            var ready = false
            var waited = 0L
            while (waited < 180_000L) {
                Thread.sleep(2500L)
                waited += 2500L
                if (probeServer()) {
                    ready = true
                    break
                }
            }
            busy = false
            val finalState = if (ready) AutoSetupMath.READY else AutoSetupMath.PERMISSION_NEEDED
            main.post { onState(finalState) }
        }
    }

    private fun copySetupCommand(ctx: Context) {
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("termux auto setup", AutoSetupMath.SETUP_COMMAND))
        } catch (_: Throwable) {
            // clipboard may be blocked; the guide still shows the command text
        }
    }
}
