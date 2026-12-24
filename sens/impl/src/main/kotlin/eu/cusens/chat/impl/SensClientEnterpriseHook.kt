/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import eu.cusens.chat.impl.keys.RecoveryKeeper
import io.element.android.features.enterprise.api.ClientEnterpriseHook
import io.element.android.features.enterprise.impl.DefaultClientEnterpriseHook
import io.element.android.libraries.matrix.api.MatrixClient

/** Element calls this right after the sign-in, before the first sync. */
@ContributesBinding(AppScope::class, replaces = [DefaultClientEnterpriseHook::class])
class SensClientEnterpriseHook(
    private val recoveryKeeperFactory: RecoveryKeeper.Factory,
) : ClientEnterpriseHook {
    override suspend fun invoke(client: MatrixClient) {
        recoveryKeeperFactory.create(client)?.confirm()
    }
}
