@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.freeturn.app.ui.screens.home

import androidx.compose.runtime.LaunchedEffect
import android.view.WindowManager
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.freeturn.app.R
import com.freeturn.app.ui.components.ChoiceOption
import com.freeturn.app.ui.components.ConnectedChoiceRow
import com.freeturn.app.ui.components.SettingsEntryRow
import com.freeturn.app.ui.components.VkLinksEditor
import com.freeturn.app.ui.components.providerIcon
import com.freeturn.app.ui.components.providerLabel
import com.freeturn.app.ui.theme.LocalReducedMotion
import com.freeturn.app.ui.util.HapticUtil
import com.freeturn.app.data.config.Provider
import com.freeturn.app.data.config.ProviderOrigin
import com.freeturn.app.data.server.ServersSnapshot
import com.freeturn.app.ui.components.ServerRow
import com.freeturn.app.ui.components.ProviderOriginSelector
import com.freeturn.app.ui.components.SettingsGroup
import com.freeturn.app.ui.components.settingsItemShape
import com.freeturn.app.ui.screens.vkauth.rememberVkAvatarBitmap
import com.freeturn.app.ui.theme.extendedColorScheme
import com.freeturn.app.ui.util.redact
import com.freeturn.app.ui.theme.Spacing

@Composable
internal fun ServersSheetContent(
    snapshot: ServersSnapshot,
    privacyMode: Boolean = false,
    callLink: String = "",
    callLinks: List<String> = emptyList(),
    linkMode: String = com.freeturn.app.data.config.VkLinkMode.SINGLE,
    parallelLinkLimit: Int = 1,
    // Прокси запущен - провайдер и ссылку не меняем (иначе реконнект).
    providerLocked: Boolean = false,
    vkSessionActive: Boolean = false,
    vkDisplayName: String = "",
    vkAvatarPath: String = "",
    /** Сервис реле активного сервера ([ProviderOrigin]). */
    providerOrigin: String = ProviderOrigin.DEFAULT,
    onApplyServer: (String) -> Unit = {},
    onOpenServerSettings: (String) -> Unit = {},
    onSaveCallLinks: (List<String>, String, Int) -> Unit = { _, _, _ -> },
    onGenerateLink: () -> Unit = {},
    onSetProvider: (String) -> Unit = {},
    onSetProviderOrigin: (String) -> Unit = {},
    onOpenVkAccount: () -> Unit = {}
) {
    val active = snapshot.active
    val providerEditable = active != null && !providerLocked
    var showCallLinkDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xxl, vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val serverName = active?.name ?: stringResource(R.string.server_unsaved_label)
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = { PlainTooltip { Text(serverName) } },
                state = rememberTooltipState(),
                enableUserInput = active != null
            ) {
                Text(
                    serverName,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val sub = active?.let {
                (it.client.serverAddress.takeIf { a -> a.isNotBlank() }
                    ?: it.ssh.ip.takeIf { a -> a.isNotBlank() })?.redact(privacyMode)
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                sub.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(Spacing.lg))

        ProviderPicker(
            current = active?.client?.provider ?: Provider.RELAY,
            origin = providerOrigin,
            editable = providerEditable,
            showLockHint = active != null && providerLocked,
            canGenerate = providerOrigin == ProviderOrigin.VK && vkSessionActive &&
                callLinks.none { it.isNotBlank() },
            onGenerateLink = onGenerateLink,
            vkSessionActive = vkSessionActive,
            vkDisplayName = vkDisplayName,
            vkAvatarPath = vkAvatarPath,
            onProvider = onSetProvider,
            onOrigin = onSetProviderOrigin,
            onEditCallLink = { showCallLinkDialog = true },
            onOpenVkAccount = onOpenVkAccount,
            modifier = Modifier.padding(horizontal = Spacing.lg)
        )

        Spacer(Modifier.height(Spacing.xl))

        Text(
            stringResource(R.string.servers_sheet_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = Spacing.xxl, end = Spacing.lg, bottom = Spacing.sm)
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            itemsIndexed(snapshot.list, key = { _, p -> p.id }) { index, p ->
                val isActive = snapshot.activeId == p.id
                val sub = listOfNotNull(
                    p.client.serverAddress.takeIf { it.isNotBlank() }?.redact(privacyMode),
                    p.ssh.ip.takeIf { it.isNotBlank() }?.let { "SSH ${it.redact(privacyMode)}" }
                ).joinToString(" · ").ifBlank { "-" }
                ServerRow(
                    name = p.name,
                    subtitle = sub,
                    isActive = isActive,
                    shape = settingsItemShape(index, snapshot.list.size),
                    inactiveContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { if (!isActive) onApplyServer(p.id) },
                    trailing = {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { onOpenServerSettings(p.id) }) {
                            Icon(
                                painterResource(R.drawable.settings_outlined_24px),
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
        }
    }

    if (showCallLinkDialog) {
        CallLinkDialog(
            // savedCallLinks уже учитывает старую одиночную ссылку VK; чужой набор не подставляем.
            links = callLinks.ifEmpty { listOf("") },
            mode = linkMode,
            parallelLimit = parallelLinkLimit,
            singleOnly = providerOrigin == ProviderOrigin.TELEMOST,
            onSave = { links, mode, limit ->
                showCallLinkDialog = false
                onSaveCallLinks(links, mode, limit)
            },
            onDismiss = { showCallLinkDialog = false }
        )
    }
}

/**
 * Способ подключения активного сервера; в relay - ссылка звонка, сервис звонков
 * (VK / OK) и, только для VK, генерация ссылки и аккаунт VK.
 */
@Composable
private fun ProviderPicker(
    current: String,
    origin: String,
    editable: Boolean,
    showLockHint: Boolean,
    canGenerate: Boolean,
    onGenerateLink: () -> Unit,
    vkSessionActive: Boolean,
    vkDisplayName: String,
    vkAvatarPath: String,
    onProvider: (String) -> Unit,
    onOrigin: (String) -> Unit,
    onEditCallLink: () -> Unit,
    onOpenVkAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val extended = MaterialTheme.extendedColorScheme
    val vkAvatar = rememberVkAvatarBitmap(if (vkSessionActive) vkAvatarPath else "")
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ConnectedChoiceRow(
            options = Provider.VALUES.map { ChoiceOption(it, providerLabel(it), providerIcon(it)) },
            selected = current,
            onSelect = onProvider,
            enabled = editable
        )
        if (showLockHint) {
            Text(
                stringResource(R.string.provider_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        AnimatedVisibility(
            visible = current == Provider.RELAY,
            enter = if (reducedMotion) EnterTransition.None
                else expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = if (reducedMotion) ExitTransition.None
                else shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
        ) {
            SettingsGroup {
                // Генерация ссылки - только у VK; строка аккаунта - у VK и OK (Телемост и
                // VK WorkSpace - гостевой вход).
                val vk = origin == ProviderOrigin.VK
                val showGenerate = vk && canGenerate
                val needsAccount = origin == ProviderOrigin.VK || origin == ProviderOrigin.OK
                val rows = 2 + (if (showGenerate) 1 else 0) + (if (needsAccount) 1 else 0)
                Surface(
                    shape = settingsItemShape(0, rows),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SettingsEntryRow(
                        iconRes = R.drawable.link_24px,
                        title = stringResource(R.string.call_link_label),
                        trailingRes = if (editable) R.drawable.edit_24px else null,
                        enabled = editable,
                        onClick = onEditCallLink
                    )
                }
                Surface(
                    shape = settingsItemShape(1, rows),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ProviderOriginSelector(current = origin, enabled = editable, onSelect = onOrigin)
                }
                if (showGenerate) {
                    Surface(
                        shape = settingsItemShape(2, rows),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SettingsEntryRow(
                            iconRes = R.drawable.wand_24px,
                            title = stringResource(R.string.vk_generate_link),
                            subtitle = stringResource(R.string.vk_generate_link_desc),
                            onClick = onGenerateLink
                        )
                    }
                }
                if (needsAccount) {
                    Surface(
                        shape = settingsItemShape(rows - 1, rows),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().testTag(VK_ACCOUNT_ROW_TAG)
                    ) {
                        SettingsEntryRow(
                            iconRes = R.drawable.person_24px,
                            title = stringResource(if (vk) R.string.vk_account_title else R.string.ok_account_title),
                            subtitle = if (vkSessionActive) {
                                vkDisplayName.ifBlank { stringResource(R.string.vk_account_status_active) }
                            } else {
                                stringResource(R.string.vk_account_status_required)
                            },
                            iconContainer = if (vkSessionActive) extended.successContainer
                            else MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = if (vkSessionActive) extended.onSuccessContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                            iconBitmap = vkAvatar,
                            onClick = onOpenVkAccount
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallLinkDialog(
    links: List<String>,
    mode: String,
    parallelLimit: Int,
    singleOnly: Boolean,
    onSave: (List<String>, String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editLinks by remember { mutableStateOf(links) }
    var editMode by remember { mutableStateOf(mode) }
    var editLimit by remember { mutableIntStateOf(parallelLimit) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.width(callLinkDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.call_link_label)) },
        text = {
            DialogResizesForKeyboard()
            // Без фиксированного потолка: окно сжимается над клавиатурой, список прокручивается.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.call_link_multi_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.sm)
                )
                VkLinksEditor(
                    links = editLinks,
                    mode = editMode,
                    parallelLimit = editLimit,
                    privacyMode = false,
                    showHints = false,
                    singleOnly = singleOnly,
                    onLinks = { editLinks = it },
                    onMode = { editMode = it },
                    onParallelLimit = { editLimit = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                shapes = ButtonDefaults.shapes(),
                onClick = {
                    HapticUtil.perform(context, HapticUtil.Pattern.SUCCESS)
                    onSave(editLinks, editMode, editLimit)
                },
                enabled = editLinks.any { it.isNotBlank() }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Окно диалога сжимается над клавиатурой, а не уходит под неё: без этого поле ввода
 * ссылки оказывалось закрыто клавиатурой.
 */
@Composable
private fun DialogResizesForKeyboard() {
    val view = LocalView.current
    LaunchedEffect(view) {
        @Suppress("DEPRECATION") // SOFT_INPUT_ADJUST_RESIZE - единственный способ для окна диалога
        (view.parent as? DialogWindowProvider)?.window
            ?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}

const val VK_ACCOUNT_ROW_TAG = "vkAccountRow"

/** Ширина попапа ссылок: три режима в ряд, «Параллель» без обрезки. */
@Composable
private fun callLinkDialogWidth(): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val widest = listOf(
        stringResource(R.string.vk_links_mode_single),
        stringResource(R.string.vk_links_mode_parallel),
        stringResource(R.string.vk_links_mode_fallback),
    ).maxOf { measurer.measure(it, style = style, maxLines = 1).size.width }
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val raw = with(LocalDensity.current) { widest.toDp() } + 32.dp
    val needed = raw * 3 + 4.dp + 48.dp + 8.dp
    val cap = minOf(560.dp, (screen - 16.dp).coerceAtLeast(280.dp))
    return needed.coerceIn(280.dp, cap)
}

