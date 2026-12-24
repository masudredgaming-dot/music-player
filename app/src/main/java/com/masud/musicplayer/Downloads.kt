package com.masud.musicplayer

import android.content.ContentUris
import android.provider.DocumentsContract
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real download queue. A small fixed pool (2 workers) resolves links and streams audio to a
 * temporary .part file in the app cache, with HTTP Range resume. Only a fully finished file
 * is moved into the Music+ folder and MediaStore, so the library never shows a half file.
 * All task fields are changed on the main thread; network work runs on the pool.
 */
object Downloads {
    private const val MAX_WORKERS = 2
    private const val MSG_DONE = "Download complete"

    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(MAX_WORKERS)
    private val tasks = ArrayList<DlTask>()
    private val pending = ArrayDeque<String>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val active = AtomicInteger(0)
    private var app: Context? = null
    private var lastPersist = 0L

    private class WorkItem(val id: String, val link: LinkInfo, val quality: AudioQuality)

    fun init(context: Context) {
        if (app != null) return
        val ctx = context.applicationContext
        app = ctx
        val loaded = DownloadStore.load(ctx)
        loaded.forEach { t ->
            if (t.isActive) {
                // The process was killed while this job was running. Keep the partial file,
                // mark it failed honestly and let the user resume it with Retry.
                t.status = DlTask.FAILED
                t.error = "Stopped when the app closed. Tap Retry to resume."
            }
        }
        tasks.addAll(loaded)
        persist(ctx)
    }

    fun addListener(l: () -> Unit) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    private fun notifyChanged() {
        listeners.forEach {
            try {
                it()
            } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        }
    }

    /** Snapshot for the UI; call on the main thread. */
    fun snapshot(): List<DlTask> = tasks.toList()

    fun taskById(id: String): DlTask? = tasks.firstOrNull { it.id == id }

    fun hasActive(): Boolean = tasks.any { it.isActive }

    private fun persist(ctx: Context) {
        val now = System.currentTimeMillis()
        lastPersist = now
        DownloadStore.save(ctx, tasks)
    }

    private fun persistThrottled(ctx: Context) {
        if (System.currentTimeMillis() - lastPersist > 1500L) persist(ctx)
    }

    fun defaultTitle(link: LinkInfo): String = when (link.site) {
        Site.YOUTUBE -> "YouTube audio"
        Site.FACEBOOK -> "Facebook audio"
        Site.INSTAGRAM -> "Instagram audio"
        Site.TIKTOK -> "TikTok audio"
        Site.SOUNDCLOUD -> "SoundCloud track"
        Site.X -> "X audio"
        Site.VIMEO -> "Vimeo audio"
        Site.DAILYMOTION -> "Dailymotion audio"
        Site.DIRECT -> {
            val raw = link.url.substringAfter("://", "").substringBefore('#').substringBefore('?').substringAfterLast('/')
            raw.ifBlank { "Audio file" }
        }
        Site.UNKNOWN -> "Audio download"
    }

    /** Adds a job, persists it and starts the foreground service. Call on the main thread. */
    fun enqueue(context: Context, link: LinkInfo, quality: AudioQuality): DlTask {
        init(context)
        val ctx = context.applicationContext
        val task = DlTask(
            id = UUID.randomUUID().toString(),
            url = link.url,
            quality = quality,
            site = link.site,
            title = defaultTitle(link),
            status = DlTask.QUEUED,
            createdAt = System.currentTimeMillis()
        )
        tasks.add(0, task)
        persist(ctx)
        pending.add(task.id)
        notifyChanged()
        DownloadService.kick(ctx)
        pump()
        return task
    }

    fun cancel(context: Context, id: String) {
        init(context)
        val ctx = context.applicationContext
        val task = tasks.firstOrNull { it.id == id } ?: return
        cancelFlags[id] = true
        if (task.status == DlTask.QUEUED) {
            pending.remove(id)
            task.status = DlTask.CANCELED
            task.stage = ""
            task.speedBps = 0
            persist(ctx)
            notifyChanged()
            DownloadService.syncFromManager(ctx)
        } else if (task.isActive) {
            task.stage = "Cancelling..."
            notifyChanged()
        }
    }

    /** v6.0.0: pauses a running download. The .part file is kept and Continue resumes it. */
    fun pause(context: Context, id: String) {
        init(context)
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (!task.isActive) return
        pauseFlags[id] = true
        task.stage = "Pausing..."
        notifyChanged()
    }

