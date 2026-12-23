/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import dev.zacsweers.metro.Inject
import io.element.android.libraries.core.extensions.runCatchingExceptions
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.encryption.RecoveryState
import io.element.android.libraries.matrix.api.verification.SessionVerifiedStatus
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import timber.log.Timber
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Lets SENS keep the member's recovery key: a new phone confirms itself with it,
 * and a confirmed phone stores one when it is missing.
 *
 * The same rules as Element Web's add-on (`sens-keys.js`) and the iPhone app, because all of them work on one vault.
 * Anything unexpected leaves Element's own screens in place.
 */
class RecoveryKeeper(
    private val session: MemberSession,
    private val requests: MemberRequests,
    private val interruptedMainKeys: InterruptedMainKeyStore,
) {
    @Inject
    class Factory(
        private val sessionFactory: MemberSession.Factory,
        private val requestsFactory: MemberRequests.Factory,
        private val interruptedMainKeys: InterruptedMainKeyStore,
    ) {
        fun create(client: MatrixClient): RecoveryKeeper? {
            val session = sessionFactory.create(client) ?: return null
            return RecoveryKeeper(session, requestsFactory.create(session), interruptedMainKeys)
        }
    }

    // region A new phone

    /** Confirms a phone that has just signed in, before its first sync. Returns `false` when the member has to do it. */
    suspend fun confirm(): Boolean {
        return runCatchingExceptions { confirmWithStoredKey() }
            .onFailure { Timber.tag(TAG).e(it, "Couldn't confirm this phone") }
            .getOrDefault(false)
    }

    private suspend fun confirmWithStoredKey(): Boolean {
        val keyId = requests.state().keyId
        if (keyId == null) {
            Timber.tag(TAG).i("No stored key")
            return false
        }
        // Checked before asking for the key, because the member gets an e-mail about each use.
        val vault = vault()
        if (!vault.isComplete(keyId)) {
            Timber.tag(TAG).i("The stored key no longer opens everything")
            return false
        }
        val backup = requests.keyBackup()
        val backupVersion = Json.parseToJsonElement(backup).jsonObject.string("version") ?: throw MemberRequestException.UnexpectedAnswer()

        val stored = requests.openStoredKey()
        val key = VaultKey(stored.recoveryKey)
        fun open(secret: VaultSecret) = vault.open(secret, key, stored.keyId)
        // The form in which the SDK takes them.
        val secrets = buildJsonObject {
            putJsonObject("cross_signing") {
                put("master_key", open(VaultSecret.MasterKey))
                put("user_signing_key", open(VaultSecret.UserSigningKey))
                put("self_signing_key", open(VaultSecret.SelfSigningKey))
            }
            putJsonObject("backup") {
                put("algorithm", "m.megolm_backup.v1.curve25519-aes-sha2")
                put("key", open(VaultSecret.BackupKey))
                put("backup_version", backupVersion)
            }
        }

        // The SDK confirms the phone with them and switches the key backup on.
        session.waitUntilReady()
        session.importSecrets(bundle = secrets.toString(), backupInfo = backup)
        Timber.tag(TAG).i("This phone is confirmed")
        return true
    }

    /**
     * Confirms a phone that is already in use, because the key service couldn't be reached at sign-in. Returns `false`
     * as long as it can't be reached. After that there is no second try, because the member gets an e-mail about each use.
     */
    suspend fun tryStoredKey(): Boolean {
        runCatchingExceptions {
            // Once the first sync has run, the SDK takes a key only as if the member had typed it, so only the main one.
            val keyId = requests.state().keyId
            keyId != null && mainKeyId() == keyId && vault().isComplete(keyId)
        }.onSuccess { canUseStoredKey ->
            if (!canUseStoredKey) {
                Timber.tag(TAG).i("No stored key for this phone")
                return true
            }
        }.onFailure {
            Timber.tag(TAG).i("Can't reach the key service: $it")
            return false
        }

        runCatchingExceptions { session.recover(requests.openStoredKey().recoveryKey) }
            .onSuccess { Timber.tag(TAG).i("This phone is confirmed") }
            .onFailure { Timber.tag(TAG).e(it, "The stored key didn't confirm this phone") }
        return true
    }

    // endregion

    // region A confirmed phone

    /** Makes sure SENS has a key, as soon as the phone is confirmed. */
    suspend fun watch() {
        session.waitUntilReady()
        var isAnswered = false
        var pause = FIRST_PAUSE
        while (!session.verifiedStatus.value.isVerified()) {
            if (session.verifiedStatus.value == SessionVerifiedStatus.NotVerified && !isAnswered) {
                isAnswered = tryStoredKey()
                if (!isAnswered) {
                    withTimeoutOrNull(pause) { session.verifiedStatus.first { it.isVerified() } }
                    pause = minOf(pause * 2, LONGEST_PAUSE)
                }
            } else {
                session.verifiedStatus.first { it.isVerified() || it == SessionVerifiedStatus.NotVerified && !isAnswered }
            }
        }
        runCatchingExceptions { keepKeyStored() }
            .onFailure { Timber.tag(TAG).e(it, "Couldn't check the stored key") }
    }

    suspend fun keepKeyStored() {
        restoreMainKeyIfInterrupted()

        val state = requests.state()
        val vault = vault()
        if (state.optedOut) return withdraw(vault)
        if ((requests.accountData(KEY_STORAGE_OFF_TYPE)["disabled"] as? JsonPrimitive)?.booleanOrNull == true) {
            Timber.tag(TAG).i("The member switched key storage off")
            return
        }

        val mainKeyId = mainKeyId()
        // A recovery key of the member's own keeps working, unless the member asked for ours instead.
        val ownKeyId = mainKeyId?.takeIf { it != state.keyId && vault.isComplete(it) && !state.makeDefault }

        val keyId = state.keyId?.takeIf { vault.isComplete(it) }
        when {
            keyId == null -> storeNewKey(ownKeyId)
            ownKeyId == null && mainKeyId != keyId -> {
                setMainKey(keyId)
                requests.setIsDefault(true)
                Timber.tag(TAG).i("The stored key is now the member's main key")
            }
            state.isDefault != (mainKeyId == keyId) -> requests.setIsDefault(mainKeyId == keyId)
        }
    }

    private suspend fun storeNewKey(ownKeyId: String?) {
        // Right after a phone is confirmed, the SDK still needs a moment to find out whether it has everything.
        val hasAllSecrets = withTimeoutOrNull(1.minutes) {
            session.recoveryState.first { it == RecoveryState.ENABLED || it == RecoveryState.DISABLED }
        } != null
        if (!hasAllSecrets) {
            Timber.tag(TAG).i("This phone doesn't have all secrets")
            return
        }

        // The SDK can only add a key as the main one, so the member's own key gets its place back afterwards.
        interruptedMainKeys.set(session.userId, ownKeyId.orEmpty())
        var isStored = false
        try {
            val recoveryKey = session.addRecoveryKey()
            val keyId = mainKeyId()?.takeIf { vault().isComplete(it) } ?: error("The new key doesn't open everything")

            // The name comes first: without it, an opt-out later wouldn't find the key that SENS has.
            val description = requests.accountData(KEY_DESCRIPTION_TYPE + keyId)
            requests.setAccountData(KEY_DESCRIPTION_TYPE + keyId, JsonObject(description + ("name" to JsonPrimitive(KEY_NAME))))
            requests.store(StoredKey(keyId, recoveryKey), isDefault = ownKeyId == null)
            isStored = true
            Timber.tag(TAG).i("A key is stored")
        } finally {
            withContext(NonCancellable) {
                if (isStored && ownKeyId == null) {
                    interruptedMainKeys.set(session.userId, null)
                } else {
                    // If this fails too, the next start does it.
                    runCatchingExceptions { restoreMainKeyIfInterrupted() }
                        .onFailure { Timber.tag(TAG).e(it, "Couldn't put the main key back") }
                }
            }
        }
    }

    /** The member opted out: the copy SENS had must not open anything any more. */
    private suspend fun withdraw(vault: Vault) {
        val keyIds = vault.keyIds.filterTo(mutableSetOf()) { requests.accountData(KEY_DESCRIPTION_TYPE + it).string("name") == KEY_NAME }
        if (keyIds.isEmpty()) return

        // Element then asks the member to create a key of their own.
        if (mainKeyId() in keyIds) setMainKey(null)
        vault.encrypted.forEach { (secret, encrypted) ->
            requests.setAccountData(secret.type, buildJsonObject { put("encrypted", JsonObject(encrypted - keyIds)) })
        }
        keyIds.forEach { requests.setAccountData(KEY_DESCRIPTION_TYPE + it, JsonObject(emptyMap())) }
        Timber.tag(TAG).i("The stored key no longer opens anything")
    }

    // endregion

    // region The main key

    private suspend fun mainKeyId(): String? = requests.accountData(MAIN_KEY_TYPE).string("key")

    private suspend fun setMainKey(keyId: String?) {
        requests.setAccountData(MAIN_KEY_TYPE, buildJsonObject { if (keyId != null) put("key", keyId) })
    }

    private suspend fun restoreMainKeyIfInterrupted() {
        val keyId = interruptedMainKeys.get(session.userId) ?: return
        setMainKey(keyId.ifEmpty { null })
        interruptedMainKeys.set(session.userId, null)
    }

    // endregion

    private suspend fun vault() = Vault(
        encrypted = VaultSecret.entries.associateWith {
            requests.accountData(it.type)["encrypted"] as? JsonObject ?: JsonObject(emptyMap())
        }
    )

    private companion object {
        const val TAG = "SENS"

        /** The name by which the add-on and the apps recognise the keys that SENS keeps. */
        const val KEY_NAME = "SENS"
        const val MAIN_KEY_TYPE = "m.secret_storage.default_key"
        const val KEY_DESCRIPTION_TYPE = "m.secret_storage.key."
        const val KEY_STORAGE_OFF_TYPE = "m.org.matrix.custom.backup_disabled"

        val FIRST_PAUSE = 10.seconds
        val LONGEST_PAUSE = 5.minutes
    }
}
