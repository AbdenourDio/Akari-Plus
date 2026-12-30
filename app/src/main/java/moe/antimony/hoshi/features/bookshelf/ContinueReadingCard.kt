package moe.antimony.hoshi.features.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.antimony.hoshi.R
import moe.antimony.hoshi.epub.BookEntry
import moe.antimony.hoshi.ui.HoshiEmptyState
import moe.antimony.hoshi.ui.theme.HoshiBookFont
import moe.antimony.hoshi.ui.theme.LocalHoshiEInkMode
import moe.antimony.hoshi.ui.theme.hoshiAccent
import moe.antimony.hoshi.ui.theme.hoshiCardBorder
import moe.antimony.hoshi.ui.theme.hoshiSurfaces

/** The book to continue. Cloud-only books are skipped: opening one starts a download, not reading. */
internal fun continueReadingBook(reading: BookshelfSectionModel?): BookEntry? =
    reading?.books?.filter { it.metadata.epub != null }?.maxByOrNull { it.metadata.lastAccess }

@Composable
internal fun ContinueReadingCard(
    entry: BookEntry,
    progress: Double,
    coverSource: BookCoverSource?,
    coverMode: BookshelfCoverMode,
    enabled: Boolean,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val flights = LocalCoverFlights.current
    val position = remember { CoverPosition() }
    val open = {
        flights?.prepare(entry.metadata.id, coverSource.takeIf { coverMode == BookshelfCoverMode.Show }, position.bounds())
        onOpen()
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = hoshiSurfaces.group,
        contentColor = hoshiSurfaces.content,
        border = hoshiCardBorder(),
    ) {
        Row(
            Modifier.combinedClickable(enabled = enabled, onClick = open, onLongClick = onLongPress).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCoverCard(
                bookId = entry.metadata.id,
                title = entry.displayTitle,
                author = entry.metadata.author,
                coverSource = coverSource,
                coverMode = coverMode,
                modifier = Modifier.width(92.dp).then(position.modifier),
                neutralFallback = true,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.bookshelf_continue_reading),
                    style = MaterialTheme.typography.labelLarge,
                    color = hoshiAccent.ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    entry.displayTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = HoshiBookFont),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.metadata.author?.takeIf { it.isNotBlank() }?.let { author ->
                    Text(
                        author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = hoshiSurfaces.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldProgressBar(progress, Modifier.weight(1f))
                    Text(
                        bookshelfProgressText(progress, wholePercent = true),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = hoshiSurfaces.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GoldProgressBar(progress: Double, modifier: Modifier = Modifier) {
    val ink = LocalHoshiEInkMode.current
    val track = if (ink) {
        Modifier.background(hoshiSurfaces.group).border(1.dp, hoshiSurfaces.outline, CircleShape)
    } else Modifier.background(hoshiSurfaces.divider)
    Box(modifier.height(5.dp).clip(CircleShape).then(track)) {
        val fraction = progress.coerceIn(0.0, 1.0).toFloat()
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction).height(5.dp).clip(CircleShape).background(hoshiAccent.fill))
        }
    }
}

@Composable
internal fun EmptyBooksView(
    onImport: () -> Unit,
    onOpenSync: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    HoshiEmptyState(
        title = stringResource(R.string.bookshelf_empty_title),
        message = stringResource(R.string.bookshelf_empty_message),
        modifier = modifier,
    ) {
        Button(
            onClick = onImport,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = hoshiAccent.fill, contentColor = hoshiAccent.onFill),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.bookshelf_import_epub)) }
        OutlinedButton(
            onClick = onOpenSync,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.bookshelf_empty_restore)) }
    }
}
