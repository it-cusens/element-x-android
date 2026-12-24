/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl

import dev.zacsweers.metro.ContributesBinding
import eu.cusens.chat.impl.keys.RecoveryKeyWatcher
import io.element.android.features.enterprise.api.SessionEnterpriseService
import io.element.android.features.enterprise.impl.DefaultSessionEnterpriseService
import io.element.android.libraries.di.SessionScope
import io.element.android.libraries.matrix.api.MatrixClient

@ContributesBinding(SessionScope::class, replaces = [DefaultSessionEnterpriseService::class])
class SensSessionEnterpriseService(
    private val default: DefaultSessionEnterpriseService,
    private val matrixClient: MatrixClient,
    private val recoveryKeyWatcher: RecoveryKeyWatcher,
) : SessionEnterpriseService by default {
    /** Element calls this each time the app shows an account's screens. */
    override suspend fun init() {
        default.init()
        recoveryKeyWatcher.watch(matrixClient)
    }
}
