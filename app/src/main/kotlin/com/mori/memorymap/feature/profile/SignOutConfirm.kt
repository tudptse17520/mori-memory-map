package com.mori.memorymap.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriConfirmDialog

/**
 * "Đăng xuất khỏi Mori?" (owner request 2026-11-04): says that sign-out leads to Login and that Mori and its features
 * stay closed until the user signs in again; memories saved on this device are kept. Used by Profile and Settings.
 */
@Composable
internal fun SignOutConfirm(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    MoriConfirmDialog(stringResource(R.string.sign_out_title), stringResource(R.string.sign_out_body),
        stringResource(R.string.profile_sign_out), stringResource(R.string.sign_out_cancel), onConfirm, onDismiss,
        destructive = true)
}
