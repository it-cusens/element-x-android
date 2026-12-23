/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl.keys

import android.content.SharedPreferences
import androidx.core.content.edit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import io.element.android.libraries.matrix.api.core.UserId

/**
 * The main key from before a new one took its place, empty if there was none.
 *
 * It stays saved until SENS has the new key, so if the app is closed in between, no key that nobody knows is left as the main one.
 */
interface InterruptedMainKeyStore {
    fun get(userId: UserId): String?
    fun set(userId: UserId, keyId: String?)
}

@ContributesBinding(AppScope::class)
class SharedPreferencesInterruptedMainKeyStore(
    private val sharedPreferences: SharedPreferences,
) : InterruptedMainKeyStore {
    override fun get(userId: UserId): String? = sharedPreferences.getString(key(userId), null)

    override fun set(userId: UserId, keyId: String?) {
        // Written right away: it has to be there if the app is closed in the next moment.
        sharedPreferences.edit(commit = true) { putString(key(userId), keyId) }
    }

    private fun key(userId: UserId) = "sens.interruptedMainKeyID.${userId.value}"
}
