/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import java.security.GeneralSecurityException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64

/** The secrets a member's vault holds, by their account data type. */
enum class VaultSecret(val type: String) {
    MasterKey("m.cross_signing.master"),
    SelfSigningKey("m.cross_signing.self_signing"),
    UserSigningKey("m.cross_signing.user_signing"),
    BackupKey("m.megolm_backup.v1"),
}

/** A secret as it is kept in the vault, encrypted with a recovery key. */
data class SealedSecret(
    val iv: String,
    val ciphertext: String,
    val mac: String,
)

sealed class VaultKeyException(message: String) : Exception(message) {
    class NotARecoveryKey : VaultKeyException("This isn't a recovery key")
    class WrongKey(secret: VaultSecret) : VaultKeyException("The key doesn't open ${secret.type}")
    class DamagedSecret(secret: VaultSecret) : VaultKeyException("${secret.type} is damaged")
}

/**
 * A recovery key that opens secrets the way the Matrix specification describes (`m.secret_storage.v1.aes-hmac-sha2`).
 *
 * The SDK only opens the vault with the member's main key. The one SENS keeps can be a second key.
 */
class VaultKey(recoveryKey: String) {
    private val key: ByteArray = decode(recoveryKey)

    fun open(sealed: SealedSecret, secret: VaultSecret): String {
        val iv = sealed.iv.fromBase64()?.takeIf { it.size == IV_SIZE } ?: throw VaultKeyException.DamagedSecret(secret)
        val ciphertext = sealed.ciphertext.fromBase64() ?: throw VaultKeyException.DamagedSecret(secret)
        val mac = sealed.mac.fromBase64() ?: throw VaultKeyException.DamagedSecret(secret)

        val (encryptionKey, macKey) = deriveKeys(secret)
        if (!MessageDigest.isEqual(hmac(macKey, ciphertext), mac)) throw VaultKeyException.WrongKey(secret)
        return try {
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encryptionKey, "AES"), IvParameterSpec(iv))
            cipher.doFinal(ciphertext).decodeToString(throwOnInvalidSequence = true)
        } catch (_: GeneralSecurityException) {
            throw VaultKeyException.DamagedSecret(secret)
        } catch (_: CharacterCodingException) {
            throw VaultKeyException.DamagedSecret(secret)
        }
    }

    /** HKDF with SHA-256 and an empty salt: 32 bytes to encrypt with, then 32 bytes to authenticate with. */
    private fun deriveKeys(secret: VaultSecret): Pair<ByteArray, ByteArray> {
        val info = secret.type.encodeToByteArray()
        val pseudorandomKey = hmac(ByteArray(KEY_SIZE), key)
        val encryptionKey = hmac(pseudorandomKey, info + 1)
        val macKey = hmac(pseudorandomKey, encryptionKey + info + 2)
        return encryptionKey to macKey
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        return Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }
    }

    private companion object {
        const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
        const val KEY_SIZE = 32
        const val IV_SIZE = 16
        val PREFIX = listOf(0x8B.toByte(), 0x01.toByte())

        /** Two bytes of prefix, the key itself and a byte that makes all of them add up to zero. */
        fun decode(recoveryKey: String): ByteArray {
            val bytes = ByteArray(PREFIX.size + KEY_SIZE + 1)
            for (character in recoveryKey) {
                if (character.isWhitespace()) continue
                var carry = ALPHABET.indexOf(character)
                if (carry == -1) throw VaultKeyException.NotARecoveryKey()
                for (index in bytes.indices.reversed()) {
                    carry += (bytes[index].toInt() and 0xFF) * ALPHABET.length
                    bytes[index] = carry.toByte()
                    carry = carry shr 8
                }
                if (carry != 0) throw VaultKeyException.NotARecoveryKey()
            }
            val parity = bytes.fold(0) { parity, byte -> parity xor byte.toInt() }
            if (bytes.take(PREFIX.size) != PREFIX || parity != 0) throw VaultKeyException.NotARecoveryKey()
            return bytes.copyOfRange(PREFIX.size, PREFIX.size + KEY_SIZE)
        }

        /** Matrix leaves out the padding at the end of base64, some clients write it. */
        fun String.fromBase64(): ByteArray? = try {
            Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(this)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
