package de.morzo.realmscore.ui.sandbox.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.morzo.realmscore.R
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.ui.handentry.CursedItemChips
import de.morzo.realmscore.ui.handentry.signed
import de.morzo.realmscore.ui.sandbox.CardSlot
import de.morzo.realmscore.ui.util.currentLocale

/** "Items: Portal, Spyglass (-21)", or "Items: None". */
@Composable
fun cursedItemsSummary(selected: List<CursedItem>, points: Int): String {
    val locale = currentLocale()
    return stringResource(
        R.string.cursed_items_total,
        if (selected.isEmpty()) {
            stringResource(R.string.cursed_items_none)
        } else {
            "${selected.joinToString(", ") { it.displayName(locale) }} (${signed(points)})"
        },
    )
}

/** The cursed items the player used. Collapsed to one line so the points stay within reach. */
@Composable
fun SandboxCursedItemsSection(
    allItems: List<CursedItem>,
    selected: List<CursedItem>,
    points: Int,
    playerCount: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    usedByOthers: Set<String> = emptySet(),
) {
    CollapsibleSection(
        title = stringResource(R.string.cursed_items_title),
        summary = cursedItemsSummary(selected, points),
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.cursed_items_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CursedItemChips(
            items = allItems,
            selectedKeys = selected.map { it.key }.toSet(),
            playerCount = playerCount,
            onToggle = onToggle,
            usedByOthers = usedByOthers,
        )
    }
}

/**
 * The discard pile, filled from a photo or card by card. The last, empty slot adds a card; tapping a
 * card corrects or removes it. More cards than the rules allow show in the error colour.
 */
@Composable
fun SandboxDiscardSection(
    cards: List<CardDefinition>,
    maxCards: Int,
    expanded: Boolean,
    /** Null keeps the section as it is. */
    onExpandedChange: ((Boolean) -> Unit)?,
    onOpenCamera: () -> Unit,
    onAddCard: () -> Unit,
    onCardTap: (CardDefinition) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CollapsibleSection(
        title = stringResource(R.string.round_summary_discard_title),
        summary = stringResource(R.string.round_summary_discard_count, cards.size),
        summaryColor = if (cards.size > maxCards) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
    ) {
        if (cards.size > maxCards) {
            Text(
                text = stringResource(R.string.sandbox_discard_too_many, maxCards),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onOpenCamera, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.camera_scan_title))
            }
            TextButton(onClick = onClear, enabled = cards.isNotEmpty()) {
                Text(stringResource(R.string.sandbox_discard_clear))
            }
        }
        HandSlotsRow(
            slots = cards.map { CardSlot.Filled(it) } + CardSlot.Empty,
            onSlotTap = { index -> cards.getOrNull(index)?.let(onCardTap) ?: onAddCard() },
        )
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onExpandedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onExpandedChange != null) Modifier.clickable { onExpandedChange(!expanded) } else Modifier)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Text(text = summary, style = MaterialTheme.typography.bodyMedium, color = summaryColor)
                }
                if (onExpandedChange != null) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.sandbox_section_collapse else R.string.sandbox_section_expand,
                        ),
                    )
                }
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { content() }
            }
        }
    }
}
