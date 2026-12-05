package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class PipedStreamItemDto(
    val url: String? = null,
    val type: String? = null,
    val title: String? = null,
    val thumbnail: String? = null,
    val uploaderName: String? = null,
    val uploaderUrl: String? = null,
    val uploaderAvatar: String? = null,
    val uploadedDate: String? = null,
    val duration: Int? = null,
    val views: Long? = null,
    val isShort: Boolean? = null,
    val name: String? = null,
    val subscribers: Long? = null,
    val description: String? = null
)

@JsonClass(generateAdapter = true)
data class PipedSearchResponseDto(
    val items: List<PipedStreamItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class PipedMediaStreamDto(
    val url: String? = null,
    val format: String? = null,
    val quality: String? = null,
    val mimeType: String? = null,
    val videoOnly: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class PipedStreamDetailDto(
    val title: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val uploader: String? = null,
    val uploaderUrl: String? = null,
    val uploaderAvatar: String? = null,
    val uploaderSubscriberCount: Long? = null,
    val uploadDate: String? = null,
    val duration: Int? = null,
    val views: Long? = null,
    val likes: Long? = null,
    val dislikes: Long? = null,
    val hls: String? = null,
    val dash: String? = null,
    val videoStreams: List<PipedMediaStreamDto>? = null,
    val audioStreams: List<PipedMediaStreamDto>? = null,
    val relatedStreams: List<PipedStreamItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class PipedChannelDto(
    val id: String? = null,
    val name: String? = null,
    val avatarUrl: String? = null,
    val subscriberCount: Long? = null,
    val relatedStreams: List<PipedStreamItemDto>? = null
)

interface PipedApi {
    @GET("trending")
    suspend fun getTrending(
        @Query("region") region: String = "US"
    ): List<PipedStreamItemDto>

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("filter") filter: String = "all"
    ): PipedSearchResponseDto

    @GET("streams/{videoId}")
    suspend fun getStreamDetail(
        @Path("videoId") videoId: String
    ): PipedStreamDetailDto

    @GET("channel/{channelId}")
    suspend fun getChannel(
        @Path("channelId") channelId: String
    ): PipedChannelDto
}
