package io.github.bonfiglioalessio.openlauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bonfiglioalessio.openlauncher.R
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.util.AppShortcutItem
import io.github.bonfiglioalessio.openlauncher.util.launchAppShortcut
import io.github.bonfiglioalessio.openlauncher.util.loadAppShortcuts
import io.github.bonfiglioalessio.openlauncher.ui.theme.SheetInk

@Composable
fun AppActionModal(
    app: AppInfo,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    isHidden: Boolean = false,
    onToggleHidden: (() -> Unit)? = null,
    onAddToFolder: (() -> Unit)? = null,
    onRemoveFromFolder: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onChangeIcon: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val shortcutIconPx = with(density) { 22.dp.roundToPx() }
    val densityDpi = context.resources.displayMetrics.densityDpi
    var shortcuts by remember(app.appKey) { mutableStateOf<List<AppShortcutItem>>(emptyList()) }

    LaunchedEffect(app.appKey) {
        shortcuts = loadAppShortcuts(
            context = context,
            app = app,
            iconSizePx = shortcutIconPx,
            densityDpi = densityDpi,
        )
    }

    NiagaraBottomSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app = app, size = 38.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SheetInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (app.isPrivateSpace) {
                        Text(
                            text = stringResource(R.string.private_section_title),
                            style = MaterialTheme.typography.bodySmall,
                            color = SheetInk.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (app.isWorkProfile || isHidden) {
                        val subtitle = buildList {
                            if (app.isWorkProfile) {
                                add(
                                    stringResource(
                                        if (app.isProfilePaused) {
                                            R.string.work_paused_label
                                        } else {
                                            R.string.work_section_title
                                        }
                                    )
                                )
                            }
                            if (isHidden) add(stringResource(R.string.hidden_app_label))
                        }.joinToString(" · ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = SheetInk.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = SheetInk.copy(alpha = 0.10f))
            Spacer(modifier = Modifier.height(4.dp))

            if (shortcuts.isNotEmpty()) {
                shortcuts.forEach { shortcut ->
                    ShortcutActionRow(
                        shortcut = shortcut,
                        onClick = {
                            onDismiss()
                            launchAppShortcut(context, shortcut.shortcutInfo)
                        },
                    )
                }
                HorizontalDivider(
                    color = SheetInk.copy(alpha = 0.10f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            // Private Space apps are never persisted, so they cannot be pinned to favorites.
            if (!app.isPrivateSpace) {
                ModalActionRow(
                    iconRes = if (isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star_outline,
                    label = stringResource(
                        if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                    ),
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    },
                )
                if (onAddToFolder != null) {
                    ModalActionRow(
                        iconRes = R.drawable.ic_folder,
                        label = stringResource(R.string.add_to_folder),
                        onClick = {
                            onDismiss()
                            onAddToFolder()
                        },
                    )
                }
                if (onRemoveFromFolder != null) {
                    ModalActionRow(
                        iconRes = R.drawable.ic_close,
                        label = stringResource(R.string.remove_from_folder),
                        onClick = {
                            onRemoveFromFolder()
                            onDismiss()
                        },
                    )
                }
            }

            // Private Space apps are never persisted, so they keep their system name.
            if (!app.isPrivateSpace && onRename != null) {
                ModalActionRow(
                    iconRes = R.drawable.ic_edit,
                    label = stringResource(R.string.rename_app),
                    onClick = {
                        onDismiss()
                        onRename()
                    },
                )
            }

            if (!app.isPrivateSpace && onChangeIcon != null) {
                ModalActionRow(
                    iconRes = R.drawable.ic_palette,
                    label = stringResource(R.string.change_icon),
                    onClick = {
                        onDismiss()
                        onChangeIcon()
                    },
                )
            }

            // Private Space apps have their own lockable section and are never persisted.
            if (!app.isPrivateSpace && onToggleHidden != null) {
                ModalActionRow(
                    iconRes = if (isHidden) R.drawable.ic_visibility else R.drawable.ic_visibility_off,
                    label = stringResource(
                        if (isHidden) R.string.show_in_drawer else R.string.hide_from_drawer
                    ),
                    onClick = {
                        onToggleHidden()
                        onDismiss()
                    },
                )
            }

            ModalActionRow(
                iconRes = R.drawable.ic_info,
                label = stringResource(R.string.app_info),
                onClick = {
                    onDismiss()
                    onAppInfo()
                },
            )

            ModalActionRow(
                iconRes = R.drawable.ic_delete,
                label = stringResource(R.string.uninstall),
                onClick = {
                    onDismiss()
                    onUninstall()
                },
            )
        }
    }
}

@Composable
private fun ModalActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = SheetInk.copy(alpha = 0.9f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = SheetInk,
        )
    }
}

@Composable
private fun ShortcutActionRow(
    shortcut: AppShortcutItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (shortcut.icon != null) {
            Image(
                bitmap = shortcut.icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_open_in_new),
                contentDescription = null,
                tint = SheetInk.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = shortcut.label,
            style = MaterialTheme.typography.bodyLarge,
            color = SheetInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
