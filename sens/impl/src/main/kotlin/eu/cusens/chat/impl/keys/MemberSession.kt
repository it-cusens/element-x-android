/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.encryption.RecoveryState
import io.element.android.libraries.matrix.api.verification.SessionVerifiedStatus
import kotlinx.coroutines.flow.StateFlow

/** What our own code needs from the member's session. Element's types hide parts of it. */
interface MemberSession {
    val userId: UserId
    val homeserverUrl: String
    val verifiedStatus: StateFlow<SessionVerifiedStatus>
    val recoveryState: StateFlow<RecoveryState>

    /** Waits until the SDK has set up the encryption on its own, as far as it can. */
    suspend fun waitUntilReady()

    /** Lives for minutes. Never log it. */
    suspend fun accessToken(): String

    suspend fun renewAccessToken()

    /** Confirms this phone with the member's secrets. Never creates or resets an identity. */
    suspend fun importSecrets(bundle: String, backupInfo: String)

    /** Confirms this phone as if the member had typed the key. */
    suspend fun recover(recoveryKey: String)

    /** Makes a new recovery key the main one, beside those that already exist, and returns it. Never log it. */
    suspend fun addRecoveryKey(): String

    fun interface Factory {
        /** Returns `null` for a client that isn't the SDK's, as in tests. */
        fun create(client: MatrixClient): MemberSession?
    }
}
