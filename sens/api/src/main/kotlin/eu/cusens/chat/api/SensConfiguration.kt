/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.api

import io.element.android.libraries.matrix.api.accountprovider.AccountProvider

/** The addresses of SENS's services. Those that the build itself needs are in `BuildTimeConfig`. */
object SensConfiguration {
    const val SERVER_NAME = "cusens.eu"

    /** Signs in at the Matrix server's own address, so that it works even while the website at cusens.eu is down. */
    val accountProvider = AccountProvider.Managed(
        serverName = SERVER_NAME,
        baseUrl = "https://matrix.cusens.eu",
        canUseServerName = false,
    )

    /** Keeps the members' recovery keys. */
    const val KEY_SERVICE_URL = "https://element.cusens.eu/sens-key"

    /** Not running yet. Notifications start to work once it is. */
    const val PUSH_GATEWAY_URL = "https://push.cusens.eu/_matrix/push/v1/notify"

    private const val GUIDES_URL = "https://docs.cusens.eu/s/3607fa6e-37ae-4989-a7a3-ef9eacfad522/doc"
    const val GUIDE_URL = "$GUIDES_URL/2-intra-pe-element-4aGmdDfYVj"
    const val LOCKED_OUT_GUIDE_URL = "$GUIDES_URL/daca-te-blochezi-eTdPn9DQRo"

    /** What to do when the app asks to confirm that it's you, in "Dacă te blochezi". */
    const val CONFIRM_GUIDE_URL = "$LOCKED_OUT_GUIDE_URL#h-element-imi-cere-identitatea-sau-cheia"

    /** What the app's serious-sounding messages mean, in "2. Intră pe Element". */
    const val MESSAGES_GUIDE_URL = "$GUIDE_URL#h-mesaje-pe-care-e-bine-sa-le-recunosti"
}
