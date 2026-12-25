package com.tourisain.timefan

import android.content.Context
import org.json.JSONArray

data class PianoTrack(
    val id: String,
    val title: String,
    val composer: String,
    val performer: String,
    val durationSeconds: Int,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val url: String,
    val license: String,
    val licenseUrl: String,
    val source: String,
) {
    val displayName: String
        get() = if (composer.isBlank()) title else "$composer · $title"
}

/** The 100-track public-domain piano catalog is a packaged asset, not audio. */
object PianoCatalog {
    private var loaded = false
    var tracks: List<PianoTrack> = emptyList()
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        tracks = runCatching {
            val text = context.assets.open("piano_catalog.json").bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        PianoTrack(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            composer = o.optString("composer", "古典钢琴"),
                            performer = o.optString("performer", "公版演奏"),
                            durationSeconds = o.optInt("duration", 0),
                            bitrateKbps = o.optInt("bitrate", 0),
                            sizeBytes = o.optLong("size", 0L),
                            url = o.getString("url"),
                            license = o.optString("license", "Public domain"),
                            licenseUrl = o.optString("licenseUrl", ""),
                            source = o.optString("source", ""),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun find(id: String?): PianoTrack? = tracks.firstOrNull { it.id == id }
}
