package de.morzo.realmscore.ui.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.morzo.realmscore.R

/**
 * Whether the camera puts its controls beside the image. A screen that gives [CameraScanScreen] a title
 * then leaves out its own top bar: the title stands in the side column and the image gets the height.
 */
@Composable
@ReadOnlyComposable
fun cameraIsSideways(): Boolean = with(LocalConfiguration.current) { screenWidthDp > screenHeightDp }

/**
 * Puts the [controls] of the camera next to its [image], never on it, so that no card or card name is
 * hidden: in a bar below while the phone is upright, in a column on the right while it lies [sideways].
 */
@Composable
internal fun CameraScanLayout(
    sideways: Boolean,
    controls: @Composable (modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    image: @Composable (modifier: Modifier) -> Unit,
) {
    val background = modifier.fillMaxSize().background(Color.Black)
    if (sideways) {
        Row(background) {
            image(Modifier.weight(1f).fillMaxHeight().clipToBounds())
            controls(Modifier.width(SIDE_COLUMN_WIDTH).fillMaxHeight())
        }
    } else {
        Column(background) {
            image(Modifier.weight(1f).fillMaxWidth().clipToBounds())
            controls(Modifier.fillMaxWidth())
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
    /** Shown in the side column only, with a close button if [onClose] is given. */
    title: String? = null,
    onClose: (() -> Unit)? = null,
) {
    val background = modifier.background(MaterialTheme.colorScheme.surface)
    if (sideways) {
        Column(
            modifier = background.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (title != null) SideTitle(title, onClose)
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
private fun SideTitle(title: String, onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onClose != null) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Text(
            text = title,
            // Balanced lines, or the number of "Foto: Jogador 1" ends up alone on the second.
            style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
