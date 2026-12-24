/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Made-up secrets, sealed by Element Web's add-on, so both sides are known to understand each other. */
object VaultFixture {
    const val RECOVERY_KEY = "EsT6 pH3V 8ETE vZRR m5se ud18 jUMM YFe1 a2tU mKNH 26cP divb"

    val secrets = mapOf(
        VaultSecret.MasterKey to "YsZqel3XDDFGYYBjw0TlMebUtZ43mAhEPOlis6vWPFo",
        VaultSecret.SelfSigningKey to "BDpxh3TFcr2KJa2+sb/NXAJWrhHOz5+cP5JdDlK+r4k",
        VaultSecret.UserSigningKey to "C/6TXnDDIcfKOvx1zg0MovmLVCLgCLsxwAxtfx8cCtY",
        VaultSecret.BackupKey to "ewke0d1wALkk0hfLKGpq79+6hRL+ljjRZMaFNuAuYwM",
    )

    val sealed = mapOf(
        VaultSecret.MasterKey to SealedSecret(
            iv = "+L3g35P/AlZwaRTs8W7qHA==",
            ciphertext = "FZlslKVodeTaZGM3T/eeRXbaqpl2/ZL11TB7qaWYHI/LRsgiDtRAZhAWUQ==",
            mac = "0ceArVYCjfkD133SL/BC05+hX06VPwbRjIQKD31CfQk=",
        ),
        VaultSecret.SelfSigningKey to SealedSecret(
            iv = "s/r5nN2vpBUQsr3dSJIBeA==",
            ciphertext = "Q2nD8X2iaQ+8PKkFN2WJ/UyI8kmLWtawdumYNc/5JctqzvYFAjhjFQm4eA==",
            mac = "WKcqQJ3W9Cu1tRIs/nTxcMWd6cwq5m879X73yyKJV2E=",
        ),
        VaultSecret.UserSigningKey to SealedSecret(
            iv = "bUGHQQW++d9D983csxcbKQ==",
            ciphertext = "SnfewEsx/Ue8SXLxMC5sB3aRg6+ZKgZF6QKuwwFUsL+ZRJaDBV3faJWMnw==",
            mac = "mYLr5w8wS/1AVFNDxBClWw1XEhXPV40vdtIaDwji/O8=",
        ),
        VaultSecret.BackupKey to SealedSecret(
            iv = "2tU3HCdOFhMzYHsw4TfA/Q==",
            ciphertext = "WBjeW6tog7ZnJmLOMafJocWsmmMieW5uKeNJZMKxCkSIv/y2sLGaAEQRXg==",
            mac = "M3/37wQYE5UJmk2EknzIwfsH7L/LAvuXndDKHwElEIM=",
        ),
    )

    fun sealedJson(secret: VaultSecret) = sealed.getValue(secret).run {
        JsonObject(mapOf("iv" to JsonPrimitive(iv), "ciphertext" to JsonPrimitive(ciphertext), "mac" to JsonPrimitive(mac)))
    }
}
