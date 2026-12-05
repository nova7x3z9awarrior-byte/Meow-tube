package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.DeArrowGold
import com.example.ui.theme.InteractionBlue
import com.example.ui.theme.IntroCyan
import com.example.ui.theme.OutroViolet
import com.example.ui.theme.SelfPromoAmber
import com.example.ui.theme.SponsorEmerald
import kotlinx.serialization.Serializable

enum class AppTab(val label: String) {
    HOME("Home"),
    SUBSCRIPTIONS("Subscriptions"),
    HISTORY("History"),
    LIBRARY("Saved"),
    SETTINGS("You")
}

enum class FeedCategory(val label: String, val invidiousType: String) {
    TRENDING("Trending", "default"),
    TECH("Science & Tech", "Gaming"), // mapped cleanly below via query/trending
    MUSIC("Music", "Music"),
    GAMING("Gaming", "Gaming"),
    MOVIES("Films", "Movies")
}

@Serializable
data class VideoItem(
    val videoId: String,
    val title: String,
    val originalTitle: String = title,
    val isDeArrowTitle: Boolean = false,
    val channelName: String,
    val channelId: String,
    val channelAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Int = 0,
    val viewCount: Long = 0L,
    val publishedText: String = "",
    val isLive: Boolean = false,
    val isShort: Boolean = false,
    val directStreamUrl: String? = null
)

data class StreamOption(
    val label: String,
    val url: String,
    val mimeType: String,
    val isAudioOnly: Boolean = false,
    val isHls: Boolean = false
)

data class VideoDetail(
    val video: VideoItem,
    val description: String = "",
    val likeCount: Long = 0L,
    val dislikeCount: Long? = null,
    val subscriberCountText: String = "",
    val hlsUrl: String? = null,
    val streamOptions: List<StreamOption> = emptyList(),
    val relatedVideos: List<VideoItem> = emptyList(),
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val deArrowTitle: String? = null
)

enum class SponsorCategory(
    val apiKey: String,
    val displayName: String,
    val color: Color
) {
    SPONSOR("sponsor", "Sponsor", SponsorEmerald),
    INTRO("intro", "Intro / Intermission", IntroCyan),
    OUTRO("outro", "Outro / Credits", OutroViolet),
    SELF_PROMO("selfpromo", "Self-Promotion", SelfPromoAmber),
    INTERACTION("interaction", "Subscribe Reminder", InteractionBlue),
    PREVIEW("preview", "Preview / Recap", DeArrowGold);

    companion object {
        fun fromApiKey(key: String): SponsorCategory? =
            entries.firstOrNull { it.apiKey.equals(key, ignoreCase = true) }
    }
}

data class SponsorSegment(
    val uuid: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val category: SponsorCategory
) {
    val startMs: Long get() = (startSeconds * 1000.0).toLong()
    val endMs: Long get() = (endSeconds * 1000.0).toLong()
}

data class ChannelSearchResult(
    val channelId: String,
    val name: String,
    val avatarUrl: String,
    val subscriberCountText: String,
    val description: String
)

enum class InstanceType {
    INVIDIOUS,
    PIPED
}

data class BackendInstance(
    val name: String,
    val baseUrl: String,
    val type: InstanceType
)

val CURATED_INSTANCES = listOf(
    BackendInstance("Invidious (Nadeko)", "https://inv.nadeko.net/", InstanceType.INVIDIOUS),
    BackendInstance("Invidious (Yewtu)", "https://yewtu.be/", InstanceType.INVIDIOUS),
    BackendInstance("Invidious (NerdVPN)", "https://invidious.nerdvpn.de/", InstanceType.INVIDIOUS),
    BackendInstance("Piped (Kavin)", "https://pipedapi.kavin.rocks/", InstanceType.PIPED),
    BackendInstance("Piped (AdminForge)", "https://pipedapi.adminforge.de/", InstanceType.PIPED)
)
