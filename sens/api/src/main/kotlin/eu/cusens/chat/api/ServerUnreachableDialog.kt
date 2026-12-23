/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */

package eu.cusens.chat.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.element.android.libraries.designsystem.components.dialogs.ConfirmationDialog
import io.element.android.libraries.designsystem.preview.ElementPreview
import io.element.android.libraries.designsystem.preview.PreviewsDayNight
import io.element.android.libraries.ui.strings.CommonStrings

/** Our app only knows one server, so a server it can't use is a connection problem or our own maintenance. */
@Composable
fun ServerUnreachableDialog(
    onTryAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmationDialog(
        title = stringResource(R.string.sens_server_unreachable_title),
        content = stringResource(R.string.sens_server_unreachable_message),
        submitText = stringResource(CommonStrings.action_try_again),
        onSubmitClick = onTryAgain,
        onDismiss = onDismiss,
    )
}

@PreviewsDayNight
@Composable
internal fun ServerUnreachableDialogPreview() = ElementPreview {
    ServerUnreachableDialog(
        onTryAgain = {},
        onDismiss = {},
    )
}
