/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.encryption.RecoveryState
import io.element.android.libraries.matrix.api.verification.SessionVerifiedStatus
import kotlinx.coroutines.flow.MutableStateFlow

/** Does what the SDK does with the account on [server]. */
class FakeMemberSession(
    private val server: StandInServer,
) : MemberSession {
    override val userId = UserId(StandInServer.USER_ID)
    override val homeserverUrl = "https://matrix.example/"
    override val verifiedStatus = MutableStateFlow<SessionVerifiedStatus>(SessionVerifiedStatus.NotVerified)
    override val recoveryState = MutableStateFlow(RecoveryState.ENABLED)

    val importedSecrets = mutableListOf<String>()
    val typedKeys = mutableListOf<String>()
    var recoverError: Exception? = null
    var renewals = 0
        private set
    var addedKeys = 0
        private set

    override suspend fun waitUntilReady() = Unit

    override suspend fun accessToken() = "token"

    override suspend fun renewAccessToken() {
        renewals++
    }

    override suspend fun importSecrets(bundle: String, backupInfo: String) {
        importedSecrets += bundle
        verifiedStatus.value = SessionVerifiedStatus.Verified
    }

    override suspend fun recover(recoveryKey: String) {
        typedKeys += recoveryKey
        recoverError?.let { throw it }
        verifiedStatus.value = SessionVerifiedStatus.Verified
    }

    /** Seals the secrets with the new key and makes it the main one. */
    override suspend fun addRecoveryKey(): String {
        addedKeys++
        server.addKey("NEW", asMain = true)
        return VaultFixture.RECOVERY_KEY
    }
}
