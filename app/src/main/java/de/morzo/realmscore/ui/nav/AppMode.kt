package de.morzo.realmscore.ui.nav

/**
 * Reduces the app to the round table (ui/table) plus Options: it opens there directly, without
 * onboarding, and the single-hand Sandbox, the game flow, history, statistics and every option that
 * only matters to games stay out of reach.
 *
 * All of that is hidden, not deleted. Set this to false to get the full app back. Playing together
 * over Bluetooth also needs its permissions back in AndroidManifest.xml (see the note there).
 */
const val SANDBOX_ONLY = true

/**
 * Takes comparing two hands and the favorites (saving a hand, the list) out of the Sandbox.
 *
 * The round table never offers them; this covers the single-hand Sandbox.
 *
 * Also only hidden: the code stays and saved favorites stay in the database. Set this to false to get
 * both back in the Sandbox; the full app ([SANDBOX_ONLY] off) always has them.
 */
const val HIDE_COMPARE_AND_FAVORITES = SANDBOX_ONLY
