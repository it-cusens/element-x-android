/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import eu.cusens.chat.api.SensConfiguration
import io.element.android.features.enterprise.api.BugReportUrl
import io.element.android.features.enterprise.api.EnterpriseService
import io.element.android.features.enterprise.impl.DefaultEnterpriseService
import io.element.android.libraries.matrix.api.accountprovider.AccountProvider
import io.element.android.libraries.matrix.api.core.SessionId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Element's own way to adapt the app without changing its code. */
@ContributesBinding(AppScope::class, replaces = [DefaultEnterpriseService::class])
class SensEnterpriseService(
    private val default: DefaultEnterpriseService,
) : EnterpriseService by default {
    override fun accountProviderAllowList(): List<AccountProvider> = listOf(SensConfiguration.accountProvider)

    override fun canConnectToAnyAccountProvider(): Boolean = false

    /** A link or a QR code can name our server either way. */
    override suspend fun isAllowedToConnectToAccountProvider(accountProvider: AccountProvider): Boolean {
        val ours = SensConfiguration.accountProvider
        return accountProvider.serverNameOrBaseUrl() in setOf(ours.serverNameOrBaseUrl(), ours.friendlyServerName())
    }

    /** Element's paid app can't be required on our server, so there's nothing to ask. */
    override suspend fun isElementProEnforced(serverName: String): Boolean = false

    override fun unifiedPushDefaultPushGateway(): String = SensConfiguration.PUSH_GATEWAY_URL

    /** Reports would go to Element, who can't help with our server. */
    override fun bugReportUrlFlow(sessionId: SessionId?): Flow<BugReportUrl> = flowOf(BugReportUrl.Disabled)
}
