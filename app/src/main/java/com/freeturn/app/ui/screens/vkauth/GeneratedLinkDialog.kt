package com.freeturn.app.ui.screens.vkauth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.freeturn.app.R
import com.freeturn.app.ui.util.HapticUtil
import com.freeturn.app.ui.util.copyToClipboard

@Composable
fun GeneratedLinkDialog(
    link: String?,
    busy: Boolean,
    error: String?,
    onRegenerate: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.vk_generate_link)) },
        text = {
            when {
                busy && link == null -> CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp,
                )
                link != null -> OutlinedTextField(
                    value = link,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(
                            shapes = IconButtonDefaults.shapes(),
                            onClick = {
                                context.copyToClipboard(
                                    context.getString(R.string.vk_generate_copy),
                                    link,
                                    sensitive = true,
                                )
                                HapticUtil.perform(context, HapticUtil.Pattern.CLICK)
                            },
                        ) {
                            Icon(
                                painterResource(R.drawable.content_copy_24px),
                                contentDescription = stringResource(R.string.vk_generate_copy),
                            )
                        }
                    },
                )
                else -> Text(
                    error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(
                shapes = ButtonDefaults.shapes(),
                onClick = onApply,
                enabled = !busy && !link.isNullOrBlank(),
            ) { Text(stringResource(R.string.vk_generate_apply)) }
        },
        dismissButton = {
            TextButton(
                shapes = ButtonDefaults.shapes(),
                onClick = onRegenerate,
                enabled = !busy,
            ) { Text(stringResource(R.string.vk_generate_regenerate)) }
        },
    )
}
