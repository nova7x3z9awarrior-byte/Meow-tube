package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class SponsorSegmentDto(
    val segment: List<Double>? = null,
    val UUID: String? = null,
    val category: String? = null,
    val actionType: String? = null
)

@JsonClass(generateAdapter = true)
data class DeArrowTitleDto(
    val title: String? = null,
    val original: Boolean? = null,
    val votes: Int? = null,
    val locked: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class DeArrowResponseDto(
    val titles: List<DeArrowTitleDto>? = null
)

@JsonClass(generateAdapter = true)
data class ReturnDislikeDto(
    val id: String? = null,
    val likes: Long? = null,
    val dislikes: Long? = null,
    val rating: Double? = null,
    val viewCount: Long? = null
)

interface SponsorBlockApi {
    @GET("api/skipSegments")
    suspend fun getSkipSegments(
        @Query("videoID") videoId: String,
        @Query("categories") categoriesJson: String
    ): List<SponsorSegmentDto>

    @GET("api/branding")
    suspend fun getDeArrowBranding(
        @Query("videoID") videoId: String
    ): DeArrowResponseDto
}

interface ReturnDislikeApi {
    @GET("votes")
    suspend fun getVotes(
        @Query("videoId") videoId: String
    ): ReturnDislikeDto
}
