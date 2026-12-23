/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultKeyTest {
    private val key = VaultKey(VaultFixture.RECOVERY_KEY)

    @Test
    fun `opens every secret that Element Web's add-on sealed`() {
        VaultSecret.entries.forEach { secret ->
            assertThat(key.open(VaultFixture.sealed.getValue(secret), secret)).isEqualTo(VaultFixture.secrets.getValue(secret))
        }
    }

    @Test
    fun `base64 without padding means the same`() {
        val sealed = VaultFixture.sealed.getValue(VaultSecret.MasterKey)
        val unpadded = SealedSecret(iv = sealed.iv.trimEnd('='), ciphertext = sealed.ciphertext.trimEnd('='), mac = sealed.mac.trimEnd('='))
        assertThat(key.open(unpadded, VaultSecret.MasterKey)).isEqualTo(VaultFixture.secrets.getValue(VaultSecret.MasterKey))
    }

    @Test
    fun `a secret from another place in the vault doesn't open`() {
        assertThrows(VaultKeyException.WrongKey::class.java) {
            key.open(VaultFixture.sealed.getValue(VaultSecret.MasterKey), VaultSecret.SelfSigningKey)
        }
    }

    @Test
    fun `a damaged secret doesn't open`() {
        val sealed = VaultFixture.sealed.getValue(VaultSecret.MasterKey)
        assertThrows(VaultKeyException.DamagedSecret::class.java) { key.open(sealed.copy(iv = "AAAA"), VaultSecret.MasterKey) }
        assertThrows(VaultKeyException.DamagedSecret::class.java) { key.open(sealed.copy(ciphertext = "not base64!"), VaultSecret.MasterKey) }
    }

    @Test
    fun `anything that isn't a recovery key is refused`() {
        listOf(
            "",
            // One wrong character.
            "EsT6 pH3V 8ETE vZRR m5se ud18 jUMM YFe1 a2tU mKNH 26cP divc",
            // Cut off.
            "EsT6 pH3V 8ETE vZRR m5se ud18 jUMM YFe1 a2tU mKNH 26cP",
            // Too long.
            "EsT6 pH3V 8ETE vZRR m5se ud18 jUMM YFe1 a2tU mKNH 26cP divb divb divb",
            // Characters that recovery keys leave out.
            "O0Il",
        ).forEach { text ->
            assertThrows(VaultKeyException.NotARecoveryKey::class.java) { VaultKey(text) }
        }
    }
}
