/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import io.element.android.libraries.core.coroutine.CoroutineDispatchers
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.impl.RustMatrixClient
import kotlinx.coroutines.withContext
import org.matrix.rustcomponents.sdk.EnableRecoveryProgress
import org.matrix.rustcomponents.sdk.EnableRecoveryProgressListener
import org.matrix.rustcomponents.sdk.SecretStorageKey
import org.matrix.rustcomponents.sdk.SecretsBundleWithUserId

@ContributesBinding(AppScope::class)
class SensMemberSessionFactory(
    private val dispatchers: CoroutineDispatchers,
) : MemberSession.Factory {
    override fun create(client: MatrixClient): MemberSession? {
        return (client as? RustMatrixClient)?.let { RustMemberSession(it, dispatchers) }
    }
}

private class RustMemberSession(
    private val client: RustMatrixClient,
    private val dispatchers: CoroutineDispatchers,
) : MemberSession {
    override val userId = client.sessionId
    override val homeserverUrl = client.homeserverUrl
    override val verifiedStatus = client.sessionVerificationService.sessionVerifiedStatus
    override val recoveryState = client.encryptionService.recoveryStateStateFlow

    override suspend fun waitUntilReady() = withContext(dispatchers.io) {
        client.innerClient.encryption().use { it.waitForE2eeInitializationTasks() }
    }

    override suspend fun accessToken(): String = withContext(dispatchers.io) {
        client.innerClient.session().accessToken
    }

    /** Any request does it, because the SDK renews a token when the server refuses it. */
    override suspend fun renewAccessToken() {
        client.encryptionService.doesBackupExistOnServer().onFailure { throw it }
    }

    override suspend fun importSecrets(bundle: String, backupInfo: String) = withContext(dispatchers.io) {
        SecretsBundleWithUserId.fromStr(userId = userId.value, bundle = bundle, backupInfo = backupInfo).use { secrets ->
            client.innerClient.encryption().use { it.importSecretsBundle(secrets) }
        }
    }

    override suspend fun recover(recoveryKey: String) = client.encryptionService.recover(recoveryKey).getOrThrow()

    /** Not through Element's service, which would show this key on its own screen for a new recovery key. */
    override suspend fun addRecoveryKey(): String = withContext(dispatchers.io) {
        SecretStorageKey().use { key ->
            client.innerClient.encryption().use { encryption ->
                encryption.enableRecovery(
                    waitForBackupsToUpload = false,
                    key = key,
                    progressListener = object : EnableRecoveryProgressListener {
                        override fun onUpdate(status: EnableRecoveryProgress) = Unit
                    },
                )
            }
            key.toBase58()
        }
    }
}
