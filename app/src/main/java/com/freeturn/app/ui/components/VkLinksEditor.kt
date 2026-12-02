package com.freeturn.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    showHints: Boolean = true,
) {
    val context = LocalContext.current
    val shown = links.ifEmpty { listOf("") }
    val editable = if (mode == VkLinkMode.SINGLE) shown.take(1) else shown
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (showHints) Spacing.md else Spacing.xs),
    ) {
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
            val canRemove = mode != VkLinkMode.SINGLE && editable.size > 1 && !privacyMode
            LabeledTextField(
                value = value.redact(privacyMode),
                onValueChange = { next ->
                    if (privacyMode) return@LabeledTextField
                    onLinks(shown.toMutableList().also { it[index] = next })
                },
                labelRes = R.string.call_link_label,
                readOnly = privacyMode,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                trailingIcon = if (canRemove) {
                    {
                        IconButton(onClick = {
                            onLinks(shown.toMutableList().also { it.removeAt(index) })
                        }) {
                            Icon(
                                painterResource(R.drawable.delete_24px),
                                contentDescription = stringResource(R.string.vk_links_remove),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
        if (mode != VkLinkMode.SINGLE && editable.size < MAX_LINKS && !privacyMode) {
            TextButton(onClick = { onLinks(shown + "") }) {
                Text(stringResource(R.string.vk_links_add))
            }
        }
        if (mode == VkLinkMode.PARALLEL) {
            val count = editable.size.coerceAtLeast(1)
            val cap = parallelLimit.coerceIn(1, count)
            // Одна ссылка — единственное допустимое значение, ползунок всё равно на месте.
            val range = if (count == 1) 0f..1f else 1f..count.toFloat()
            val thumb = if (count == 1) 1f else cap.toFloat()
            SettingsSliderRow(
                valueLabel = stringResource(R.string.vk_links_parallel_limit, cap),
                value = thumb,
                valueRange = range,
                onValueChange = {
                    onParallelLimit(if (count == 1) 1 else it.toInt().coerceIn(1, count))
                },
                onTick = { HapticUtil.perform(context, HapticUtil.Pattern.TICK) },
            )
        }
        if (showHints) {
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
}
