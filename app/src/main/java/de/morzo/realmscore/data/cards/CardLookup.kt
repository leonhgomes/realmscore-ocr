package de.morzo.realmscore.data.cards

import android.content.Context
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.JokerType
import de.morzo.realmscore.domain.model.Suit
import de.morzo.realmscore.domain.model.matchesNameQuery
import de.morzo.realmscore.domain.scoring.joker.JokerTargets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

/** [openAsset] opens a file by its path below `assets/`; unit tests pass their own to run without Android. */
class CardLookup(private val openAsset: (path: String) -> InputStream) {

    constructor(context: Context) : this({ path -> context.assets.open(path) })

    /** Base game (53 cards) plus the two promo cards (Jester, Phoenix), sorted. */
    private val baseCards: List<CardDefinition> by lazy {
        (
            loadFromAssets(ASSET_PATH, ASSET_PATH_EN, ASSET_PATH_PT) +
                loadFromAssets(PROMO_ASSET_PATH, PROMO_ASSET_PATH_EN, PROMO_ASSET_PATH_PT)
            ).map { it.first }.sortedForPicker()
    }

    /**
     * Expansion "Der verfluchte Schatz" part 2 (Phase 30): 15 new cards + 8 replacements, each paired
     * with the base-game key it replaces (null for genuinely new cards).
     */
    private val expansionEntries: List<Pair<CardDefinition, String?>> by lazy {
        loadFromAssets(EXPANSION_ASSET_PATH, EXPANSION_ASSET_PATH_EN, EXPANSION_ASSET_PATH_PT)
    }

    /** Pool for a game with the new suits: base minus the replaced cards plus the expansion, sorted after merging. */
    private val newSuitsCards: List<CardDefinition> by lazy {
        val replaced = expansionEntries.mapNotNull { it.second }.toSet()
        (baseCards.filter { it.key !in replaced } + expansionEntries.map { it.first }).sortedForPicker()
    }

    /**
     * Every card ever known (base + expansion). Key lookups always resolve against this so hands of
     * old / other-mode games stay readable and scorable regardless of the current game's pool.
     */
    private val byKey: Map<String, CardDefinition> by lazy {
        (baseCards + expansionEntries.map { it.first }).associateBy { it.key }
    }

    /** The base-game pool. Callers that know the game's mode use [cardsFor]. */
    fun getAll(): List<CardDefinition> = baseCards

    /** The card pool of a game: the base game, or — with the expansion's new suits — the merged 70-card pool. */
    fun cardsFor(newSuits: Boolean): List<CardDefinition> = if (newSuits) newSuitsCards else baseCards

    /**
     * [card] as it exists in the pool of [cardsFor]: itself, its base or expansion edition for the
     * cards both have, or null for a card that only exists in the expansion.
     */
    fun editionFor(card: CardDefinition, newSuits: Boolean): CardDefinition? {
        val pool = cardsFor(newSuits)
        if (card in pool) return card
        val counterpart = expansionEntries.firstNotNullOfOrNull { (expansionCard, replacedKey) ->
            when (card.key) {
                expansionCard.key -> replacedKey
                replacedKey -> expansionCard.key
                else -> null
            }
        }
        return pool.firstOrNull { it.key == counterpart }
    }

    /** Base + expansion cards, for callers that must know every card of both pools. */
    fun getEveryCard(): List<CardDefinition> = byKey.values.toList()

    fun getByKey(key: String): CardDefinition? = byKey[key]

    fun search(query: String, newSuits: Boolean = false): List<CardDefinition> {
        val cards = cardsFor(newSuits)
        if (query.isBlank()) return cards
        return cards.filter { it.matchesNameQuery(query) }
    }

    fun filterBySuits(suits: Set<Suit>, newSuits: Boolean = false): List<CardDefinition> {
        val cards = cardsFor(newSuits)
        if (suits.isEmpty()) return cards
        return cards.filter { it.suit in suits }
    }

    /**
     * Cards the given Necromancer is allowed to pull from the discard pile: Armies, Wizards, Leaders
     * or Beasts (official rule; the expansion Necromancer also Undead), minus the given keys. The
     * pool follows the Necromancer's own edition (an expansion Necromancer only exists in a
     * new-suits game).
     */
    fun getNecromancerEligibleCards(
        excludeKeys: Set<String> = emptySet(),
        necromancerKey: String = BASE_NECROMANCER_KEY,
    ): List<CardDefinition> {
        val suits = JokerTargets.necromancerSuits(necromancerKey)
        return cardsFor(JokerTargets.isExpansion(necromancerKey))
            .filter { it.suit in suits && it.key !in excludeKeys }
    }

    /**
     * Candidate cards the Necromancer may pull, given the current hand.
     *
     * Phase 17.1: the discard pile is not scanned, so we offer the full eligible set (minus the cards
     * already in hand). The [discardScanned]/[discardKeys] parameters are the Phase-20 hook: when the
     * middle is scanned, the list narrows to the captured cards.
     */
    fun getNecromancerCandidates(
        handKeys: Set<String>,
        discardScanned: Boolean = false,
        discardKeys: Set<String> = emptySet(),
        necromancerKey: String = BASE_NECROMANCER_KEY,
    ): List<CardDefinition> {
        val eligible = getNecromancerEligibleCards(excludeKeys = handKeys, necromancerKey = necromancerKey)
        return if (discardScanned) eligible.filter { it.key in discardKeys } else eligible
    }

