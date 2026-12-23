/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/** Stands in for the homeserver and the key service. Only knows account data, one backup and one key. */
class StandInServer : Interceptor {
    val accountData = mutableMapOf<String, JsonObject>()
    var storedKey: StoredKey? = null
    var isMain = false
    var makeDefault = false
    var optedOut = false

    /** How many requests are still answered as if the token had run out. */
    var refusals = 0

    /** Requests that fail, as "METHOD path". */
    var failures = setOf<String>()

    val log = mutableListOf<String>()

    val httpClient = OkHttpClient.Builder().addInterceptor(this).build()

    val mainKeyId: String? get() = accountData["m.secret_storage.default_key"]?.string("key")

    val keyIds: Set<String> get() = VaultSecret.entries.flatMapTo(mutableSetOf()) { encrypted(it).keys }

    fun addKey(keyId: String, asMain: Boolean, name: String? = null) {
        VaultSecret.entries.forEach { secret ->
            accountData[secret.type] = JsonObject(mapOf("encrypted" to JsonObject(encrypted(secret) + (keyId to VaultFixture.sealedJson(secret)))))
        }
        accountData["m.secret_storage.key.$keyId"] = buildJsonObject {
            put("algorithm", "m.secret_storage.v1.aes-hmac-sha2")
            put("iv", "iv")
            put("mac", "mac")
            if (name != null) put("name", name)
        }
        if (asMain) accountData["m.secret_storage.default_key"] = buildJsonObject { put("key", keyId) }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val (status, content) = answer(request)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("")
            .body(content?.toString().orEmpty().toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun answer(request: Request): Pair<Int, JsonElement?> {
        val path = "/" + request.url.pathSegments.joinToString("/")
        val call = "${request.method} $path"
        log += call
        if (request.header("Authorization") != "Bearer token") return 401 to null
        if (refusals > 0) {
            refusals--
            return 401 to null
        }
        if (call in failures) return 502 to null

        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8().ifEmpty { null }?.let { Json.parseToJsonElement(it).jsonObject }
        return when (call) {
            "GET /sens-key/state" -> 200 to buildJsonObject {
                put("optedOut", optedOut)
                put("keyId", storedKey?.keyId)
                put("makeDefault", makeDefault)
                put("isDefault", isMain)
            }
            "POST /sens-key/open" -> storedKey?.let {
                200 to buildJsonObject {
                    put("keyId", it.keyId)
                    put("recoveryKey", it.recoveryKey)
                }
            } ?: 404 to null
            "PUT /sens-key" -> {
                storedKey = StoredKey(body!!.string("keyId")!!, body.string("recoveryKey")!!)
                isMain = body.getValue("isDefault").jsonPrimitive.boolean
                204 to null
            }
            "POST /sens-key/default" -> {
                isMain = body!!.getValue("isDefault").jsonPrimitive.boolean
                204 to null
            }
            "GET /_matrix/client/v3/room_keys/version" -> 200 to buildJsonObject {
                put("algorithm", "m.megolm_backup.v1.curve25519-aes-sha2")
                put("version", "1")
            }
            else -> {
                val prefix = "/_matrix/client/v3/user/$USER_ID/account_data/"
                if (!path.startsWith(prefix)) return 400 to null
                val type = path.removePrefix(prefix)
                if (body != null) accountData[type] = body
                accountData[type]?.let { 200 to it } ?: 404 to null
            }
        }
    }

    private fun encrypted(secret: VaultSecret): JsonObject {
        return accountData[secret.type]?.get("encrypted")?.jsonObject ?: JsonObject(emptyMap())
    }

    companion object {
        const val USER_ID = "@ana:example.com"
    }
}

fun disabled(isDisabled: Boolean) = JsonObject(mapOf("disabled" to JsonPrimitive(isDisabled)))
