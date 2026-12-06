package com.example.data.remote

import com.example.data.auth.DeviceCodeAuthManager
import com.example.data.model.ChannelSearchResult
import com.example.data.model.StreamOption
import com.example.data.model.VideoDetail
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Direct YouTube InnerTube client. It does not depend on public Piped or
 * Invidious instances. YouTube may change this unofficial interface at any time.
 */
object InnerTubeApi {
    private const val ENDPOINT = "https://www.youtube.com/youtubei/v1/"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private data class Profile(val name: String, val id: String, val version: String, val agent: String)

    private val profiles = listOf(
        Profile("ANDROID_VR", "28", "1.60.19", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L) gzip"),
        Profile("IOS", "5", "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"),
        Profile("ANDROID", "3", "20.10.38", "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US) gzip"),
        Profile("WEB", "1", "2.20250312.01.00", "Mozilla/5.0")
    )

    private fun context(profile: Profile) = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", profile.name)
            put("clientVersion", profile.version)
            put("hl", "en")
            put("gl", "US")
        })
        put("user", JSONObject().put("lockedSafetyMode", false))
        put("request", JSONObject().put("useSsl", true))
    }

    private suspend fun post(path: String, profile: Profile, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(ENDPOINT + path + "?prettyPrint=false")
            .header("User-Agent", profile.agent)
            .header("X-YouTube-Client-Name", profile.id)
            .header("X-YouTube-Client-Version", profile.version)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .apply { DeviceCodeAuthManager.currentAccessToken()?.let { header("Authorization", "Bearer $it") } }
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        NetworkClient.okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = body.replace(Regex("\\s+"), " ").take(260)
                throw IOException(
                    "YouTube InnerTube HTTP ${response.code}" +
                        if (detail.isNotBlank()) ": $detail" else ""
                )
            }
            return JSONObject(body)
        }
    }

    private fun requestBody(profile: Profile) = JSONObject().put("context", context(profile))

    suspend fun search(query: String): Pair<List<VideoItem>, List<ChannelSearchResult>> =
        withContext(Dispatchers.IO) {
            var last: Throwable? = null
            for (profile in profiles) {
                try {
                    val root = post("search", profile, requestBody(profile).put("query", query))
                    val videos = mutableListOf<VideoItem>()
                    val channels = mutableListOf<ChannelSearchResult>()
                    walk(root) { node ->
                        when {
                            node.has("videoRenderer") -> parseVideo(node.optJSONObject("videoRenderer"))?.let(videos::add)
                            node.has("compactVideoRenderer") -> parseVideo(node.optJSONObject("compactVideoRenderer"))?.let(videos::add)
                            node.has("channelRenderer") -> parseChannel(node.optJSONObject("channelRenderer"))?.let(channels::add)
                        }
                    }
                    return@withContext videos.distinctBy { it.videoId } to channels.distinctBy { it.channelId }
                } catch (t: Throwable) { last = t }
            }
            throw last ?: IOException("YouTube search failed")
        }

    suspend fun feed(category: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val normalized = category.trim().lowercase()
        val browseId = when (normalized) {
            "home" -> "FEwhat_to_watch"
            "trending" -> "FEtrending"
            else -> null
        }
        if (browseId != null) {
            var last: Throwable? = null
            for (profile in profiles) {
                try {
                    val root = post("browse", profile, requestBody(profile).put("browseId", browseId))
                    val items = parseVideos(root)
                    if (items.isNotEmpty()) return@withContext items
                } catch (t: Throwable) { last = t }
            }
            if (normalized == "home") {
                // Keep the fallback aligned with Home recommendations, not the Trending page.
                return@withContext search("popular videos").first
            }
            return@withContext search("trending videos").first
        }
        val query = when (normalized) {
            "science & tech" -> "science technology"
            "films" -> "movie trailers"
            else -> category
        }
        search(query).first
    }

    /** Signed-in YouTube subscriptions feed (separate from locally saved channel shortcuts). */
    suspend fun subscriptionsFeed(): List<VideoItem> = withContext(Dispatchers.IO) {
        var last: Throwable? = null
        for (profile in profiles) {
            try {
                val root = post("browse", profile, requestBody(profile).put("browseId", "FEsubscriptions"))
                val items = parseVideos(root)
                if (items.isNotEmpty()) return@withContext items
            } catch (error: Throwable) {
                last = error
            }
        }
        throw last ?: IOException("Unable to load the YouTube subscriptions feed")
    }

    suspend fun channelVideos(channelId: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val browseId = if (channelId.startsWith("UC")) channelId else "UC$channelId"
        var last: Throwable? = null
        for (profile in profiles) {
            try {
                val body = requestBody(profile).put("browseId", browseId)
                    .put("params", "EgZ2aWRlb3PyBgQKAjoA")
                val items = parseVideos(post("browse", profile, body))
                if (items.isNotEmpty()) return@withContext items
            } catch (t: Throwable) { last = t }
        }
        throw last ?: IOException("Unable to load channel videos")
    }

    suspend fun video(videoId: String): VideoDetail = withContext(Dispatchers.IO) {
        var last: Throwable? = null
        for (profile in profiles) {
            try {
                val body = requestBody(profile).put("videoId", videoId)
                    .put("contentCheckOk", true).put("racyCheckOk", true)
                val root = post("player", profile, body)
                val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                val reason = root.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
                if (status != "OK") throw IOException(reason.ifBlank { "Video unavailable (${status.ifBlank { "unknown" }})" })
                val details = root.optJSONObject("videoDetails") ?: JSONObject()
                val streams = mutableListOf<StreamOption>()
                val streaming = root.optJSONObject("streamingData") ?: JSONObject()
                streaming.optJSONArray("formats").addFormats(streams, false)
                streaming.optJSONArray("adaptiveFormats").addFormats(streams, true)
                streaming.optString("hlsManifestUrl").takeIf { it.startsWith("http") }?.let {
                    streams.add(0, StreamOption("Auto (HLS)", it, "application/x-mpegURL", isHls = true))
                }
                if (streams.isEmpty()) throw IOException("YouTube returned no directly playable stream URLs. This video may require signature deciphering.")
                val id = details.optString("videoId", videoId)
                val item = VideoItem(
                    videoId = id,
                    title = details.optString("title", "YouTube video"),
                    originalTitle = details.optString("title", "YouTube video"),
                    channelName = details.optString("author", "Unknown channel"),
                    channelId = details.optString("channelId", ""),
                    thumbnailUrl = bestThumbnail(details.optJSONObject("thumbnail")),
                    durationSeconds = details.optString("lengthSeconds").toIntOrNull() ?: 0,
                    viewCount = details.optString("viewCount").toLongOrNull() ?: 0L,
                    isLive = details.optBoolean("isLiveContent", false)
                )
                val related = runCatching {
                    val next = post("next", profile, requestBody(profile).put("videoId", id))
                    parseVideos(next)
                }.getOrDefault(emptyList())
                return@withContext VideoDetail(
                    video = item,
                    description = details.optString("shortDescription", ""),
                    streamOptions = streams.distinctBy { it.url },
                    hlsUrl = streaming.optString("hlsManifestUrl").takeIf { it.startsWith("http") },
                    relatedVideos = related
                )
            } catch (t: Throwable) { last = t }
        }
        throw last ?: IOException("Unable to extract video")
    }

    suspend fun testConnection(): Int = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val result = search("music").first
        if (result.isEmpty()) throw IOException("YouTube responded but returned no videos")
        (System.currentTimeMillis() - started).toInt()
    }

    private fun JSONArray?.addFormats(out: MutableList<StreamOption>, adaptive: Boolean) {
        if (this == null) return
        for (i in 0 until length()) {
            val f = optJSONObject(i) ?: continue
            val url = f.optString("url")
            // signatureCipher/cipher URLs are intentionally not treated as playable.
            if (!url.startsWith("https://")) continue
            val mime = f.optString("mimeType", "video/mp4").substringBefore(';')
            val audio = mime.startsWith("audio/")
            if (adaptive && !audio) continue
            if (!adaptive && audio) continue
            val quality = f.optString("qualityLabel").ifBlank {
                f.optString("audioQuality").ifBlank { f.optString("quality", "Auto") }
            }
            out.add(StreamOption(
                label = quality,
                url = url,
                mimeType = mime,
                isAudioOnly = audio
            ))
        }
    }

    private fun parseVideos(root: JSONObject): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        walk(root) { node ->
            when {
                node.has("videoRenderer") -> parseVideo(node.optJSONObject("videoRenderer"))?.let(result::add)
                node.has("compactVideoRenderer") -> parseVideo(node.optJSONObject("compactVideoRenderer"))?.let(result::add)
            }
        }
        return result.distinctBy { it.videoId }
    }

    private fun parseVideo(v: JSONObject?): VideoItem? {
        if (v == null) return null
        val id = v.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = text(v.optJSONObject("title")).ifBlank { "YouTube video" }
        val owner = v.optJSONObject("ownerText") ?: v.optJSONObject("shortBylineText")
        val channel = text(owner).ifBlank { "YouTube" }
        val channelId = findFirstString(owner, "browseId").orEmpty()
        val thumbnail = bestThumbnail(v.optJSONObject("thumbnail"))
            .ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }
        val duration = text(v.optJSONObject("lengthText"))
        val views = text(v.optJSONObject("viewCountText")).filter { it.isDigit() || it == ',' }.replace(",", "").toLongOrNull() ?: 0L
        return VideoItem(
            videoId = id, title = title, originalTitle = title,
            channelName = channel, channelId = channelId,
            thumbnailUrl = thumbnail,
            durationSeconds = parseDuration(duration),
            viewCount = views,
            publishedText = text(v.optJSONObject("publishedTimeText")),
            isLive = v.has("badges") && v.toString().contains("LIVE")
        )
    }

    private fun parseChannel(v: JSONObject?): ChannelSearchResult? {
        if (v == null) return null
        val id = findFirstString(v, "browseId") ?: return null
        val name = text(v.optJSONObject("title")).ifBlank { "Channel" }
        return ChannelSearchResult(
            channelId = id, name = name,
            avatarUrl = bestThumbnail(v.optJSONObject("thumbnail")),
            subscriberCountText = text(v.optJSONObject("subscriberCountText")),
            description = text(v.optJSONObject("descriptionSnippet"))
        )
    }

    private fun walk(value: Any?, visit: (JSONObject) -> Unit) {
        when (value) {
            is JSONObject -> {
                visit(value)
                val keys = value.keys()
                while (keys.hasNext()) walk(value.opt(keys.next()), visit)
            }
            is JSONArray -> for (i in 0 until value.length()) walk(value.opt(i), visit)
        }
    }

    private fun text(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).mapNotNull { runs.optJSONObject(it)?.optString("text") }.joinToString("")
    }

    private fun findFirstString(value: Any?, key: String): String? {
        if (value is JSONObject) {
            value.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let { return it }
            val keys = value.keys()
            while (keys.hasNext()) findFirstString(value.opt(keys.next()), key)?.let { return it }
        } else if (value is JSONArray) {
            for (i in 0 until value.length()) findFirstString(value.opt(i), key)?.let { return it }
        }
        return null
    }

    private fun bestThumbnail(obj: JSONObject?): String {
        val thumbs = obj?.optJSONArray("thumbnails") ?: return ""
        var best = ""
        var width = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val w = t.optInt("width")
            if (w > width) { width = w; best = t.optString("url") }
        }
        return best
    }

    private fun parseDuration(raw: String): Int {
        if (raw.isBlank()) return 0
        val parts = raw.split(":").mapNotNull { it.toIntOrNull() }
        if (parts.size != raw.split(":").size) return 0
        return parts.fold(0) { acc, part -> acc * 60 + part }
    }
}
