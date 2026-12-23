/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package config

// SENS: our name, addresses and services. The app's own code reads the rest from SensConfiguration.
object BuildTimeConfig {
    // Temporary, until SENS has its store accounts. The final one, without ".local", stays free for them.
    const val APPLICATION_ID = "eu.cusens.chat.local"
    const val APPLICATION_NAME = "SENS Chat"

    // The way back from the sign-in page. The login server accepts it as long as it starts with our domain backwards.
    val METADATA_HOST_REVERSED: String? = APPLICATION_ID
    val OAUTH_CLIENT_URL_PATH: String? = null
    val URL_WEBSITE: String? = "https://cusens.eu"
    val URL_LOGO: String? = "https://cms.cusens.eu/uploads/logo_green_1280_a0452827f0.png"
    val URL_COPYRIGHT: String? = "https://cusens.eu"
    val URL_ACCEPTABLE_USE: String? = "https://cusens.eu/politica-confidentialitate"
    val URL_PRIVACY: String? = "https://cusens.eu/politica-confidentialitate"
    val URL_POLICY: String? = "https://cusens.eu/politica-confidentialitate"
    val SERVICES_MAPTILER_BASE_URL: String? = null
    val SERVICES_MAPTILER_APIKEY: String? = null
    val SERVICES_MAPTILER_LIGHT_MAPID: String? = null
    val SERVICES_MAPTILER_DARK_MAPID: String? = null
    val SERVICES_POSTHOG_HOST: String? = null
    val SERVICES_POSTHOG_APIKEY: String? = null
    val SERVICES_SENTRY_DSN: String? = null
    val SERVICES_SENTRY_DSN_RUST: String? = null
    val BUG_REPORT_URL: String? = null
    val BUG_REPORT_APP_NAME: String? = null

    // Off until SENS has its own Firebase project: Element's only delivers to Element's app.
    const val PUSH_CONFIG_INCLUDE_FIREBASE: Boolean = false
    const val PUSH_CONFIG_INCLUDE_UNIFIED_PUSH: Boolean = true
    val PUSHER_APP_ID_RELEASE: String? = "$APPLICATION_ID.android"
    val PUSHER_APP_ID_DEBUG: String? = "$APPLICATION_ID.android.debug"
    val PUSHER_APP_ID_NIGHTLY: String? = "$APPLICATION_ID.android.nightly"
    const val ELEMENT_LINKS_ENABLED: Boolean = false
    const val ELEMENT_MOBILE_LINK_PATH: String = "/element/"
    const val MATRIX_SCHEME_LINKS_ENABLED: Boolean = false
}
