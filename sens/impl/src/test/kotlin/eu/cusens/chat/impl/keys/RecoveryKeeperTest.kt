/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import com.google.common.truth.Truth.assertThat
import io.element.android.libraries.core.extensions.runCatchingExceptions
import io.element.android.libraries.matrix.api.encryption.RecoveryState
import io.element.android.libraries.matrix.api.verification.SessionVerifiedStatus
import io.element.android.tests.testutils.testCoroutineDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryKeeperTest {
    private val server = StandInServer()
    private val session = FakeMemberSession(server)
    private val interruptedMainKeys = InMemoryInterruptedMainKeyStore()

    // region A new phone

    @Test
    fun `a new phone confirms itself with the stored key`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = false)
        server.addKey("OWN", asMain = true)

        assertThat(createKeeper().confirm()).isTrue()

        val secrets = Json.parseToJsonElement(session.importedSecrets.single()).jsonObject
        val crossSigning = secrets.getValue("cross_signing").jsonObject
        assertThat(crossSigning.string("master_key")).isEqualTo(VaultFixture.secrets[VaultSecret.MasterKey])
        assertThat(crossSigning.string("self_signing_key")).isEqualTo(VaultFixture.secrets[VaultSecret.SelfSigningKey])
        assertThat(crossSigning.string("user_signing_key")).isEqualTo(VaultFixture.secrets[VaultSecret.UserSigningKey])
        val backup = secrets.getValue("backup").jsonObject
        assertThat(backup.string("key")).isEqualTo(VaultFixture.secrets[VaultSecret.BackupKey])
        assertThat(backup.string("backup_version")).isEqualTo("1")
    }

    @Test
    fun `without a stored key the member confirms the phone`() = runTest {
        server.addKey("OWN", asMain = true)

        assertThat(createKeeper().confirm()).isFalse()
        assertThat(session.importedSecrets).isEmpty()
    }

    @Test
    fun `a key that no longer opens everything isn't even asked for, so no e-mail goes out`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = true)
        server.accountData["m.cross_signing.self_signing"] = JsonObject(mapOf("encrypted" to JsonObject(emptyMap())))

        assertThat(createKeeper().confirm()).isFalse()
        assertThat(server.log).doesNotContain("POST /sens-key/open")
    }

    @Test
    fun `a sign-in goes on when the key service is down`() = runTest {
        server.failures = setOf("GET /sens-key/state")

        assertThat(createKeeper().confirm()).isFalse()
    }

    @Test
    fun `a token that has run out is renewed once`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = true)
        server.refusals = 1

        assertThat(createKeeper().confirm()).isTrue()
        assertThat(session.renewals).isEqualTo(1)

        server.refusals = 2
        assertThat(createKeeper().confirm()).isFalse()
        assertThat(session.renewals).isEqualTo(2)
    }

    @Test
    fun `a phone in use confirms itself once the key service can be reached again`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = true)
        server.failures = setOf("GET /sens-key/state")
        val keeper = createKeeper()

        assertThat(keeper.tryStoredKey()).isFalse()
        assertThat(session.typedKeys).isEmpty()

        server.failures = emptySet()
        assertThat(keeper.tryStoredKey()).isTrue()
        assertThat(session.typedKeys).containsExactly(VaultFixture.RECOVERY_KEY)
    }

    @Test
    fun `a phone in use can't take a stored key that isn't the main one, so no e-mail goes out`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = false)
        server.addKey("OWN", asMain = true)

        assertThat(createKeeper().tryStoredKey()).isTrue()
        assertThat(server.log).doesNotContain("POST /sens-key/open")
    }

    @Test
    fun `a stored key that doesn't work is tried only once`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = true)
        session.recoverError = IllegalStateException()
        val job = launch { createKeeper().watch() }

        advanceTimeBy(30.minutes)
        assertThat(session.typedKeys).hasSize(1)
        assertThat(server.log.count { it == "POST /sens-key/open" }).isEqualTo(1)
        job.cancel()
    }

    @Test
    fun `an unconfirmed phone asks again after growing pauses, and stores a key once it is confirmed`() = runTest {
        server.failures = setOf("GET /sens-key/state")
        val job = launch { createKeeper().watch() }
        fun tries() = server.log.count { it == "GET /sens-key/state" }

        runCurrent()
        assertThat(tries()).isEqualTo(1)
        advanceTimeBy(11.seconds)
        assertThat(tries()).isEqualTo(2)
        advanceTimeBy(11.seconds)
        assertThat(tries()).isEqualTo(2)
        advanceTimeBy(10.seconds)
        assertThat(tries()).isEqualTo(3)

        server.failures = emptySet()
        session.verifiedStatus.value = SessionVerifiedStatus.Verified
        job.join()
        assertThat(server.storedKey?.keyId).isEqualTo("NEW")
        assertThat(session.typedKeys).isEmpty()
    }

    // endregion

    // region A confirmed phone

    @Test
    fun `a member without any key gets one that SENS keeps`() = runTest {
        session.recoveryState.value = RecoveryState.DISABLED

        createKeeper().keepKeyStored()

        assertThat(server.storedKey?.keyId).isEqualTo("NEW")
        assertThat(server.storedKey?.recoveryKey).isEqualTo(VaultFixture.RECOVERY_KEY)
        assertThat(server.isMain).isTrue()
        assertThat(server.mainKeyId).isEqualTo("NEW")
        assertThat(server.accountData.getValue("m.secret_storage.key.NEW").string("name")).isEqualTo("SENS")
        assertThat(server.accountData.getValue("m.secret_storage.key.NEW").string("mac")).isEqualTo("mac")
        assertThat(interruptedMainKeys.get(session.userId)).isNull()
    }

    @Test
    fun `the member's own recovery key stays the main one`() = runTest {
        server.addKey("OWN", asMain = true)

        createKeeper().keepKeyStored()

        assertThat(server.storedKey?.keyId).isEqualTo("NEW")
        assertThat(server.isMain).isFalse()
        assertThat(server.mainKeyId).isEqualTo("OWN")
    }

    @Test
    fun `when storing fails, no key that nobody knows is left as the main one`() = runTest {
        listOf("OWN", null).forEach { ownKeyId ->
            server.accountData.clear()
            if (ownKeyId != null) server.addKey(ownKeyId, asMain = true)
            server.failures = setOf("PUT /sens-key")

            val result = runCatchingExceptions { createKeeper().keepKeyStored() }

            assertThat(result.exceptionOrNull()).isInstanceOf(MemberRequestException.Status::class.java)
            assertThat(server.storedKey).isNull()
            assertThat(server.mainKeyId).isEqualTo(ownKeyId)
        }
    }

    @Test
    fun `if the app was closed halfway, the next start puts the member's own key back`() = runTest {
        server.addKey("OWN", asMain = false)
        server.addKey("LOST", asMain = true)
        interruptedMainKeys.set(session.userId, "OWN")

        createKeeper().keepKeyStored()

        assertThat(server.mainKeyId).isEqualTo("OWN")
        assertThat(server.storedKey?.keyId).isEqualTo("NEW")
        assertThat(interruptedMainKeys.get(session.userId)).isNull()
    }

    @Test
    fun `a stored key that works is left alone`() = runTest {
        server.storedKey = ourKey
        server.isMain = true
        server.addKey("OURS", asMain = true)

        createKeeper().keepKeyStored()

        assertThat(server.log.filterNot { it.startsWith("GET") }).isEmpty()
        assertThat(session.addedKeys).isEqualTo(0)
    }

    @Test
    fun `the stored key becomes the main one when the member asks for it`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = false)
        server.addKey("OWN", asMain = true)
        server.makeDefault = true

        createKeeper().keepKeyStored()

        assertThat(server.mainKeyId).isEqualTo("OURS")
        assertThat(server.isMain).isTrue()
    }

    @Test
    fun `the stored key becomes the main one when the main one is gone`() = runTest {
        server.storedKey = ourKey
        server.addKey("OURS", asMain = false)

        createKeeper().keepKeyStored()

        assertThat(server.mainKeyId).isEqualTo("OURS")
        assertThat(server.isMain).isTrue()
    }

    @Test
    fun `a phone that doesn't have all secrets makes no key`() = runTest {
        session.recoveryState.value = RecoveryState.INCOMPLETE

        createKeeper().keepKeyStored()

        assertThat(session.addedKeys).isEqualTo(0)
        assertThat(server.storedKey).isNull()
    }

    @Test
    fun `nothing is stored for a member who switched key storage off`() = runTest {
        server.accountData["m.org.matrix.custom.backup_disabled"] = disabled(true)

        createKeeper().keepKeyStored()

        assertThat(session.addedKeys).isEqualTo(0)
        assertThat(server.storedKey).isNull()
    }

    @Test
    fun `after an opt-out our key opens nothing, and the member's own key still works`() = runTest {
        listOf("OURS", "OWN").forEach { mainKeyId ->
            server.accountData.clear()
            server.optedOut = true
            server.addKey("OURS", asMain = mainKeyId == "OURS", name = "SENS")
            server.addKey("OWN", asMain = mainKeyId == "OWN")

            createKeeper().keepKeyStored()

            assertThat(server.keyIds).containsExactly("OWN")
            assertThat(server.mainKeyId).isEqualTo("OWN".takeIf { mainKeyId == "OWN" })
            assertThat(server.accountData["m.secret_storage.key.OURS"]).isEmpty()
            assertThat(session.addedKeys).isEqualTo(0)
        }
    }

    // endregion

    private val ourKey = StoredKey("OURS", VaultFixture.RECOVERY_KEY)

    private fun TestScope.createKeeper() = RecoveryKeeper(
        session = session,
        requests = MemberRequests(
            session = session,
            keyServiceUrl = "https://keys.example/sens-key".toHttpUrl(),
            callFactory = server.httpClient,
            dispatchers = testCoroutineDispatchers(),
        ),
        interruptedMainKeys = interruptedMainKeys,
    )
}