    private fun loadFromAssets(
        path: String,
        pathEn: String,
        pathPt: String,
    ): List<Pair<CardDefinition, String?>> {
        val file = json.decodeFromString<CardDataFile>(readAsset(path))
        val overrides = loadEnOverrides(pathEn)
        val overridesPt = loadPtOverrides(pathPt)
        return file.cards.map { dto ->
            val override = overrides[dto.key]
            dto.toDomain(
                nameEn = override?.nameEn,
                ruleTextEn = override?.ruleTextEn,
                namePt = overridesPt[dto.key]?.namePt?.trim()?.ifEmpty { null },
                ruleTextPt = overridesPt[dto.key]?.ruleTextPt?.trim()?.ifEmpty { null },
            ) to dto.replaces
        }
    }

    // Sort by suit, then alphabetically by German name. Every consumer (CardPicker, Sandbox,
    // Necromancer candidates, …) reads these lists, so they all inherit the ordering. Applied AFTER
    // merging base + expansion so expansion cards sit inside their suit, not at the end.
    private fun List<CardDefinition>.sortedForPicker(): List<CardDefinition> =
        sortedWith(compareBy({ it.suit.ordinal }, { it.nameDe.lowercase() }))

    /**
     * Loads an optional English override file (Phase 19). Missing file or unreadable entries are
     * tolerated: cards then simply fall back to their German text.
     */
    private fun loadEnOverrides(path: String): Map<String, CardEnOverrideDto> = runCatching {
        json.decodeFromString<CardEnDataFile>(readAsset(path)).cards.associateBy { it.key }
    }.getOrDefault(emptyMap())

    /**
     * Loads an optional Brazilian Portuguese override file. Like the English one it may be missing.
     * The caller treats blank texts as absent, so a half-filled file never matches an empty string.
     */
    private fun loadPtOverrides(path: String): Map<String, CardPtOverrideDto> = runCatching {
        json.decodeFromString<CardPtDataFile>(readAsset(path)).cards.associateBy { it.key }
    }.getOrDefault(emptyMap())

    private fun readAsset(path: String): String =
        openAsset(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    companion object {
        private const val ASSET_PATH = "cards/base_game.json"
        private const val ASSET_PATH_EN = "cards/base_game_en.json"
        private const val ASSET_PATH_PT = "cards/base_game_pt.json"
        private const val PROMO_ASSET_PATH = "cards/promo.json"
        private const val PROMO_ASSET_PATH_EN = "cards/promo_en.json"
        private const val PROMO_ASSET_PATH_PT = "cards/promo_pt.json"
        private const val EXPANSION_ASSET_PATH = "cards/expansion_cursed_hoard.json"
        private const val EXPANSION_ASSET_PATH_EN = "cards/expansion_cursed_hoard_en.json"
        private const val EXPANSION_ASSET_PATH_PT = "cards/expansion_cursed_hoard_pt.json"
        private const val BASE_NECROMANCER_KEY = "necromancer"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class CardDataFile(
    val version: Int,
    val cards: List<CardDto>,
)

@Serializable
private data class CardDto(
    val key: String,
    val nameDe: String,
    val suit: String,
    val baseStrength: Int,
    val ruleTextDe: String,
    val isJoker: Boolean = false,
    val jokerType: String? = null,
    /** Phase 30: base-game card this expansion card replaces in a new-suits game. */
    val replaces: String? = null,
    val extraSuits: List<String> = emptyList(),
    val keepsSuitsWhenBlanked: Boolean = false,
) {
    fun toDomain(
        nameEn: String? = null,
        ruleTextEn: String? = null,
        namePt: String? = null,
        ruleTextPt: String? = null,
    ): CardDefinition = CardDefinition(
        key = key,
        nameDe = nameDe,
        suit = Suit.valueOf(suit),
        baseStrength = baseStrength,
        ruleTextDe = ruleTextDe,
        isJoker = isJoker,
        jokerType = jokerType?.let(JokerType::valueOf),
        nameEn = nameEn,
        ruleTextEn = ruleTextEn,
        namePt = namePt,
        ruleTextPt = ruleTextPt,
        extraSuits = extraSuits.map(Suit::valueOf).toSet(),
        keepsSuitsWhenBlanked = keepsSuitsWhenBlanked,
    )
}

@Serializable
private data class CardEnDataFile(
    val version: Int = 1,
    val cards: List<CardEnOverrideDto> = emptyList(),
)

@Serializable
private data class CardEnOverrideDto(
    val key: String,
    val nameEn: String,
    val ruleTextEn: String,
)

@Serializable
private data class CardPtDataFile(
    val version: Int = 1,
    val cards: List<CardPtOverrideDto> = emptyList(),
)

@Serializable
private data class CardPtOverrideDto(
    val key: String,
    val namePt: String,
    val ruleTextPt: String? = null,
)
