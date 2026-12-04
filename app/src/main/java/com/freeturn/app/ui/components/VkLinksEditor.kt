@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.freeturn.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import com.freeturn.app.ui.util.pasteFromClipboard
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
    /** Ровно одна ссылка без выбора режима (Телемост: ссылку задаёт сервер). */
    singleOnly: Boolean = false,
) {
    val context = LocalContext.current
    val mode = if (singleOnly) VkLinkMode.SINGLE else mode
    val shown = links.ifEmpty { listOf("") }
    val editable = if (mode == VkLinkMode.SINGLE) shown.take(1) else shown
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (showHints) Spacing.md else Spacing.xs),
    ) {
        if (!singleOnly) {
            ConnectedChoiceRow(
                options = listOf(
                    ChoiceOption(VkLinkMode.SINGLE, stringResource(R.string.vk_links_mode_single)),
                    ChoiceOption(VkLinkMode.PARALLEL, stringResource(R.string.vk_links_mode_parallel)),
                    ChoiceOption(VkLinkMode.FALLBACK, stringResource(R.string.vk_links_mode_fallback)),
                ),
                selected = VkLinkMode.normalize(mode),
                onSelect = onMode,
            )
        }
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
                trailingIcon = if (privacyMode) {
                    null
                } else {
                    {
                        Row {
                            IconButton(
                                shapes = IconButtonDefaults.shapes(),
                                onClick = {
                                    context.pasteFromClipboard()?.takeIf { it.isNotBlank() }?.let { pasted ->
                                        onLinks(shown.toMutableList().also { it[index] = pasted.trim() })
                                        HapticUtil.perform(context, HapticUtil.Pattern.CLICK)
                                    }
                                },
                            ) {
                                Icon(
                                    painterResource(R.drawable.content_paste_24px),
                                    contentDescription = stringResource(R.string.paste),
                                )
                            }
                            if (canRemove) {
                                IconButton(
                                    shapes = IconButtonDefaults.shapes(),
                                    onClick = {
                                        onLinks(shown.toMutableList().also { it.removeAt(index) })
                                    },
                                ) {
                                    Icon(
                                        painterResource(R.drawable.delete_24px),
                                        contentDescription = stringResource(R.string.vk_links_remove),
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
        if (mode != VkLinkMode.SINGLE && editable.size < MAX_LINKS && !privacyMode) {
            TextButton(onClick = { onLinks(shown + "") }) {
                Text(stringResource(R.string.vk_links_add))
            }
        }
        if (mode == VkLinkMode.PARALLEL) {
            val filled = editable.count { it.isNotBlank() }
            // 0 или 1 ссылка — делить нечего, ползунок серый.
            val active = filled >= 2
            val count = filled.coerceAtLeast(1)
            val cap = parallelLimit.coerceIn(1, count)
            SettingsSliderRow(
                valueLabel = stringResource(R.string.vk_links_parallel_limit, if (active) cap else 1),
                value = if (active) cap.toFloat() else 0f,
                valueRange = if (active) 1f..count.toFloat() else 0f..1f,
                onValueChange = {
                    if (active) onParallelLimit(it.toInt().coerceIn(1, count))
                },
                onTick = { HapticUtil.perform(context, HapticUtil.Pattern.TICK) },
                enabled = active,
            )
        }
        if (showHints) {
            Text(
                stringResource(
                    when {
                        singleOnly -> R.string.telemost_link_hint
                        mode == VkLinkMode.PARALLEL -> R.string.vk_links_hint_parallel
                        mode == VkLinkMode.FALLBACK -> R.string.vk_links_hint_fallback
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