    fun retry(context: Context, id: String) {
        init(context)
        val ctx = context.applicationContext
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (task.isActive) return
        cancelFlags.remove(id)
        pauseFlags.remove(id)
        task.status = DlTask.QUEUED
        task.error = null
        task.stage = "Queued"
        task.speedBps = 0
        task.finishedAt = 0L
        if (task.total <= 0L) task.bytes = 0L
        persist(ctx)
        pending.add(id)
        notifyChanged()
        DownloadService.kick(ctx)
        pump()
    }

    /** Removes an entry from the history list. An active job is cancelled first. */
    fun remove(context: Context, id: String) {
        init(context)
        val ctx = context.applicationContext
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (task.isActive) cancelFlags[id] = true
        pending.remove(id)
        tasks.remove(task)
        if (!task.isActive) File(ctx.cacheDir, "downloads/$id.part").delete()
        persist(ctx)
        notifyChanged()
        DownloadService.syncFromManager(ctx)
    }

    internal fun clearActiveCount() {
        // Used by the service when it restarts idle.
    }

    private fun pump() {
        val ctx = app ?: return
        while (active.get() < MAX_WORKERS && pending.isNotEmpty()) {
            val id = pending.removeFirst()
            val task = tasks.firstOrNull { it.id == id } ?: continue
            if (!task.isActive) continue
            val link = LinkDetector.detect(task.url)
            if (link == null) {
                // Never leave a task stuck in the queue when its link cannot be read.
                task.status = DlTask.FAILED
                task.error = "This is not a link the app can read. Paste a full https:// link."
                task.stage = ""
                task.speedBps = 0
                task.finishedAt = System.currentTimeMillis()
                persist(ctx)
                notifyChanged()
                DownloadService.syncFromManager(ctx)
                continue
            }
            active.incrementAndGet()
            val item = WorkItem(id, link, task.quality)
            try {
                pool.execute { runWork(ctx, item) }
            } catch (t: Throwable) {
                active.decrementAndGet()
                task.status = DlTask.FAILED
                task.error = "Could not start this download. Tap Retry."
                task.stage = ""
                persist(ctx)
                notifyChanged()
            }
        }
    }

