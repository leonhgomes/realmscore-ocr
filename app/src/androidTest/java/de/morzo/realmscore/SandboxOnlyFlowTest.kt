package de.morzo.realmscore

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.morzo.realmscore.domain.model.FavoriteCard
import de.morzo.realmscore.domain.model.displayName
import de.morzo.realmscore.ui.MainActivity
import de.morzo.realmscore.ui.nav.HIDE_COMPARE_AND_FAVORITES
import de.morzo.realmscore.ui.nav.SANDBOX_ONLY
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The app reduced to Sandbox and Options ([SANDBOX_ONLY]). */
@RunWith(AndroidJUnit4::class)
class SandboxOnlyFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val container by lazy { (ctx as FantasyRealmsApp).container }

    @Before
    fun resetAppState() = runBlocking {
        assumeTrue(SANDBOX_ONLY)
        container.resetUseCase.resetApp()
    }

    @Test
    fun opens_in_the_sandbox_without_onboarding_or_tabs() {
        assertSandboxShown()
        listOf(R.string.onboarding_headline, R.string.tab_home, R.string.tab_game, R.string.tab_history, R.string.tab_stats)
            .forEach { composeRule.onAllNodesWithText(str(it)).assertCountEquals(0) }
    }

    @Test
    fun options_keep_what_the_sandbox_uses_and_drop_the_game_settings() {
        tapIcon(R.string.tab_settings)
        listOf(
            R.string.settings_picker_search_enabled,
            R.string.settings_language,
            R.string.settings_theme_mode,
            R.string.settings_reset_app,
        ).forEach { scrollToText(str(it)) }
        listOf(R.string.settings_profile, R.string.settings_export_backup, R.string.settings_default_round_count)
            .forEach { composeRule.onAllNodesWithText(str(it)).assertCountEquals(0) }

        scrollToText("Scanner-Test")
        composeRule.onNodeWithText("Scanner-Test").performClick()
        composeRule.onNodeWithText("Scanner-Test (Debug)").assertIsDisplayed()
        pressBack()
        pressBack()
        assertSandboxShown()
    }

    @Test
    fun double_tap_on_back_stays_in_the_sandbox() {
        val screens = listOfNotNull(
            R.string.tab_settings,
            R.string.sandbox_favorites_title.takeUnless { HIDE_COMPARE_AND_FAVORITES },
        )
        for (screen in screens) {
            tapIcon(screen)
            composeRule.onNodeWithContentDescription(str(R.string.action_back))
                .performSemanticsAction(SemanticsActions.OnClick) { click -> click(); click() }
            assertSandboxShown()
        }
    }

    @Test
    fun hand_survives_options_and_compare_always_shows_the_current_hand() {
        assumeFalse(HIDE_COMPARE_AND_FAVORITES)
        runBlocking { container.sandboxFavoriteRepository.save(HAND.toCards(), "First") }
        val forest = container.cardLookup.getByKey("forest")!!.displayName(composeRule.activity.resources.configuration.locales[0])

        openFavorite("First")
        tapIcon(R.string.tab_settings)
        pressBack()
        composeRule.onNodeWithText("First").assertIsDisplayed()

        openCompare()
        composeRule.onAllNodesWithText(forest).assertCountEquals(1)
        pressBack()

        composeRule.onAllNodesWithText(forest).onFirst().performClick()
        composeRule.onNodeWithText(str(R.string.sandbox_remove_card)).performClick()
        openCompare()
        composeRule.onAllNodesWithText(forest).assertCountEquals(0)
        pressBack()
        composeRule.onNodeWithText(str(R.string.sandbox_compare_hand)).assertIsDisplayed()
    }

    @Test
    fun hand_picked_by_hand_reaches_the_points_and_survives_options() {
        val archers = container.cardLookup.getByKey("elven_archers")!!
            .displayName(composeRule.activity.resources.configuration.locales[0])
        composeRule.onAllNodesWithText(str(R.string.sandbox_show_points)).assertCountEquals(0)
        pickCard(archers)
        tapIcon(R.string.tab_settings)
        pressBack()
        composeRule.onNodeWithText(str(R.string.sandbox_show_points)).performClick()
        composeRule.onNodeWithText(str(R.string.sandbox_reset_hand)).assertIsDisplayed()
        composeRule.onAllNodesWithText(archers).onFirst().assertIsDisplayed()
    }

    @Test
    fun compare_and_favorites_are_hidden_while_picking_and_with_the_points() {
        assumeTrue(HIDE_COMPARE_AND_FAVORITES)
        val archers = container.cardLookup.getByKey("elven_archers")!!
            .displayName(composeRule.activity.resources.configuration.locales[0])
        composeRule.onAllNodesWithContentDescription(str(R.string.sandbox_favorites_title)).assertCountEquals(0)

        pickCard(archers)
        composeRule.onNodeWithText(str(R.string.sandbox_show_points)).performClick()
        composeRule.onNodeWithText(str(R.string.sandbox_reset_hand)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.sandbox_compare_hand)).assertCountEquals(0)
        listOf(R.string.sandbox_favorites_title, R.string.sandbox_mark_favorite, R.string.sandbox_unmark_favorite)
            .forEach { composeRule.onAllNodesWithContentDescription(str(it)).assertCountEquals(0) }
    }

    /** Through the search, because the order of the list depends on the language. */
    private fun pickCard(name: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(name)
        composeRule.onNode(hasText(name) and !hasSetTextAction()).performClick()
    }

    private fun openCompare() {
        composeRule.onNodeWithText(str(R.string.sandbox_compare_hand)).performClick()
        composeRule.onNodeWithText(str(R.string.multihand_title)).assertIsDisplayed()
    }

    private fun openFavorite(name: String) {
        tapIcon(R.string.sandbox_favorites_title)
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(name).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(str(R.string.sandbox_compare_hand)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(name).assertIsDisplayed()
    }

    private fun assertSandboxShown() {
        composeRule.onNodeWithText(str(R.string.sandbox_title)).assertIsDisplayed()
    }

    private fun tapIcon(description: Int) {
        composeRule.onNodeWithContentDescription(str(description)).performClick()
        composeRule.waitForIdle()
    }

    private fun scrollToText(text: String) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun str(id: Int): String = composeRule.activity.getString(id)

    private fun List<String>.toCards() = mapIndexed { index, key -> FavoriteCard(index, key, null, null) }

    private companion object {
        val HAND = listOf("knights", "king", "queen", "rangers", "warhorse", "dragon", "forest")
    }
}
