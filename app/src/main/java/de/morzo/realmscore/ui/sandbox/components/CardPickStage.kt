package de.morzo.realmscore.ui.sandbox.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.morzo.realmscore.R
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.ui.components.CardPickerContent
import de.morzo.realmscore.ui.handentry.OverlappingHandStack
import de.morzo.realmscore.ui.sandbox.CardSlot

/**
 * Picks a hand card by card: the fan of the cards so far above the list of all cards. Each choice fills
 * the next slot; tapping a card in the fan makes the next choice replace it.
 */
@Composable
fun CardPickStage(
    /** The hand, with one empty slot at the end. */
    slots: List<CardSlot>,
    /** The fan keeps this many places free, so it does not spread anew with every card. */
    usualHandSize: Int,
    allCards: List<CardDefinition>,
    showSearch: Boolean,
    onOpenCamera: () -> Unit,
    onCardChosen: (slotIndex: Int, card: CardDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickTarget by rememberSaveable { mutableStateOf<Int?>(null) }
    val targetSlot = pickTarget ?: slots.indexOfFirst { it is CardSlot.Empty }
    val targetCard = (slots.getOrNull(targetSlot) as? CardSlot.Filled)?.card
    val placedKeys = slots.mapNotNull { (it as? CardSlot.Filled)?.card?.key }.toSet()

    Column(modifier) {
        Button(onClick = onOpenCamera, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.camera_scan_title))
        }
        Spacer(Modifier.height(12.dp))
        OverlappingHandStack(
            slots = slots + List((usualHandSize - slots.size).coerceAtLeast(0)) { CardSlot.Empty },
            currentSlot = targetSlot,
            onSlotTap = { idx -> pickTarget = idx },
        )
        Spacer(Modifier.height(16.dp))
        CardPickerContent(
            allCards = allCards,
            excludedKeys = if (targetCard != null) placedKeys - targetCard.key else placedKeys,
            highlightedKey = targetCard?.key,
            showSearch = showSearch,
            onCardChosen = { card ->
                if (targetSlot >= 0) onCardChosen(targetSlot, card)
                pickTarget = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    }
}