    private fun runWork(ctx: Context, item: WorkItem) {
        var tempFile: File? = null
        try {
            main.post {
                taskById(item.id)?.let {
                    it.status = DlTask.RESOLVING
                    it.stage = "Reading the link..."
                    notifyChanged()
                }
            }
                        val onStage: (String) -> Unit = { stage ->
                main.post {
                    taskById(item.id)?.let {
                        if (it.isActive) {
                            it.stage = stage
                            notifyChanged()
                            DownloadService.syncFromManager(ctx)
                        }
                    }
                }
            }
            fun publishResolved(r: ResolvedAudio) {
                main.post {
                    taskById(item.id)?.let {
                        it.title = r.title
                        it.artist = r.artist
                        it.ext = r.ext
                        it.mime = r.mime
                        it.note = r.note
                        if (r.sizeBytes > 0) it.total = r.sizeBytes
                        it.status = DlTask.DOWNLOADING
                        it.stage = ""
                        it.error = null
                        persist(ctx)
                        notifyChanged()
                    }
                }
            }
            var resolved = DownloadEngine.resolve(item.link, item.quality, onStage = onStage)
            publishResolved(resolved)

            val dir = File(ctx.cacheDir, "downloads")
            if (!dir.exists()) dir.mkdirs()
            val temp = File(dir, item.id + ".part")
            tempFile = temp

            var lastBytes = 0L
            var lastTime = 0L
            resolved = downloadStream(ctx, item, resolved, temp, onStage, { r ->
                publishResolved(r)
            }) { written, total ->
                val now = System.currentTimeMillis()
                if (now - lastTime >= 250L) {
                    val inst = if (lastTime > 0L) ((written - lastBytes) * 1000L / (now - lastTime)) else 0L
                    val smooth = if (inst > 0) inst else 0L
                    lastBytes = written
                    lastTime = now
                    main.post {
                        taskById(item.id)?.let {
                            if (it.isActive) {
                                it.bytes = written
                                if (total > 0) it.total = total
                                it.speedBps = smooth
                                persistThrottled(ctx)
                                notifyChanged()
                            }
                        }
                    }
                }
            }

            // Finished. Move into the library as one complete file.
            main.post {
                taskById(item.id)?.let { task ->
                    if (cancelFlags[item.id] == true) return@let
                    task.status = DlTask.DOWNLOADING
                    task.stage = "Saving to ${UserData.downloadsFolder(ctx)}..."
                    notifyChanged()
                }
            }
            val fileName = FormatPicker.fileName(resolved.title, resolved.artist, resolved.ext)
            val saved = saveToLibrary(ctx, temp, fileName, resolved)
            val finalLength = temp.length()
            temp.delete()
            cancelFlags.remove(item.id)

            main.post {
                taskById(item.id)?.let { task ->
                    task.status = DlTask.DONE
                    task.bytes = if (task.total > 0) task.total else finalLength.coerceAtLeast(task.bytes)
                    task.total = task.bytes
                    task.speedBps = 0
                    task.stage = ""
                    task.error = null
                    task.filePath = saved.second
                    task.songId = saved.first
                    task.finishedAt = System.currentTimeMillis()
                    persist(ctx)
                    notifyChanged()
                }
                try {
                    LibraryRepository.refresh(ctx)
                } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                DownloadService.notifyDone(ctx, taskById(item.id))
                finishWork(ctx)
            }
        } catch (e: PausedException) {
            // v6.0.0: keep the temp .part file and the bytes so Continue resumes with Range.
            pauseFlags.remove(item.id)
            main.post {
                taskById(item.id)?.let { task ->
                    task.status = DlTask.PAUSED
                    task.speedBps = 0
                    task.stage = ""
                    task.error = null
                    persist(ctx)
                    notifyChanged()
                }
                finishWork(ctx)
            }
        } catch (e: CancelledException) {
            tempFile?.delete()
            cancelFlags.remove(item.id)
            main.post {
                taskById(item.id)?.let { task ->
                    task.status = DlTask.CANCELED
                    task.bytes = 0L
                    task.total = 0L
                    task.speedBps = 0
                    task.stage = ""
                    task.error = null
                    persist(ctx)
                    notifyChanged()
                }
                finishWork(ctx)
            }
        } catch (e: ResolveException) {
            cancelFlags.remove(item.id)
            main.post {
                taskById(item.id)?.let { task ->
                    task.status = DlTask.FAILED
                    task.error = e.message ?: "Could not resolve this link"
                    task.speedBps = 0
                    task.stage = ""
                    task.finishedAt = System.currentTimeMillis()
                    persist(ctx)
                    notifyChanged()
                }
                finishWork(ctx)
            }
        } catch (e: Throwable) {
            cancelFlags.remove(item.id)
            val msg = when (e) {
                is IOException -> "Network error: ${e.message ?: "connection lost"}. Tap Retry to resume."
                is OutOfMemoryError -> "Not enough memory to finish this download"
                else -> "Download failed: ${e.message ?: e.javaClass.simpleName}"
            }
            main.post {
                taskById(item.id)?.let { task ->
                    task.status = DlTask.FAILED
                    task.error = msg
                    task.speedBps = 0
                    task.stage = ""
                    task.finishedAt = System.currentTimeMillis()
                    persist(ctx)
                    notifyChanged()
                }
                finishWork(ctx)
            }
        }
    }

    private fun finishWork(ctx: Context) {
        active.decrementAndGet()
        pump()
        DownloadService.syncFromManager(ctx)
    }

    private class CancelledException : Exception("Cancelled")
    private class PausedException : Exception("Paused")

    private class HttpStatusException(val code: Int, val detail: String = "") : IOException("server returned HTTP $code")

    private fun describeHttpError(code: Int, site: Site): String {
        val name = if (site == Site.YOUTUBE) "YouTube's media server" else "The media server"
        val extra = when (code) {
            403 -> " It refused the download link. Tap Retry to get a fresh link from another client."
            410 -> " The download link expired. Tap Retry to get a fresh link."
            404 -> " The file was not found on the server. Tap Retry."
            429 -> " Too many requests right now. Wait a moment and tap Retry."
            in 500..599 -> " The server had a problem. Tap Retry in a moment."
            else -> ""
        }
        return "$name returned HTTP $code.$extra If it still fails, use Open in browser or Share link."
    }

