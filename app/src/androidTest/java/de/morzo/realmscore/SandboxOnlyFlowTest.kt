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
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.morzo.realmscore.domain.model.displayName
import de.morzo.realmscore.ui.MainActivity
import de.morzo.realmscore.ui.nav.SANDBOX_ONLY
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The app reduced to the round table and Options ([SANDBOX_ONLY]). */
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
    fun opens_at_the_round_table_without_onboarding_or_tabs() {
        assertTableShown()
        listOf(R.string.onboarding_headline, R.string.tab_home, R.string.tab_game, R.string.tab_history, R.string.tab_stats)
            .forEach { composeRule.onAllNodesWithText(str(it)).assertCountEquals(0) }
    }

    @Test
    fun options_keep_what_the_table_uses_and_drop_the_game_settings() {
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
        assertTableShown()
    }

    @Test
    fun double_tap_on_back_stays_on_the_table() {
        tapIcon(R.string.tab_settings)
        composeRule.onNodeWithContentDescription(str(R.string.action_back))
            .performSemanticsAction(SemanticsActions.OnClick) { click -> click(); click() }
        assertTableShown()
    }

    @Test
    fun two_players_picked_by_hand_reach_the_scoreboard_and_a_new_game_clears_it() {
        repeat(2) { tapIcon(R.string.table_fewer_players) }
        pickHand(player = 1, cardKey = "elven_archers")
        pickHand(player = 2, cardKey = "king")
        tapIcon(R.string.tab_settings)
        pressBack()
        // Every hand is in, only the discard pile is left.
        composeRule.onNodeWithText(str(R.string.table_next, str(R.string.table_discard))).assertIsDisplayed()
        tapButton(R.string.table_scoreboard)
        composeRule.onNodeWithContentDescription(str(R.string.table_winner)).assertIsDisplayed()

        tapButton(R.string.table_new_game)
        composeRule.onAllNodesWithText(str(R.string.table_no_cards)).assertCountEquals(3)
        composeRule.onNodeWithText(str(R.string.table_undo)).performClick()
        composeRule.onNodeWithContentDescription(str(R.string.table_winner)).assertIsDisplayed()
    }

    @Test
    fun a_card_in_two_hands_is_reported_to_both() {
        pickHand(player = 1, cardKey = "king")
        pickHand(player = 2, cardKey = "king")
        val warning = str(
            R.string.table_duplicate,
            cardName("king"),
            "${str(R.string.table_player_default, 1)}, ${str(R.string.table_player_default, 2)}",
        )
        composeRule.onNodeWithText(warning).assertIsDisplayed()
        tapButton(R.string.table_scoreboard)
        composeRule.onNodeWithText(warning).assertIsDisplayed()
    }

    @Test
    fun a_player_name_survives_a_new_start() {
        composeRule.onAllNodesWithText(str(R.string.table_player_default, 1)).onFirst().performClick()
        tapIcon(R.string.table_rename_player)
        composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
        composeRule.onNodeWithText(str(R.string.action_save)).performClick()
        composeRule.onAllNodesWithText("Ana").onFirst().assertIsDisplayed()
        composeRule.waitUntil(5_000) {
            runBlocking { container.settingsRepository.tableSetup.first() }.names.firstOrNull() == "Ana"
        }
    }

    private fun pickHand(player: Int, cardKey: String) {
        composeRule.onAllNodesWithText(str(R.string.table_player_default, player)).onFirst().performClick()
        composeRule.onNodeWithText(str(R.string.camera_scan_manual)).performClick()
        pickCard(cardName(cardKey))
        composeRule.onNodeWithText(str(R.string.sandbox_show_points)).performClick()
        composeRule.onAllNodesWithText(cardName(cardKey)).onFirst().assertIsDisplayed()
    }

    private fun cardName(key: String): String =
        container.cardLookup.getByKey(key)!!.displayName(composeRule.activity.resources.configuration.locales[0])

    /** The button at the bottom; the same word may also be a tab or the title. */
    private fun tapButton(text: Int) {
        composeRule.onAllNodesWithText(str(text)).onLast().performClick()
        composeRule.waitForIdle()
    }

    /** Through the search, because the order of the list depends on the language. */
    private fun pickCard(name: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(name)
        composeRule.onNode(hasText(name) and !hasSetTextAction()).performClick()
    }

    private fun assertTableShown() {
        composeRule.onAllNodesWithText(str(R.string.table_scoreboard)).onFirst().assertIsDisplayed()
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

    private fun str(id: Int, vararg args: Any): String = composeRule.activity.getString(id, *args)
}
