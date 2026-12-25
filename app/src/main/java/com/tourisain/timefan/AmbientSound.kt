package com.tourisain.timefan

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * One focus ambience at a time, either a user-imported file or a high-quality
 * public-domain recording from Wikimedia Commons. Remote tracks are streamed
 * immediately and cached locally for later offline sessions.
 */
object AmbientSound {
    private const val PREFS = "timefan_audio"
    private const val KEY_ENABLED = "ambient_enabled"
    private const val KEY_PATH = "ambient_path"
    private const val KEY_NAME = "ambient_name"
    private const val KEY_REMOTE_URL = "ambient_remote_url"
    private const val KEY_REMOTE_ID = "ambient_remote_id"
    private const val KEY_SELECTED_ID = "ambient_selected_id"
    private const val MAX_BYTES = 32L * 1024L * 1024L

    private lateinit var appContext: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var player: MediaPlayer? = null
    private var playing = false
    private var preparing = false
    private var suspended = false
    private var cacheThread: Thread? = null
    private var cachingId: String? = null
    private var failedUrl: String? = null
    private var failedAt = 0L

    var enabled: Boolean = false
        private set
    var displayName: String? = null
        private set
    var selectedTrackId: String? = null
        private set
    private var path: String? = null
    private var remoteUrl: String? = null
    private var remoteId: String? = null

    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        path = prefs.getString(KEY_PATH, null)
        displayName = prefs.getString(KEY_NAME, null)
        remoteUrl = prefs.getString(KEY_REMOTE_URL, null)
        remoteId = prefs.getString(KEY_REMOTE_ID, null)
        selectedTrackId = prefs.getString(KEY_SELECTED_ID, remoteId)
        if (path != null && !File(path!!).exists()) path = null
        if (selectedTrackId != null && path == null) {
            val cache = cachedFile(selectedTrackId!!)
            if (cache.exists()) path = cache.absolutePath
        }
        if (path == null && remoteUrl == null) enabled = false
        initialized = true
    }

    fun setEnabled(value: Boolean) {
        if (!initialized) return
        enabled = value && hasSound()
        persist()
        sync(TimerEngine.state)
    }

    fun hasSound(): Boolean = (path != null && File(path!!).exists()) || remoteUrl != null

    fun importUri(uri: Uri): Boolean {
        if (!initialized) return false
        val resolver = appContext.contentResolver
        val name = queryName(uri) ?: "专注音效"
        val extension = extensionFor(uri, name)
        val dir = File(appContext.filesDir, "sounds").apply { mkdirs() }
        val temp = File(dir, "ambient_import.tmp")

        val copied = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BYTES) error("audio too large")
                        output.write(buffer, 0, read)
                    }
                }
            } ?: error("no input stream")
            temp.length() > 0
        }.getOrDefault(false)

        if (!copied || !canPlay(temp)) {
            temp.delete()
            return false
        }
        val destination = File(dir, "ambient_${System.currentTimeMillis()}.$extension")
        if (!temp.renameTo(destination)) {
            temp.copyTo(destination, overwrite = true)
            temp.delete()
        }
        val old = path
        path = destination.absolutePath
        remoteUrl = null
        remoteId = null
        selectedTrackId = null
        displayName = name
        enabled = true
        persist()
        if (old != null && old != path) runCatching { File(old).delete() }
        releasePlayer()
        sync(TimerEngine.state)
        return true
    }

    /** Choose one of the packaged public-domain piano recordings. */
    fun selectRemote(track: PianoTrack) {
        if (!initialized) return
        releasePlayer()
        path = null
        remoteUrl = track.url
        remoteId = track.id
        selectedTrackId = track.id
        displayName = track.displayName
        enabled = true
        failedUrl = null
        failedAt = 0L
        persist()
        startCache(track)
        sync(TimerEngine.state)
    }

    fun clear() {
        if (!initialized) return
        releasePlayer()
        path?.let { runCatching { File(it).delete() } }
        remoteId?.let { runCatching { cachedFile(it).delete() } }
        path = null
        remoteUrl = null
        remoteId = null
        selectedTrackId = null
        displayName = null
        enabled = false
        persist()
        sync(TimerEngine.state)
    }

    /** Pause ambience while the piano hall plays its own preview. */
    fun suspendForPreview() {
        suspended = true
        pausePlayer()
    }

    fun resumeAfterPreview() {
        suspended = false
        sync(TimerEngine.state)
    }

    fun cachedFile(trackId: String): File =
        File(File(appContext.filesDir, "piano").apply { mkdirs() }, "$trackId.audio")

    fun sync(state: TimerState) {
        if (!initialized || suspended) return
        val shouldPlay = enabled && state.mode == TimerMode.FOCUS && state.phase == TimerPhase.RUNNING
        if (shouldPlay) startPlayer() else pausePlayer()
    }

    private fun startPlayer() {
        if (playing || preparing) return
        val selected = selectedTrackId
        val local = sequenceOf(
            path,
            selected?.let { cachedFile(it).absolutePath },
        ).filterNotNull().firstOrNull { File(it).exists() }
        val source = local ?: remoteUrl ?: return
        if (source == failedUrl && System.currentTimeMillis() - failedAt < 20_000L) return
        releasePlayer()
        val mediaPlayer = MediaPlayer()
        val isRemote = local == null
        val started = runCatching {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mediaPlayer.setDataSource(source)
            mediaPlayer.isLooping = true
            mediaPlayer.setVolume(0.30f, 0.30f)
            if (isRemote) {
                preparing = true
                player = mediaPlayer
                mediaPlayer.setOnPreparedListener { mp ->
                    preparing = false
                    if (player === mp && !suspended && enabled) {
                        runCatching { mp.start() }
                        playing = true
                    } else {
                        runCatching { mp.release() }
                        if (player === mp) player = null
                    }
                }
                mediaPlayer.setOnErrorListener { _, _, _ ->
                    preparing = false
                    playing = false
                    failedUrl = source
                    failedAt = System.currentTimeMillis()
                    player = null
                    runCatching { mediaPlayer.release() }
                    true
                }
                mediaPlayer.prepareAsync()
            } else {
                mediaPlayer.prepare()
                mediaPlayer.start()
                player = mediaPlayer
                playing = true
            }
        }.isSuccess
        if (!started) {
            preparing = false
            playing = false
            player = null
            runCatching { mediaPlayer.release() }
        }
    }

    private fun pausePlayer() {
        if (preparing) {
            releasePlayer()
            return
        }
        val mediaPlayer = player ?: return
        runCatching { if (mediaPlayer.isPlaying) mediaPlayer.pause() }
        playing = false
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.release() } }
        player = null
        playing = false
        preparing = false
    }

    private fun startCache(track: PianoTrack) {
        pruneCache(track.id)
        val destination = cachedFile(track.id)
        if (destination.exists() && destination.length() > 0) return
        if (cachingId == track.id && cacheThread?.isAlive == true) return
        cachingId = track.id
        cacheThread = Thread {
            val dir = destination.parentFile ?: return@Thread
            dir.mkdirs()
            val temp = File(dir, "${track.id}.part")
            var connection: HttpURLConnection? = null
            val ok = try {
                runCatching {
                    connection = (URL(track.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "TimeFan/1.6 (public-domain piano cache)")
                    }
                    val code = connection!!.responseCode
                    if (code !in 200..299) error("http $code")
                    connection!!.inputStream.use { input ->
                        FileOutputStream(temp).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_BYTES) error("audio too large")
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    if (temp.length() <= 0) error("empty file")
                    if (!temp.renameTo(destination)) {
                        temp.copyTo(destination, overwrite = true)
                        temp.delete()
                    }
                    true
                }.getOrElse {
                    temp.delete()
                    false
                }
            } finally {
                connection?.disconnect()
            }
            if (ok) {
                mainHandler.post {
                    if (selectedTrackId == track.id) {
                        path = destination.absolutePath
                        persist()
                        if (enabled && !suspended && TimerEngine.state.isRunning) {
                            if (!playing) {
                                releasePlayer()
                                sync(TimerEngine.state)
                            }
                        }
                    }
                }
            }
            cachingId = null
        }.apply { isDaemon = true }.also { it.start() }
    }

    private fun pruneCache(keepId: String) {
        val dir = File(appContext.filesDir, "piano")
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(".audio") }
            ?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        var count = files.count { it.name != "$keepId.audio" }
        for (file in files) {
            if (file.name == "$keepId.audio") continue
            if (count > 7 || total > 180L * 1024L * 1024L) {
                total -= file.length()
                count -= 1
                runCatching { file.delete() }
            }
        }
    }

    private fun persist() {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_PATH, path)
            .putString(KEY_NAME, displayName)
            .putString(KEY_REMOTE_URL, remoteUrl)
            .putString(KEY_REMOTE_ID, remoteId)
            .putString(KEY_SELECTED_ID, selectedTrackId)
            .apply()
    }

    private fun canPlay(file: File): Boolean = runCatching {
        val test = MediaPlayer()
        test.setDataSource(file.absolutePath)
        test.prepare()
        test.release()
        true
    }.getOrDefault(false)

    private fun queryName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun extensionFor(uri: Uri, name: String): String {
        val fromName = name.substringAfterLast('.', "").lowercase()
        if (fromName in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac")) return fromName
        return when (appContext.contentResolver.getType(uri)) {
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/ogg" -> "ogg"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/flac" -> "flac"
            else -> "audio"
        }
    }
}
