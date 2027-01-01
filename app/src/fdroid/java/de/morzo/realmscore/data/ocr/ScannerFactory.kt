package de.morzo.realmscore.data.ocr

import android.content.Context
import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.data.cards.CursedItemLookup

/**
 * Flavour seam (Phase 26): the `fdroid` flavour builds the Tesseract-based scanner. `AppContainer`
 * (in `main`) calls this; the active flavour's implementation is the one compiled in. Tesseract reads only
 * the red card banners, so it finds no cursed items and [cursedItemLookup] stays unused.
 */
object ScannerFactory {
    fun create(context: Context, cardLookup: CardLookup, cursedItemLookup: CursedItemLookup): CardScanner =
        TesseractCardScanner(TesseractManager(context), CardNameMatcher(cardLookup))
}
