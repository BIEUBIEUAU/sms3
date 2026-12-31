package com.example

import com.example.data.local.ApiKeyEntry
import com.example.data.remote.ApiKeyHealthUpdate
import com.example.data.remote.GroqApiService
import com.example.data.remote.GroqChatChoice
import com.example.data.remote.GroqChatMessage
import com.example.data.remote.GroqChatRequest
import com.example.data.remote.GroqChatResponse
import com.example.data.remote.GroqRepository
import com.example.data.remote.GroqResult
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MultiApiFailoverTest {

    @Test
    fun rotatesToNextApiKeyWhenFirstHits429AndSecondHits401() = runTest {
        val fakeApi = object : GroqApiService {
            override suspend fun createChatCompletion(
                authorization: String,
                request: GroqChatRequest
            ): Response<GroqChatResponse> {
                return when (authorization) {
                    "Bearer gsk_key_1" -> Response.error(
                        429,
                        """{"error":{"message":"Rate limit reached"}}""".toResponseBody("application/json".toMediaType())
                    )
                    "Bearer gsk_key_2" -> Response.error(
                        401,
                        """{"error":{"message":"Invalid API Key"}}""".toResponseBody("application/json".toMediaType())
                    )
                    "Bearer gsk_key_3" -> Response.success(
                        GroqChatResponse(
                            id = "ok",
                            model = request.model,
                            choices = listOf(
                                GroqChatChoice(
                                    index = 0,
                                    message = GroqChatMessage("assistant", "Xin chao tu key 3.")
                                )
                            )
                        )
                    )
                    else -> Response.error(500, "".toResponseBody(null))
                }
            }
        }

        val repo = GroqRepository(fakeApi)
        val healthUpdates = mutableListOf<ApiKeyHealthUpdate>()
        val keys = listOf(
            ApiKeyEntry("1", "Key 1", "gsk_key_1"),
            ApiKeyEntry("2", "Key 2", "gsk_key_2"),
            ApiKeyEntry("3", "Key 3", "gsk_key_3")
        )

        val result = repo.generateConciseSmsReplyWithPool(
            apiKeys = keys,
            model = "llama-3.3-70b-versatile",
            question = "Chào bạn",
            maxChars = 160,
            stripAccents = true,
            allowFallbackModel = false,
            onKeyHealthUpdate = { healthUpdates.add(it) }
        )

        assertTrue(result is GroqResult.Success)
        val ok = result as GroqResult.Success
        assertEquals("3", ok.usedKeyId)
        assertEquals("Key 3", ok.usedKeyLabel)
        assertTrue(ok.didFailoverKey)
        assertEquals("Xin chao tu key 3.", ok.reply)
        assertEquals(3, healthUpdates.size)
        assertTrue(healthUpdates[0].exhaustedUntilMs > System.currentTimeMillis())
        assertTrue(healthUpdates[1].exhaustedUntilMs > System.currentTimeMillis())
        assertEquals(0L, healthUpdates[2].exhaustedUntilMs)
    }

    @Test
    fun skipsDisabledKeyAndCoolingDownKeyFirst() = runTest {
        val seenAuths = mutableListOf<String>()
        val fakeApi = object : GroqApiService {
            override suspend fun createChatCompletion(
                authorization: String,
                request: GroqChatRequest
            ): Response<GroqChatResponse> {
                seenAuths.add(authorization)
                return Response.success(
                    GroqChatResponse(
                        choices = listOf(
                            GroqChatChoice(message = GroqChatMessage("assistant", "OK"))
                        )
                    )
                )
            }
        }

        val repo = GroqRepository(fakeApi)
        val keys = listOf(
            ApiKeyEntry("1", "Disabled", "gsk_disabled", enabled = false),
            ApiKeyEntry("2", "Cooling", "gsk_cooling", exhaustedUntilMs = System.currentTimeMillis() + 60_000L),
            ApiKeyEntry("3", "Healthy", "gsk_healthy")
        )

        val result = repo.generateConciseSmsReplyWithPool(
            apiKeys = keys,
            model = "llama-3.3-70b-versatile",
            question = "Test",
            maxChars = 160
        )

        assertTrue(result is GroqResult.Success)
        assertEquals(listOf("Bearer gsk_healthy"), seenAuths)
    }
}
