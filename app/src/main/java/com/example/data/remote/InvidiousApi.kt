package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class InvidiousThumbnailDto(
    val quality: String? = null,
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousAuthorThumbnailDto(
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousVideoItemDto(
    val type: String? = null,
    val title: String? = null,
    val videoId: String? = null,
    val author: String? = null,
    val authorId: String? = null,
    val authorUrl: String? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val videoThumbnails: List<InvidiousThumbnailDto>? = null,
    val description: String? = null,
    val viewCount: Long? = null,
    val publishedText: String? = null,
    val lengthSeconds: Int? = null,
    val liveNow: Boolean? = null,
    val isShort: Boolean? = null,
    val subCount: Long? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousFormatStreamDto(
    val url: String? = null,
    val itag: String? = null,
    val type: String? = null,
    val quality: String? = null,
    val qualityLabel: String? = null,
    val container: String? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousAdaptiveFormatDto(
    val url: String? = null,
    val itag: String? = null,
    val type: String? = null,
    val qualityLabel: String? = null,
    val bitrate: String? = null,
    val container: String? = null,
    val audioQuality: String? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousVideoDetailDto(
    val title: String? = null,
    val videoId: String? = null,
    val videoThumbnails: List<InvidiousThumbnailDto>? = null,
    val description: String? = null,
    val viewCount: Long? = null,
    val likeCount: Long? = null,
    val author: String? = null,
    val authorId: String? = null,
    val authorThumbnails: List<InvidiousAuthorThumbnailDto>? = null,
    val subCountText: String? = null,
    val publishedText: String? = null,
    val lengthSeconds: Int? = null,
    val liveNow: Boolean? = null,
    val hlsUrl: String? = null,
    val dashUrl: String? = null,
    val formatStreams: List<InvidiousFormatStreamDto>? = null,
    val adaptiveFormats: List<InvidiousAdaptiveFormatDto>? = null,
    val recommendedVideos: List<InvidiousVideoItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class InvidiousChannelVideosDto(
    val videos: List<InvidiousVideoItemDto>? = null
)

interface InvidiousApi {
    @GET("api/v1/trending")
    suspend fun getTrending(
        @Query("type") type: String = "default",
        @Query("region") region: String = "US"
    ): List<InvidiousVideoItemDto>

    @GET("api/v1/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("type") type: String = "all",
        @Query("page") page: Int = 1
    ): List<InvidiousVideoItemDto>

    @GET("api/v1/videos/{videoId}")
    suspend fun getVideoDetail(
        @Path("videoId") videoId: String
    ): InvidiousVideoDetailDto

    @GET("api/v1/channels/{ucid}/videos")
    suspend fun getChannelVideos(
        @Path("ucid") channelId: String
    ): InvidiousChannelVideosDto
}
