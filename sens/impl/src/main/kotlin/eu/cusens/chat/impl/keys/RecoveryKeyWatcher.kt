/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.SessionId
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Runs [RecoveryKeeper.watch] once for each account in use, however often its screens are built. */
@SingleIn(AppScope::class)
@Inject
class RecoveryKeyWatcher(
    private val recoveryKeeperFactory: RecoveryKeeper.Factory,
) {
    private val jobs = ConcurrentHashMap<SessionId, Job>()

    fun watch(client: MatrixClient) {
        val keeper = recoveryKeeperFactory.create(client) ?: return
        jobs.compute(client.sessionId) { _, job ->
            job?.takeIf { it.isActive } ?: client.sessionCoroutineScope.launch { keeper.watch() }
        }
    }
}
