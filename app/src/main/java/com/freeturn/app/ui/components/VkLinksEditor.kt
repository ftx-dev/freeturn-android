package com.freeturn.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.freeturn.app.R
import com.freeturn.app.data.config.VkLinkMode
import com.freeturn.app.ui.theme.Spacing
import com.freeturn.app.ui.util.HapticUtil
import com.freeturn.app.ui.util.redact

private const val MAX_LINKS = 8

@Composable
fun VkLinksEditor(
    links: List<String>,
    mode: String,
    parallelLimit: Int,
    privacyMode: Boolean,
    onLinks: (List<String>) -> Unit,
    onMode: (String) -> Unit,
    onParallelLimit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shown = links.ifEmpty { listOf("") }
    val editable = if (mode == VkLinkMode.SINGLE) shown.take(1) else shown
    val filled = editable.count { it.isNotBlank() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ConnectedChoiceRow(
            options = listOf(
                ChoiceOption(VkLinkMode.SINGLE, stringResource(R.string.vk_links_mode_single)),
                ChoiceOption(VkLinkMode.PARALLEL, stringResource(R.string.vk_links_mode_parallel)),
                ChoiceOption(VkLinkMode.FALLBACK, stringResource(R.string.vk_links_mode_fallback)),
            ),
            selected = VkLinkMode.normalize(mode),
            onSelect = onMode,
        )
        editable.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = value.redact(privacyMode),
                    onValueChange = { next ->
                        if (privacyMode) return@OutlinedTextField
                        onLinks(shown.toMutableList().also { it[index] = next })
                    },
                    readOnly = privacyMode,
                    label = { Text(stringResource(R.string.call_link_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (mode != VkLinkMode.SINGLE && editable.size > 1 && !privacyMode) {
                    IconButton(onClick = {
                        onLinks(shown.toMutableList().also { it.removeAt(index) })
                    }) {
                        Icon(
                            painterResource(R.drawable.delete_24px),
                            contentDescription = stringResource(R.string.vk_links_remove),
                        )
                    }
                }
            }
        }
        if (mode != VkLinkMode.SINGLE && editable.size < MAX_LINKS && !privacyMode) {
            TextButton(onClick = { onLinks(shown + "") }) {
                Text(stringResource(R.string.vk_links_add))
            }
        }
        if (mode == VkLinkMode.PARALLEL && filled > 1) {
            val cap = parallelLimit.coerceIn(1, filled)
            SettingsSliderRow(
                valueLabel = stringResource(R.string.vk_links_parallel_limit, cap),
                value = cap.toFloat(),
                valueRange = 1f..filled.toFloat(),
                onValueChange = { onParallelLimit(it.toInt().coerceIn(1, filled)) },
                onTick = { HapticUtil.perform(context, HapticUtil.Pattern.TICK) },
            )
        }
        Text(
            stringResource(
                when (mode) {
                    VkLinkMode.PARALLEL -> R.string.vk_links_hint_parallel
                    VkLinkMode.FALLBACK -> R.string.vk_links_hint_fallback
                    else -> R.string.vk_links_hint_single
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.xs),
        )
    }
}
