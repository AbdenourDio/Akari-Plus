package moe.antimony.hoshi.features.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.antimony.hoshi.R
import moe.antimony.hoshi.navigation.MainShellLayoutSpec
import moe.antimony.hoshi.navigation.MainTabHeadingScaffold
import moe.antimony.hoshi.ui.HoshiIcons
import moe.antimony.hoshi.ui.HoshiStarIcon
import moe.antimony.hoshi.ui.theme.LocalHoshiEInkMode
import moe.antimony.hoshi.ui.theme.hoshiAccent
import moe.antimony.hoshi.ui.theme.hoshiCardBorder
import moe.antimony.hoshi.ui.theme.hoshiSurfaces

internal enum class SettingsDestination(@param:StringRes val labelRes: Int) {
    Sync(R.string.sync_title),
    Profiles(R.string.settings_profiles),
    Dictionaries(R.string.settings_dictionaries),
    AiExplanations(R.string.ai_settings_title),
    Anki(R.string.settings_anki),
    WordAudio(R.string.advanced_audio),
    Display(R.string.settings_display),
    Appearance(R.string.settings_appearance),
    Behavior(R.string.settings_behavior),
    Statistics(R.string.reader_statistics),
    Advanced(R.string.settings_advanced),
    Diagnostics(R.string.settings_diagnostics),
    About(R.string.settings_about),
}

internal data class SettingsHomeGroup(@param:StringRes val titleRes: Int, val rows: List<SettingsDestination>)

/** Sync has its own card above these groups. */
internal val settingsGroups = listOf(
    SettingsHomeGroup(
        R.string.settings_group_reading,
        listOf(
            SettingsDestination.Appearance,
            SettingsDestination.Display,
            SettingsDestination.Behavior,
            SettingsDestination.Statistics,
        ),
    ),
    SettingsHomeGroup(
        R.string.settings_group_lookup,
        listOf(
            SettingsDestination.AiExplanations,
            SettingsDestination.Dictionaries,
            SettingsDestination.Anki,
            SettingsDestination.WordAudio,
        ),
    ),
    SettingsHomeGroup(
        R.string.settings_group_app,
        listOf(
            SettingsDestination.Profiles,
            SettingsDestination.Advanced,
            SettingsDestination.Diagnostics,
            SettingsDestination.About,
        ),
    ),
)

@Composable
internal fun SettingsTab(
    onDestination: (SettingsDestination) -> Unit,
    layoutSpec: MainShellLayoutSpec,
    modifier: Modifier = Modifier,
) {
    MainTabHeadingScaffold(
        modifier = modifier,
        title = stringResource(R.string.main_tab_settings),
    ) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = layoutSpec.contentMaxWidthDp.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = layoutSpec.pageHorizontalPaddingDp.dp,
                end = layoutSpec.pageHorizontalPaddingDp.dp,
                top = 8.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item { SyncCard { onDestination(SettingsDestination.Sync) } }
            settingsGroups.forEach { group ->
                item {
                    SettingsSection(title = stringResource(group.titleRes)) {
                        group.rows.forEach { row ->
                            SettingsNavigationRow(
                                label = stringResource(row.labelRes),
                                leadingContent = {
                                    HoshiIconTile(row.icon(), accent = row == SettingsDestination.AiExplanations)
                                },
                                onClick = { onDestination(row) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = hoshiSurfaces.group,
        contentColor = hoshiSurfaces.content,
        border = hoshiCardBorder(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HoshiIconTile(Icons.Rounded.CloudSync, accent = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.settings_sync_card_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_sync_card_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = hoshiSurfaces.muted,
                )
            }
            SettingsNavigationIcon()
        }
    }
}

/** A 36 dp tile behind a row icon. The accent variant marks sync and AI. */
@Composable
internal fun HoshiIconTile(icon: ImageVector, modifier: Modifier = Modifier, accent: Boolean = false) {
    val ink = LocalHoshiEInkMode.current
    val gold = hoshiAccent
    val background = when {
        ink -> hoshiSurfaces.group
        accent -> gold.fill.copy(alpha = 0.2f)
        else -> hoshiSurfaces.nested
    }
    Box(
        modifier.size(36.dp).background(background, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (accent) gold.ink else hoshiSurfaces.content)
    }
}

private fun SettingsDestination.icon(): ImageVector = when (this) {
    SettingsDestination.Sync -> Icons.Rounded.CloudSync
    SettingsDestination.Dictionaries -> Icons.AutoMirrored.Rounded.MenuBook
    SettingsDestination.AiExplanations -> HoshiStarIcon
    SettingsDestination.Anki -> Icons.Rounded.Style
    SettingsDestination.WordAudio -> Icons.AutoMirrored.Rounded.VolumeUp
    SettingsDestination.Profiles -> Icons.Rounded.Person
    SettingsDestination.Display -> Icons.Rounded.Palette
    SettingsDestination.Appearance -> Icons.Rounded.FormatSize
    SettingsDestination.Behavior -> Icons.Rounded.TouchApp
    SettingsDestination.Statistics -> HoshiIcons.Statistics
    SettingsDestination.Advanced -> Icons.Rounded.Build
    SettingsDestination.Diagnostics -> Icons.Rounded.BugReport
    SettingsDestination.About -> Icons.Rounded.Info
}
