/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import dev.zacsweers.metro.Inject
import eu.cusens.chat.api.SensConfiguration
import io.element.android.libraries.core.coroutine.CoroutineDispatchers
import io.element.android.libraries.network.interceptors.UserAgentInterceptor
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.HttpURLConnection
import kotlin.time.Duration.Companion.seconds

/** What the key service knows about the member. */
@Serializable
data class KeyServiceAnswer(
    val optedOut: Boolean,
    val keyId: String? = null,
    val makeDefault: Boolean,
    val isDefault: Boolean,
)

/** The key as the key service hands it out and takes it. Not a data class, so that no log can print the key. */
@Serializable
class StoredKey(
    val keyId: String,
    val recoveryKey: String,
)

sealed class MemberRequestException(message: String) : Exception(message) {
    class Status(val status: Int) : MemberRequestException("The server answered $status")

    /** Without the answer itself, which can hold a key. */
    class UnexpectedAnswer : MemberRequestException("The server's answer has another form")
}

/**
 * Requests to the homeserver and the key service, signed in with the member's own session.
 *
 * They read account data from the server on purpose. The SDK answers from its saved copy,
 * which can miss a key that the member made a minute ago in another app.
 */
class MemberRequests(
    private val session: MemberSession,
    private val keyServiceUrl: HttpUrl,
    private val callFactory: Call.Factory,
    private val dispatchers: CoroutineDispatchers,
) {
    @Inject
    class Factory(
        userAgentInterceptor: UserAgentInterceptor,
        private val dispatchers: CoroutineDispatchers,
    ) {
        /** Not Element's client: with detailed logs on, it writes down whole requests and answers, keys and tokens included. */
        private val okHttpClient by lazy {
            OkHttpClient.Builder()
                .callTimeout(TIMEOUT)
                .addInterceptor(userAgentInterceptor)
                .build()
        }

        fun create(session: MemberSession) = MemberRequests(
            session = session,
            keyServiceUrl = SensConfiguration.KEY_SERVICE_URL.toHttpUrl(),
            callFactory = { okHttpClient.newCall(it) },
            dispatchers = dispatchers,
        )
    }

    // region Key service

    suspend fun state(): KeyServiceAnswer = send("GET", keyServiceUrl.with("state")).decode()

    /** Hands out the stored key. The member gets an e-mail about it. */
    suspend fun openStoredKey(): StoredKey = send("POST", keyServiceUrl.with("open")).decode()

    suspend fun store(key: StoredKey, isDefault: Boolean) {
        val body = buildJsonObject {
            put("keyId", key.keyId)
            put("recoveryKey", key.recoveryKey)
            put("isDefault", isDefault)
        }
        send("PUT", keyServiceUrl, body)
    }

    suspend fun setIsDefault(isDefault: Boolean) {
        send("POST", keyServiceUrl.with("default"), buildJsonObject { put("isDefault", isDefault) })
    }

    // endregion

    // region Homeserver

    suspend fun accountData(type: String): JsonObject {
        return try {
            send("GET", accountDataUrl(type)).decode()
        } catch (exception: MemberRequestException.Status) {
            if (exception.status != HttpURLConnection.HTTP_NOT_FOUND) throw exception
            JsonObject(emptyMap())
        }
    }

    suspend fun setAccountData(type: String, content: JsonObject) {
        send("PUT", accountDataUrl(type), content)
    }

    /** The current key backup as JSON, the form in which the SDK takes it. */
    suspend fun keyBackup(): String = send("GET", homeserverUrl.with("_matrix", "client", "v3", "room_keys", "version"))

    // endregion

    private val homeserverUrl: HttpUrl get() = session.homeserverUrl.toHttpUrl()

    private fun accountDataUrl(type: String): HttpUrl {
        return homeserverUrl.with("_matrix", "client", "v3", "user", session.userId.value, "account_data", type)
    }

    private fun HttpUrl.with(vararg segments: String): HttpUrl {
        return newBuilder()
            .apply { segments.forEach { addPathSegment(it) } }
            .build()
    }

    private suspend fun send(method: String, url: HttpUrl, body: JsonObject? = null): String {
        val request = Request.Builder()
            .url(url)
            .method(method, body?.toString()?.toRequestBody(JSON_TYPE) ?: EMPTY_BODY.takeIf { method != "GET" })
            .build()

        val firstAnswer = answerTo(request)
        val answer = if (firstAnswer.status == HttpURLConnection.HTTP_UNAUTHORIZED) {
            session.renewAccessToken()
            answerTo(request)
        } else {
            firstAnswer
        }
        if (answer.status !in 200..299) throw MemberRequestException.Status(answer.status)
        return answer.body
    }

    private suspend fun answerTo(request: Request): Answer {
        val signedIn = request.newBuilder()
            .header("Authorization", "Bearer ${session.accessToken()}")
            .build()
        return runInterruptible(dispatchers.io) {
            callFactory.newCall(signedIn).execute().use { Answer(status = it.code, body = it.body.string()) }
        }
    }

    private class Answer(val status: Int, val body: String)

    private inline fun <reified T> String.decode(): T = try {
        json.decodeFromString<T>(this)
    } catch (_: SerializationException) {
        throw MemberRequestException.UnexpectedAnswer()
    }

    private companion object {
        val TIMEOUT = 10.seconds
        val JSON_TYPE = "application/json".toMediaType()
        val EMPTY_BODY = ByteArray(0).toRequestBody()
        val json = Json { ignoreUnknownKeys = true }
    }
}