    /**
     * Streams the resolved URL into [temp] and returns the resolved stream that was actually
     * used. Resumes with HTTP Range when a partial file exists. When the media server answers
     * 403/410 (expired or refused link), it asks the resolver for a fresh URL, avoiding the
     * client that just failed, and retries the download up to 4 times.
     */
    private fun downloadStream(
        ctx: Context,
        item: WorkItem,
        initial: ResolvedAudio,
        temp: File,
        onStage: (String) -> Unit,
        onFresh: (ResolvedAudio) -> Unit,
        onProgress: (written: Long, total: Long) -> Unit
    ): ResolvedAudio {
        var current = initial
        val avoid = LinkedHashSet<String>()
        var attempt = 0
        while (true) {
            attempt++
            try {
                fetchOnce(item, current, temp, onProgress)
                return current
            } catch (e: HttpStatusException) {
                val retryable = e.code in 400..499 || e.code >= 500
                if (retryable && attempt <= 4) {
                    if (cancelFlags[item.id] == true) throw CancelledException()
                    if (current.clientKey.isNotBlank()) avoid.add(current.clientKey)
                    onStage("Server returned HTTP ${e.code}. Getting a fresh link (try $attempt)…")
                    val next = try {
                        DownloadEngine.resolve(item.link, item.quality, avoid, onStage)
                    } catch (re: ResolveException) {
                        throw IOException(describeHttpError(e.code, current.site) + " Fresh link failed: ${re.message ?: "unknown error"}")
                    }
                    if (next.url == current.url && next.clientKey == current.clientKey) {
                        throw IOException(describeHttpError(e.code, current.site))
                    }
                    current = next
                    if (temp.exists()) temp.delete()
                    onFresh(current)
                    continue
                }
                throw IOException(describeHttpError(e.code, current.site))
            }
        }
    }

