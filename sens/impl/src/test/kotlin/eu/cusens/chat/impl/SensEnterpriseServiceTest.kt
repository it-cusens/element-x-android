/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.impl

import com.google.common.truth.Truth.assertThat
import eu.cusens.chat.api.SensConfiguration
import io.element.android.features.enterprise.api.BugReportUrl
import io.element.android.features.enterprise.impl.DefaultEnterpriseService
import io.element.android.libraries.matrix.api.accountprovider.AccountProvider
import io.element.android.libraries.matrix.test.network.FakeHttpClient
import io.element.android.libraries.matrix.test.network.FakeHttpClientFactory
import io.element.android.tests.testutils.lambda.lambdaError
import io.element.android.tests.testutils.testCoroutineDispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test

class SensEnterpriseServiceTest {
    @Test
    fun `the app signs in to our server only`() = runTest {
        val service = createService()
        assertThat(service.canConnectToAnyAccountProvider()).isFalse()
        val provider = service.accountProviderAllowList().single()
        assertThat(provider.friendlyServerName()).isEqualTo("cusens.eu")
        assertThat(provider.serverNameOrBaseUrl()).isEqualTo("matrix.cusens.eu")
    }

    @Test
    fun `a link can name our server by its name or its address`() = runTest {
        val service = createService()
        assertThat(service.isAllowedToConnectToAccountProvider(SensConfiguration.accountProvider)).isTrue()
        assertThat(service.isAllowedToConnectToAccountProvider(AccountProvider.Generic("cusens.eu"))).isTrue()
        assertThat(service.isAllowedToConnectToAccountProvider(AccountProvider.Generic("https://matrix.cusens.eu/"))).isTrue()
    }

    @Test
    fun `a link can't name another server`() = runTest {
        val service = createService()
        assertThat(service.isAllowedToConnectToAccountProvider(AccountProvider.Generic("matrix.org"))).isFalse()
        assertThat(service.isAllowedToConnectToAccountProvider(AccountProvider.Generic("cusens.eu.example.org"))).isFalse()
        assertThat(service.isAllowedToConnectToAccountProvider(AccountProvider.Generic("http://matrix.cusens.eu"))).isFalse()
    }

    @Test
    fun `nobody asks our server for Element's paid app`() = runTest {
        assertThat(createService().isElementProEnforced("cusens.eu")).isFalse()
    }

    @Test
    fun `bug reports don't go to Element`() = runTest {
        assertThat(createService().bugReportUrlFlow(null).first()).isEqualTo(BugReportUrl.Disabled)
    }

    private fun TestScope.createService() = SensEnterpriseService(
        default = DefaultEnterpriseService(
            jsonProvider = { Json },
            dispatchers = testCoroutineDispatchers(),
            httpClientFactory = FakeHttpClientFactory(createResult = { _, _ -> FakeHttpClient(getUrlResult = { lambdaError() }) }),
        ),
    )
}
