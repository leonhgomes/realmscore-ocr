package de.morzo.realmscore.ui.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.morzo.realmscore.R

/**
 * Puts the [controls] of the camera next to its [image], never on it, so that no card or card name is
 * hidden: in a bar below while the phone is upright, in a column on the right while it lies on its side.
 */
@Composable
internal fun CameraScanLayout(
    controls: @Composable (sideways: Boolean, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    image: @Composable (modifier: Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                image(Modifier.weight(1f).fillMaxHeight().clipToBounds())
                controls(true, Modifier.width(SIDE_COLUMN_WIDTH).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                image(Modifier.weight(1f).fillMaxWidth().clipToBounds())
                controls(false, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Hint, shutter, flash and manual entry. Once cards are recognised, the button with [useText] takes the
 * place of the [hint]; that place keeps its size, or the image and with it the read area would jump.
 */
@Composable
internal fun CameraScanControls(
    sideways: Boolean,
    hint: String,
    /** Null while nothing is recognised. */
    useText: String?,
    flashOn: Boolean,
    onUse: () -> Unit,
    onCapture: () -> Unit,
    onToggleFlash: () -> Unit,
    onManual: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = modifier.background(MaterialTheme.colorScheme.surface)
    if (sideways) {
        Column(
            modifier = background.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                HintOrUse(hint, useText, onUse, Modifier.verticalScroll(rememberScrollState()))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShutterButton(onCapture)
                FlashButton(flashOn, onToggleFlash)
            }
            ManualButton(onManual)
        }
    } else {
        Column(
            modifier = background.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HintOrUse(hint, useText, onUse, Modifier.fillMaxWidth().heightIn(min = 48.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ManualButton(onManual) }
                ShutterButton(onCapture)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    FlashButton(flashOn, onToggleFlash)
                }
            }
        }
    }
}

@Composable
private fun HintOrUse(hint: String, useText: String?, onUse: () -> Unit, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            // Still laid out behind the button, to keep the place its size.
            modifier = if (useText == null) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        )
        if (useText != null) {
            Button(onClick = onUse) { Text(useText, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun ShutterButton(onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Filled.CameraAlt,
            contentDescription = stringResource(R.string.camera_scan_capture),
        )
    }
}

@Composable
private fun FlashButton(flashOn: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (flashOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
            contentDescription = stringResource(R.string.camera_scan_flash),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ManualButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.camera_scan_manual), textAlign = TextAlign.Center)
    }
}

private val SIDE_COLUMN_WIDTH = 176.dp
