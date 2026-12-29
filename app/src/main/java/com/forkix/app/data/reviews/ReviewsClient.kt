package com.forkix.app.data.reviews

import com.forkix.app.data.model.ForkixLinks
import com.forkix.app.data.network.HttpClientProvider
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

object ReviewsClient {
    const val BASE_URL = ForkixLinks.REVIEWS_API_BASE

    @Serializable
    data class Review(
        val id: String = "",
        val appId: String = "",
        val stars: Int = 0,
        val comment: String = "",
        val createdAt: Long = 0L,
    )

    @Serializable
    data class ReviewsResponse(
        val appId: String = "",
        val average: Double = 0.0,
        val count: Int = 0,
        val reviews: List<Review> = emptyList(),
    )

    @Serializable
    data class RatingSummary(
        val appId: String = "",
        val average: Double = 0.0,
        val count: Int = 0,
    )

    @Serializable
    data class RatingsResponse(
        val ratings: List<RatingSummary> = emptyList(),
    )

    @Serializable
    data class SubmitBody(
        val appId: String,
        val stars: Int,
        val comment: String,
        val deviceId: String,
    )

    suspend fun fetchReviews(appId: String): ReviewsResponse? = runCatching {
        val response = HttpClientProvider.client.get("$BASE_URL/reviews/${encode(appId)}") {
            header("Accept", "application/json")
        }
        if (!response.status.isSuccess()) return@runCatching null
        HttpClientProvider.json.decodeFromString<ReviewsResponse>(response.bodyAsText())
    }.getOrNull()

    suspend fun fetchRatings(appIds: List<String>): Map<String, RatingSummary> {
        if (appIds.isEmpty()) return emptyMap()
        return runCatching {
            val ids = appIds.distinct().take(80).joinToString(",") { encode(it) }
            val response = HttpClientProvider.client.get("$BASE_URL/ratings?ids=$ids") {
                header("Accept", "application/json")
            }
            if (!response.status.isSuccess()) return@runCatching emptyMap()
            HttpClientProvider.json.decodeFromString<RatingsResponse>(response.bodyAsText())
                .ratings.associateBy { it.appId }
        }.getOrDefault(emptyMap())
    }

    suspend fun submit(appId: String, stars: Int, comment: String, deviceId: String): Boolean = runCatching {
        val body = HttpClientProvider.json.encodeToString(
            SubmitBody(appId = appId, stars = stars, comment = comment, deviceId = deviceId),
        )
        val response = HttpClientProvider.client.post("$BASE_URL/reviews") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        response.status.isSuccess()
    }.getOrDefault(false)

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}
