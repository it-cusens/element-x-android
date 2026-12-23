/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The member's secrets as they are on the server, encrypted once for each recovery key. */
class Vault(
    val encrypted: Map<VaultSecret, JsonObject>,
) {
    val keyIds: Set<String> get() = encrypted.values.flatMapTo(mutableSetOf()) { it.keys }

    fun isComplete(keyId: String): Boolean = VaultSecret.entries.all { sealed(it, keyId) != null }

    fun open(secret: VaultSecret, key: VaultKey, keyId: String): String {
        return key.open(sealed(secret, keyId) ?: throw VaultKeyException.DamagedSecret(secret), secret)
    }

    private fun sealed(secret: VaultSecret, keyId: String): SealedSecret? {
        val content = encrypted[secret]?.get(keyId) as? JsonObject ?: return null
        return SealedSecret(
            iv = content.string("iv") ?: return null,
            ciphertext = content.string("ciphertext") ?: return null,
            mac = content.string("mac") ?: return null,
        )
    }
}

internal fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