    /** One download attempt with the exact headers of the client that produced the URL. */
    private fun fetchOnce(
        item: WorkItem,
        resolved: ResolvedAudio,
        temp: File,
        onProgress: (written: Long, total: Long) -> Unit
    ) {
        var freshRetry = false
        if (resolved.hlsPlaylist.isNotBlank()) {
            downloadHls(item, resolved, temp, onProgress)
            return
        }
        while (true) {
            val existing = if (temp.exists()) temp.length() else 0L
            val conn = (URL(resolved.url).openConnection() as HttpURLConnection)
            try {
                conn.connectTimeout = 25_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                conn.useCaches = false
                conn.setRequestProperty("Accept-Encoding", "identity")
                resolved.headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                // Always send Range, the same way the probe did. A fresh download asks for
                // bytes=0- which also works on CDNs that dislike a plain GET without Range.
                conn.setRequestProperty("Range", "bytes=$existing-")
                conn.connect()
                val code = conn.responseCode
                if (code == 416 && existing > 0 && !freshRetry) {
                    // Server no longer accepts the resume point: start once from zero.
                    conn.disconnect()
                    temp.delete()
                    freshRetry = true
                    continue
                }
                if (code !in 200..299) {
                    var detail = ""
                    try {
                        detail = conn.errorStream?.use { s ->
                            String(s.readBytes().take(300).toByteArray(), Charsets.UTF_8)
                        }.orEmpty()
                    } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
                    conn.disconnect()
                    throw HttpStatusException(code, detail)
                }
                val append = existing > 0 && code == 206
                val base = if (append) existing else 0L
                val len = conn.contentLengthLong
                val total = when {
                    append && len > 0 -> existing + len
                    len > 0 -> len
                    resolved.sizeBytes > 0 -> resolved.sizeBytes
                    else -> -1L
                }
                onProgress(base, total)
                try {
                    conn.inputStream.use { input ->
                        FileOutputStream(temp, append).use { output ->
                            val buf = ByteArray(32 * 1024)
                            var written = base
                            while (true) {
                                if (cancelFlags[item.id] == true) throw CancelledException()
                                if (pauseFlags[item.id] == true) throw PausedException()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                written += n
                                onProgress(written, total)
                            }
                            output.flush()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                if (temp.length() <= 0L) throw IOException("the file was empty")
                return
            } catch (e: CancelledException) {
                conn.disconnect()
                throw e
            } catch (e: HttpStatusException) {
                throw e
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
        }
    }

    /**
     * Downloads an HLS audio playlist (fMP4 AAC): the EXT-X-MAP init file and every segment
     * are written in order into one .m4a file. Used by SoundCloud tracks.
     */
    private fun downloadHls(
        item: WorkItem,
        resolved: ResolvedAudio,
        temp: File,
        onProgress: (written: Long, total: Long) -> Unit
    ) {
        val pl = DownloadEngine.request(
            resolved.hlsPlaylist, headers = resolved.headers, timeoutMs = 20_000, maxBytes = 1_000_000
        )
        if (pl.code !in 200..299) throw IOException("playlist returned HTTP ${pl.code}")
        val base = resolved.hlsPlaylist
        val lines = pl.text().lines().map { it.trim() }
        val count = lines.count { it.isNotBlank() && !it.startsWith("#") }
        if (count == 0) throw IOException("the playlist had no audio segments")
        FileOutputStream(temp, false).use { out ->
            for (line in lines) {
                if (cancelFlags[item.id] == true) throw CancelledException()
                if (line.startsWith("#EXT-X-MAP:")) {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: continue
                    val u = URL(URL(base), uri).toString()
                    val r = DownloadEngine.request(u, headers = resolved.headers, timeoutMs = 25_000, maxBytes = 8_000_000)
                    if (r.code !in 200..299) throw IOException("audio init returned HTTP ${r.code}")
                    out.write(r.body)
                } else if (line.isNotBlank() && !line.startsWith("#")) {
                    val u = URL(URL(base), line).toString()
                    val r = DownloadEngine.request(u, headers = resolved.headers, timeoutMs = 25_000, maxBytes = 16_000_000)
                    if (r.code !in 200..299) throw IOException("audio part returned HTTP ${r.code}")
                    out.write(r.body)
                    out.flush()
                    onProgress(out.channel.size(), -1L)
                }
            }
        }
        if (temp.length() <= 0L) throw IOException("the file was empty")
    }

    /**
     * Copies the complete temp file into the Music+ folder and MediaStore, then returns
     * (songId, saved display name). On API 29+ the row stays hidden (IS_PENDING=1) until the
     * copy is done, so no half file can appear in the library.
     */
    private fun saveToLibrary(ctx: Context, temp: File, fileName: String, resolved: ResolvedAudio): Pair<Long, String> {
        val mime = if (resolved.mime.startsWith("audio/")) resolved.mime else FormatPicker.mimeForExt(resolved.ext)
        val folder = UserData.downloadsFolder(ctx)
        val tree = UserData.downloadsTree(ctx)
        // v6.0.0 storage resolver: SAF folder the user picked, then MediaStore Music/Music+ on
        // API 29+, then the app-owned Music+ folder which Android always allows. A refused
        // folder is never a dead end: the next target is tried and the task note says so.
        val plan = StorageRules.plan(Build.VERSION.SDK_INT, tree.isNotBlank())
        val errors = ArrayList<String>()
        for (mode in plan) {
            try {
                when (mode) {
                    StorageRules.MODE_SAF -> return saveToTree(ctx, tree, temp, fileName, mime, resolved)
                    StorageRules.MODE_MEDIASTORE -> return saveToMediaStore(ctx, temp, fileName, mime, resolved, folder)
                    else -> return saveToAppFolder(ctx, temp, fileName, mime, resolved)
                }
            } catch (e: Throwable) {
                errors.add("$mode: ${e.message ?: e.javaClass.simpleName}")
                CrashLog.handled(ctx, e, "download save $mode")
            }
        }
        throw IOException("Could not save the file: " + errors.joinToString("; "))
    }

    private fun uniqueDisplay(ctx: Context, dir: File?, fileName: String): String {
        var display = fileName
        if (dir == null) return display
        var n = 2
        while (File(dir, display).exists() && n <= 50) {
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "m4a")
            display = "$base ($n).$ext"
            n++
        }
        return display
    }

    /** SAF: writes into the folder the user picked with the system picker. */
    private fun saveToTree(ctx: Context, tree: String, temp: File, fileName: String, mime: String, resolved: ResolvedAudio): Pair<Long, String> {
        val cr = ctx.contentResolver
        val treeUri = Uri.parse(tree)
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        var display = fileName
        var n = 2
        while (n <= 50 && treeHasName(ctx, parent, display)) {
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "m4a")
            display = "$base ($n).$ext"
            n++
        }
        val uri = DocumentsContract.createDocument(cr, parent, mime, display)
            ?: throw IOException("could not create the file in the chosen folder")
        try {
            cr.openOutputStream(uri, "w")?.use { out ->
                temp.inputStream().use { input -> input.copyTo(out, 32 * 1024) }
            } ?: throw IOException("could not open the chosen folder for writing")
            // Best effort: ask the media scanner to index the new file when the provider is
            // the normal phone storage, so it appears in the library at once.
            try {
                if (docId.startsWith("primary:")) {
                    val rel = docId.substringAfter("primary:").trimEnd('/')
                    val abs = File(Environment.getExternalStorageDirectory(), "$rel/$display").absolutePath
                    MediaScannerConnection.scanFile(ctx, arrayOf(abs), arrayOf(mime), null)
                }
            } catch (_: Throwable) {
                // harmless: optional call, failure is safe to ignore
            }
            return -1L to display
        } catch (e: Throwable) {
            try {
                DocumentsContract.deleteDocument(cr, uri)
            } catch (_: Throwable) {
                // harmless: optional call, failure is safe to ignore
            }
            throw IOException(e.message ?: "could not save the file")
        }
    }

    private fun treeHasName(ctx: Context, parent: Uri, name: String): Boolean {
        return try {
            val c = DocumentsContract.buildChildDocumentsUriUsingTree(
                parent,
                DocumentsContract.getDocumentId(parent).substringAfterLast(':')
            )
            var found = false
            ctx.contentResolver.query(c, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    if (cur.getString(0) == name) { found = true; break }
                }
            }
            found
        } catch (_: Throwable) {
            false
        }
    }

    /** MediaStore (API 29+): Music/Music+ with RELATIVE_PATH. No storage permission needed. */
    private fun saveToMediaStore(ctx: Context, temp: File, fileName: String, mime: String, resolved: ResolvedAudio, folder: String): Pair<Long, String> {
        val resolver = ctx.contentResolver
        val rel = StorageRules.mediaStoreRelative(folder, Build.VERSION.SDK_INT)
        var display = fileName
        var n = 2
        while (nameExists(ctx, display, rel) && n <= 50) {
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "m4a")
            display = "$base ($n).$ext"
            n++
        }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, display)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "$rel/")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
            put(MediaStore.Audio.Media.TITLE, FormatPicker.tidyText(resolved.title).ifBlank { "Audio" })
            put(MediaStore.Audio.Media.ARTIST, FormatPicker.tidyText(resolved.artist))
            put(MediaStore.Audio.Media.ALBUM, rel.substringAfterLast('/').ifBlank { "Music+" })
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("could not create the file in $rel")
        try {
            resolver.openOutputStream(uri, "w")?.use { out ->
                temp.inputStream().use { input -> input.copyTo(out, 32 * 1024) }
            } ?: throw IOException("could not open the $rel file for writing")
            val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            val songId = try {
                ContentUris.parseId(uri)
            } catch (_: Exception) {
                -1L
            }
            try {
                MediaScannerConnection.scanFile(ctx, arrayOf(uri.toString()), arrayOf(mime), null)
            } catch (_: Throwable) {
                // harmless: optional call, failure is safe to ignore
            }
            return songId to "$rel/$display"
        } catch (e: Throwable) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Throwable) {
                // harmless: optional call, failure is safe to ignore
            }
            throw IOException(e.message ?: "could not save the file")
        }
    }

    /** App-owned Music+ folder: getExternalFilesDir(DIRECTORY_MUSIC)/Music+. Always allowed. */
    private fun saveToAppFolder(ctx: Context, temp: File, fileName: String, mime: String, resolved: ResolvedAudio): Pair<Long, String> {
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(ctx.filesDir, "Music")
        val dir = File(base, StorageRules.APP_FOLDER)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("could not create the Music+ folder")
        val display = uniqueDisplay(ctx, dir, fileName)
        val out = File(dir, display)
        temp.inputStream().use { input ->
            FileOutputStream(out).use { o -> input.copyTo(o, 32 * 1024) }
        }
        var songId = -1L
        try {
            MediaScannerConnection.scanFile(ctx, arrayOf(out.absolutePath), arrayOf(mime)) { _, uri ->
                if (uri != null) {
                    try {
                        songId = ContentUris.parseId(uri)
                    } catch (_: Exception) {
                        // harmless: optional call, failure is safe to ignore
                    }
                }
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        return songId to out.absolutePath
    }

    private fun nameExists(ctx: Context, display: String, folder: String): Boolean {
        return try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(display, "$folder/"), null
            )?.use { it.moveToFirst() } ?: false
        } catch (_: Throwable) {
            false
        }
    }
}
