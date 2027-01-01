package de.morzo.realmscore.data.ocr

import kotlin.math.roundToInt

/** A part of a camera frame, in pixels of the upright frame. */
data class FrameCrop(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * The part of an upright camera frame that a preview of [viewWidth] x [viewHeight] shows when it fills
 * its view and cuts off the overhang evenly (`PreviewView`'s default). Only valid while the frame and
 * the preview share the aspect ratio. Reading just this part keeps cards the user can't see out of the
 * list, and makes a position in the crop a position in the view.
 */
fun visibleCrop(frameWidth: Int, frameHeight: Int, viewWidth: Int, viewHeight: Int): FrameCrop {
    if (viewWidth <= 0 || viewHeight <= 0) return FrameCrop(0, 0, frameWidth, frameHeight)
    val scale = maxOf(viewWidth.toFloat() / frameWidth, viewHeight.toFloat() / frameHeight)
    val width = (viewWidth / scale).roundToInt().coerceIn(1, frameWidth)
    val height = (viewHeight / scale).roundToInt().coerceIn(1, frameHeight)
    return FrameCrop((frameWidth - width) / 2, (frameHeight - height) / 2, width, height)
}
