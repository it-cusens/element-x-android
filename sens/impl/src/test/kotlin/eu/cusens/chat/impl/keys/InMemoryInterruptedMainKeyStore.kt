/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import io.element.android.libraries.matrix.api.core.UserId

class InMemoryInterruptedMainKeyStore : InterruptedMainKeyStore {
    private val keyIds = mutableMapOf<UserId, String>()

    override fun get(userId: UserId): String? = keyIds[userId]

    override fun set(userId: UserId, keyId: String?) {
        if (keyId == null) keyIds.remove(userId) else keyIds[userId] = keyId
    }
}
