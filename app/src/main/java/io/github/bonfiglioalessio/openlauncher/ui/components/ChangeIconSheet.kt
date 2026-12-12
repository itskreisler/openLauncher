package io.github.bonfiglioalessio.openlauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.bonfiglioalessio.openlauncher.R
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.ui.theme.SheetInk
import io.github.bonfiglioalessio.openlauncher.util.AppIconOverride
import io.github.bonfiglioalessio.openlauncher.util.BUILTIN_OUTLINE_ICON_PACK
import io.github.bonfiglioalessio.openlauncher.util.IconPackManager
import io.github.bonfiglioalessio.openlauncher.util.OutlineGlyph
import io.github.bonfiglioalessio.openlauncher.util.renderOutlineGlyphBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CellShape = RoundedCornerShape(12.dp)

/**
 * Lets the user pick the icon shown for [app]: the icon pack default, the app's own icon,
 * a built-in outline glyph or, when an external icon pack is active, any of its drawables.
 * [iconPackKey] is the active pack ([BUILTIN_OUTLINE_ICON_PACK], a package name or null).
 */
@Composable
fun ChangeIconSheet(
    app: AppInfo,
    iconPackKey: String?,
    onPick: (AppIconOverride?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val current = remember(app.iconOverrideId) { AppIconOverride.parse(app.iconOverrideId) }
    val externalPack = iconPackKey?.takeIf { it != BUILTIN_OUTLINE_ICON_PACK }
    val packLabel = remember(externalPack) {
        externalPack?.let { pkg ->
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
        }
    }
    val packDrawables by produceState(emptyList<String>(), externalPack) {
        value = externalPack?.let { IconPackManager.listPackDrawables(context, it) }.orEmpty()
    }
    val suggested by produceState<String?>(null, externalPack, app.appKey) {
        value = externalPack?.let { pkg ->
            IconPackManager.loadIconPack(context, pkg)?.drawableNameFor(app.packageName, app.activityClassName)
        }
    }
    var query by remember { mutableStateOf("") }
    val filteredDrawables = remember(packDrawables, suggested, query) {
        val needle = query.trim().lowercase().replace(' ', '_')
        val matches = if (needle.isEmpty()) packDrawables else packDrawables.filter { needle in it.lowercase() }
        val first = suggested?.takeIf { it in matches }
        if (first == null) matches else listOf(first) + (matches - first)
    }

    val pick: (AppIconOverride?) -> Unit = { choice ->
        onPick(choice)
        onDismiss()
    }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.8f).dp

    NiagaraBottomSheet(onDismiss = onDismiss) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 60.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 4.dp)) {
                    Text(
                        text = stringResource(R.string.change_icon_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = SheetInk,
                    )
                    Text(
                        text = app.appLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SheetInk.copy(alpha = 0.6f),
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                IconChoiceRow(
                    title = stringResource(R.string.change_icon_default),
                    subtitle = stringResource(R.string.change_icon_default_desc),
                    selected = current == null,
                    onClick = { pick(null) },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                IconChoiceRow(
                    title = stringResource(R.string.change_icon_original),
                    selected = current == AppIconOverride.Original,
                    onClick = { pick(AppIconOverride.Original) },
                )
            }

            if (externalPack != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SectionTitle(packLabel ?: externalPack)
                        SearchField(query = query, onQueryChange = { query = it })
                    }
                }
                items(filteredDrawables, key = { "pack:$it" }) { name ->
                    val choice = AppIconOverride.Pack(externalPack, name)
                    IconCell(
                        selected = current == choice,
                        onClick = { pick(choice) },
                        loader = { sizePx, densityDpi ->
                            IconPackManager.loadPackDrawable(context.packageManager, externalPack, name, densityDpi)
                                ?.toBitmap(sizePx, sizePx)
                                ?.asImageBitmap()
                        },
                        invertInLightSheet = false,
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle(stringResource(R.string.change_icon_outline))
            }
            items(OutlineGlyph.entries, key = { "outline:${it.name}" }) { glyph ->
                val choice = AppIconOverride.Outline(glyph)
                IconCell(
                    selected = current == choice,
                    onClick = { pick(choice) },
                    loader = { sizePx, _ -> renderOutlineGlyphBitmap(glyph, sizePx).asImageBitmap() },
                    invertInLightSheet = true,
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun IconChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CellShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = SheetInk,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SheetInk.copy(alpha = 0.62f),
                )
            }
        }
        Text(text = if (selected) "✓" else "", style = MaterialTheme.typography.bodyLarge, color = SheetInk)
        Spacer(modifier = Modifier.width(8.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = SheetInk.copy(alpha = 0.72f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(shape)
            .border(1.dp, SheetInk.copy(alpha = 0.14f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (query.isEmpty()) {
            Text(
                text = stringResource(R.string.change_icon_search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = SheetInk.copy(alpha = 0.45f),
            )
        }
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = SheetInk),
            cursorBrush = SolidColor(SheetInk),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun IconCell(
    selected: Boolean,
    onClick: () -> Unit,
    loader: (sizePx: Int, densityDpi: Int) -> ImageBitmap?,
    invertInLightSheet: Boolean,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx() }
    val densityDpi = context.resources.displayMetrics.densityDpi
    val bitmap by produceState<ImageBitmap?>(null, sizePx) {
        value = withContext(Dispatchers.IO) { runCatching { loader(sizePx, densityDpi) }.getOrNull() }
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(CellShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) SheetInk else SheetInk.copy(alpha = 0.1f),
                shape = CellShape,
            )
            .background(Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                colorFilter = if (invertInLightSheet && LocalInvertOutlineIcons.current) InvertRgbColorFilter else null,
            )
        }
    }
}
