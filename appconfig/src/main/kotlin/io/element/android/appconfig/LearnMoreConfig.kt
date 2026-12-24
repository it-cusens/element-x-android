/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.appconfig

import eu.cusens.chat.api.SensConfiguration

// SENS: our guides instead of Element's help pages.
object LearnMoreConfig {
    const val ENCRYPTION_URL: String = SensConfiguration.CONFIRM_GUIDE_URL
    const val DEVICE_VERIFICATION_URL: String = SensConfiguration.CONFIRM_GUIDE_URL
    const val SECURE_BACKUP_URL: String = SensConfiguration.GUIDE_URL
    const val IDENTITY_CHANGE_URL: String = SensConfiguration.MESSAGES_GUIDE_URL
    const val HISTORY_VISIBLE_URL: String = SensConfiguration.MESSAGES_GUIDE_URL
}
