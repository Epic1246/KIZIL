package com.example.game.boss

import com.example.game.model.AttackCategory
import com.example.game.model.BossPattern
import com.example.game.model.BossType
import com.example.game.model.SwordHitSpec
import com.example.game.model.SwordSwingStyle

interface BossDefinition {
    val id: String
    val bossType: BossType
    val title: String
    val name: String
    val maxHp: Int
    val totalPhases: Int
    val phase2HpThresholdRatio: Float
    val phase3HpThresholdRatio: Float?
    val phase4HpThresholdRatio: Float? get() = null
    val phase5HpThresholdRatio: Float? get() = null
    val openingPatternId: String
    val patterns: List<BossPattern>
}

object BossCatalog {
    val all: List<BossDefinition> = listOf(
        CrimsonRoninBoss,
        WhiteShadowKunoichiBoss,
        MindReaderBoss,
        CelestialAngelBoss,
        CosmicEntityBoss
    )

    fun byType(type: BossType): BossDefinition = when (type) {
        BossType.CRIMSON_RONIN -> CrimsonRoninBoss
        BossType.WHITE_KUNOICHI -> WhiteShadowKunoichiBoss
        BossType.MIND_READER -> MindReaderBoss
        BossType.CELESTIAL_ANGEL -> CelestialAngelBoss
        BossType.COSMIC_ENTITY -> CosmicEntityBoss
    }
}

object CrimsonRoninBoss : BossDefinition {
    override val id: String = "boss_1_crimson_ronin"
    override val bossType: BossType = BossType.CRIMSON_RONIN
    override val title: String = "KIZIL RONİN"
    override val name: String = "KARAN"
    override val maxHp: Int = 1600
    override val totalPhases: Int = 3
    override val phase2HpThresholdRatio: Float = 0.56f
    override val phase3HpThresholdRatio: Float? = 0.18f

    const val ID_OVERHEAD_CLEAVE = "overhead_cleave"
    const val ID_TWIN_CROSS = "twin_cross"
    const val ID_OVERHEAD_THRUST = "overhead_thrust"
    const val ID_TRIPLE_FLURRY = "triple_flurry"
    const val ID_LOW_MIXUP_TRIPLE = "low_mixup_triple"
    const val ID_QUAD_STORM = "quad_crimson_storm"
    const val ID_UNBLOCKABLE_THRUST = "unblockable_thrust"
    const val ID_SKY_LEAP_SLAM = "sky_leap_slam"
    const val ID_ARCANE_BEAM = "arcane_beam"

    override val openingPatternId: String = ID_TWIN_CROSS

    override val patterns: List<BossPattern> = listOf(
        BossPattern(
            id = ID_OVERHEAD_CLEAVE,
            displayName = "Dikey Kesik",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.56f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.30f,
            minPhase = 1,
            weightPhase1 = 1.9f,
            weightPhase2 = 1.1f
        ),
        BossPattern(
            id = ID_TWIN_CROSS,
            displayName = "Çifte Yüksek Kesik",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.52f,
                    activeSec = 0.13f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 38f
                ),
                SwordHitSpec(
                    windupSec = 0.43f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 36f
                )
            ),
            recoverySec = 0.34f,
            minPhase = 1,
            weightPhase1 = 3.0f,
            weightPhase2 = 2.6f
        ),
        BossPattern(
            id = ID_OVERHEAD_THRUST,
            displayName = "Yüksek Kesik ve Saplama",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.13f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 36f
                ),
                SwordHitSpec(
                    windupSec = 0.42f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.34f,
            minPhase = 1,
            weightPhase1 = 2.2f,
            weightPhase2 = 2.0f
        ),
        BossPattern(
            id = ID_TRIPLE_FLURRY,
            displayName = "Üçlü Gök Kesimi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.52f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.40f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.49f,
                    activeSec = 0.15f,
                    damage = 10,
                    style = SwordSwingStyle.HEAVY_FINISHER,
                    lungeDistance = 46f,
                    glintLeadSec = 0.24f
                )
            ),
            recoverySec = 0.38f,
            minPhase = 1,
            weightPhase1 = 2.8f,
            weightPhase2 = 2.8f
        ),
        BossPattern(
            id = ID_LOW_MIXUP_TRIPLE,
            displayName = "Alçak Çelme Üçlüsü",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.41f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.REVERSE_UP,
                    lungeDistance = 30f
                ),
                SwordHitSpec(
                    windupSec = 0.46f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 40f
                )
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 1.0f,
            weightPhase2 = 1.0f
        ),
        BossPattern(
            id = ID_QUAD_STORM,
            displayName = "Dörtlü Kızıl Fırtına",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.48f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.36f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 30f
                ),
                SwordHitSpec(
                    windupSec = 0.36f,
                    activeSec = 0.11f,
                    damage = 10,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.49f,
                    activeSec = 0.15f,
                    damage = 10,
                    style = SwordSwingStyle.HEAVY_FINISHER,
                    lungeDistance = 48f,
                    glintLeadSec = 0.24f
                )
            ),
            recoverySec = 0.38f,
            minPhase = 2,
            weightPhase1 = 0f,
            weightPhase2 = 3.2f
        ),
        BossPattern(
            id = ID_UNBLOCKABLE_THRUST,
            displayName = "Kızıl İnfaz",
            category = AttackCategory.UNBLOCKABLE,
            recoverySec = 0.48f,
            minPhase = 1,
            weightPhase1 = 2.30f,
            weightPhase2 = 3.00f
        ),
        BossPattern(
            id = ID_SKY_LEAP_SLAM,
            displayName = "Gökyüzü Çöküşü",
            category = AttackCategory.JUMP_SHOCKWAVE,
            recoverySec = 0.30f,
            minPhase = 1,
            weightPhase1 = 2.00f,
            weightPhase2 = 2.60f
        ),
        BossPattern(
            id = ID_ARCANE_BEAM,
            displayName = "Kızıl Işın",
            category = AttackCategory.CROUCH_BEAM,
            recoverySec = 0.30f,
            minPhase = 1,
            weightPhase1 = 2.00f,
            weightPhase2 = 2.60f
        )
    )
}

/**
 * Boss 2: Beyaz Gölge — Yukina (Agile White-Clad Kunoichi with Crimson Waist Sash)
 * - Phase 1 (100% -> 60% HP): Nimble solo kunoichi blade flurry & Kanji lotus cleave
 * - Phase 2 (60% -> 18% HP): Splits into 2 flanking clones (left + right pincer attacks with rapid overlapping parries)
 * - Phase 3 (<= 18% HP — truly low HP): Splits into 100 clones for slower overhead leaps & frequent alternating side sprints -> 10s stagger!
 */
object WhiteShadowKunoichiBoss : BossDefinition {
    override val id: String = "boss_2_white_kunoichi"
    override val bossType: BossType = BossType.WHITE_KUNOICHI
    override val title: String = "BEYAZ GÖLGE"
    override val name: String = "YUKİNA"
    override val maxHp: Int = 1800
    override val totalPhases: Int = 3
    override val phase2HpThresholdRatio: Float = 0.60f
    override val phase3HpThresholdRatio: Float = 0.18f

    const val ID_SILK_TWIN_SLASH = "kunoichi_silk_twin"
    const val ID_CRIMSON_SASH_TRIPLE = "kunoichi_sash_triple"
    const val ID_LOTUS_QUAD_DANCE = "kunoichi_lotus_quad"
    const val ID_SHADOW_THRUST_PAIR = "kunoichi_shadow_thrust"
    const val ID_PHASE2_THRUST_DOUBLE = "kunoichi_p2_thrust_double"
    const val ID_PHASE2_OVERHEAD_TRIPLE = "kunoichi_p2_overhead_triple"
    const val ID_PHASE2_OVERHEAD_QUAD = "kunoichi_p2_overhead_quad"
    const val ID_KUNOICHI_UNBLOCKABLE = "kunoichi_crimson_lotus_cleave"
    const val ID_KUNOICHI_MOON_LEAP = "kunoichi_moon_leap"

    override val openingPatternId: String = ID_SILK_TWIN_SLASH

    override val patterns: List<BossPattern> = listOf(
        BossPattern(
            id = ID_SILK_TWIN_SLASH,
            displayName = "İpek Çift Kesik",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 36f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 36f
                )
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 3.2f,
            weightPhase2 = 0f
        ),
        BossPattern(
            id = ID_SHADOW_THRUST_PAIR,
            displayName = "Gölge İğnesi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.48f,
                    activeSec = 0.125f,
                    damage = 10,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 42f
                ),
                SwordHitSpec(
                    windupSec = 0.42f,
                    activeSec = 0.13f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 38f
                )
            ),
            recoverySec = 0.32f,
            minPhase = 1,
            weightPhase1 = 2.6f,
            weightPhase2 = 0f
        ),
        BossPattern(
            id = ID_CRIMSON_SASH_TRIPLE,
            displayName = "Kızıl Kuşak Üçlüsü",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.125f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.41f,
                    activeSec = 0.125f,
                    damage = 10,
                    style = SwordSwingStyle.HORIZONTAL_SWEEP,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.46f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 38f
                )
            ),
            recoverySec = 0.34f,
            minPhase = 1,
            weightPhase1 = 3.0f,
            weightPhase2 = 0f
        ),
        BossPattern(
            id = ID_LOTUS_QUAD_DANCE,
            displayName = "Dörtlü Nilüfer Dansı",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.48f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.40f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.40f,
                    activeSec = 0.12f,
                    damage = 10,
                    style = SwordSwingStyle.REVERSE_UP,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.47f,
                    activeSec = 0.14f,
                    damage = 10,
                    style = SwordSwingStyle.HEAVY_FINISHER,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 2.0f,
            weightPhase2 = 0f
        ),
        BossPattern(
            id = ID_PHASE2_THRUST_DOUBLE,
            displayName = "Çift Gök Kesimi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 36f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 36f
                )
            ),
            recoverySec = 0.36f,
            minPhase = 2,
            weightPhase1 = 0f,
            weightPhase2 = 3.2f
        ),
        BossPattern(
            id = ID_PHASE2_OVERHEAD_TRIPLE,
            displayName = "Üçlü Gök Kesimi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 38f
                )
            ),
            recoverySec = 0.38f,
            minPhase = 2,
            weightPhase1 = 0f,
            weightPhase2 = 2.4f
        ),
        BossPattern(
            id = ID_PHASE2_OVERHEAD_QUAD,
            displayName = "Dörtlü Gök Kesimi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.135f,
                    damage = 10,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.40f,
            minPhase = 2,
            weightPhase1 = 0f,
            weightPhase2 = 1.0f
        ),
        BossPattern(
            id = ID_KUNOICHI_UNBLOCKABLE,
            displayName = "Kızıl Nilüfer İnfazı",
            category = AttackCategory.UNBLOCKABLE,
            recoverySec = 0.38f,
            minPhase = 1,
            weightPhase1 = 3.80f,
            weightPhase2 = 0f
        ),
        BossPattern(
            id = ID_KUNOICHI_MOON_LEAP,
            displayName = "Ay Sıçrayışı",
            category = AttackCategory.JUMP_SHOCKWAVE,
            recoverySec = 0.26f,
            minPhase = 1,
            weightPhase1 = 3.40f,
            weightPhase2 = 0f
        )
    )
}

/**
 * Boss 3: Zihin Okuyan — Yomi (Black-Clad Masked Psychic Swordsman)
 * - Intro: Eerie contemplative thinking animation observing the Hero.
 * - Phase 1 (100% -> 22% HP): Reads & mirrors every player input (dodge, jump, crouch, blocks slashes, waits if idle).
 *   Rapid consecutive player actions accumulate subtle ms input-read lag so relentless mix-ups break through!
 *   Every 3 landed hits trigger a psychic replay animation where Yomi executes the EXACT sequence of moves
 *   the player just performed (jumps, crouches, dodges, attack order) which the player must parry!
 * - Phase 2 (<= 22% HP — Mind Control): Hero loses control, trembles, drops katana and clutches head in agony.
 *   All 6 controls randomly scramble uniquely every fight, and Yomi triggers Mirror Playback after EVERY 1 HIT!
 */
object MindReaderBoss : BossDefinition {
    override val id: String = "boss_3_mind_reader"
    override val bossType: BossType = BossType.MIND_READER
    override val title: String = "ZİHİN OKUYAN"
    override val name: String = "YOMİ"
    override val maxHp: Int = 600
    override val totalPhases: Int = 2
    override val phase2HpThresholdRatio: Float = 0.22f
    override val phase3HpThresholdRatio: Float? = null
    override val openingPatternId: String = "mind_reader_reactive"
    override val patterns: List<BossPattern> = emptyList()
}

/**
 * Boss 4: Gök Meleği — Seraf (Winged White-and-Gold Ethereal Angelic Swordsman)
 * - Equal 3-Phase HP split (1800 HP: Phase 1 = 1800->1200, Phase 2 = 1200->600, Phase 3 = 600->0)
 * - Phase 1 (100% -> 66.7% HP): Frequent duck-requiring winged flight swoops (auto-aims upward if player jumps!)
 *   and 6-7 hit sword combos at exact Boss 1 Phase 1 speed, each preceded by a unique short spiritual audio cue.
 * - Phase 2 (66.7% -> 33.3% HP): Turns invisible in dramatic slow-motion; player must react purely by the
 *   spiritual pre-sword and pre-flight sound cues!
 * - Phase 3 (33.3% -> 0% HP): Ground updraft lifts both fighters into the clouds (Hero uses existing hurt/agony face),
 *   camera zooms out with 4-way cardinal swipes (Up/Down/Left/Right, no diagonals). Aimed flight swoops require 4-way
 *   evasion, invisible aerial 6-7 hit sword combos happen WITHOUT slow-motion (auto-facing Left/Right on parry like Yukina).
 *   When HP drops low enough, both plummet back to the ground and Seraf is staggered for 10 seconds!
 */
object CelestialAngelBoss : BossDefinition {
    override val id: String = "boss_4_celestial_angel"
    override val bossType: BossType = BossType.CELESTIAL_ANGEL
    override val title: String = "GÖK MELEĞİ"
    override val name: String = "SERAF"
    override val maxHp: Int = 1800
    override val totalPhases: Int = 3
    override val phase2HpThresholdRatio: Float = 2f / 3f
    override val phase3HpThresholdRatio: Float = 1f / 3f

    const val ID_SERAPH_SIX_HYMN = "angel_seraph_six_hymn"
    const val ID_HALO_SEVEN_JUDGMENT = "angel_halo_seven_judgment"
    const val ID_RADIANT_SIX_CASCADE = "angel_radiant_six_cascade"
    const val ID_CELESTIAL_FLIGHT_SWOOP = "angel_celestial_flight_swoop"

    override val openingPatternId: String = ID_SERAPH_SIX_HYMN

    override val patterns: List<BossPattern> = listOf(
        BossPattern(
            id = ID_SERAPH_SIX_HYMN,
            displayName = "Altılı Gök İlahisi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.52f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.43f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.43f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.14f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 42f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 2.6f,
            weightPhase2 = 2.8f
        ),
        BossPattern(
            id = ID_HALO_SEVEN_JUDGMENT,
            displayName = "Yedili Nur Yargısı",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.50f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.40f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.REVERSE_UP, lungeDistance = 32f),
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.15f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 44f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.38f,
            minPhase = 1,
            weightPhase1 = 2.5f,
            weightPhase2 = 2.8f
        ),
        BossPattern(
            id = ID_RADIANT_SIX_CASCADE,
            displayName = "Altılı Kanat Fırtınası",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.50f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.48f, activeSec = 0.14f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 42f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 2.2f,
            weightPhase2 = 2.4f
        ),
        BossPattern(
            id = ID_CELESTIAL_FLIGHT_SWOOP,
            displayName = "Gök Kanadı Dalışı",
            category = AttackCategory.ANGEL_FLIGHT_SWOOP,
            recoverySec = 0.26f,
            minPhase = 1,
            weightPhase1 = 5.4f,
            weightPhase2 = 4.2f
        )
    )
}

/**
 * Boss 5 (Final Boss): Kozmik Varlık — Astralis (Alien X-inspired Starfield Galactic Entity)
 * - 5 Phases (2500 HP, equal 20% slices: 100%->80%->60%->40%->20%->0%)
 * - Phase 1 (100% -> 80%): 10-hit Giant Galaxy Sword Combos at Angel / Boss 1 Phase 1 speed.
 * - Phase 2 (80% -> 60%): Very fast (0.75 duration multiplier) 10-hit Giant Galaxy Sword Combos.
 * - Phase 3 (60% -> 40%): Grows MASSIVE (3.15x scale, deep camera zoom-out), relentlessly leaps & slams
 *   to crush Hero (ZERO shockwaves), rarely pauses panting on the ground so player can strike!
 * - Phase 4 (40% -> 20%): Even deeper zoom-out — randomly generated solvable crimson-laser-bar maze!
 *   Fixed lethal beam on the left while maze & Hero drift leftward together; 4-way swipes navigate
 *   left->right without touching any red wall (instant defeat on wall or beam contact).
 * - Phase 5 (20% -> 0%): Dimensional Rifts unleash a randomized gauntlet of previous bosses' random
 *   phases and random attacks in random order (shortened whenever a final-phase attack rolls).
 *   Surviving all waves collapses the rifts and staggers Astralis for 10 seconds!
 */
object CosmicEntityBoss : BossDefinition {
    override val id: String = "boss_5_cosmic_entity"
    override val bossType: BossType = BossType.COSMIC_ENTITY
    override val title: String = "KOZMİK VARLIK"
    override val name: String = "ASTRALİS"
    override val maxHp: Int = 2500
    override val totalPhases: Int = 5
    override val phase2HpThresholdRatio: Float = 0.80f
    override val phase3HpThresholdRatio: Float = 0.60f
    override val phase4HpThresholdRatio: Float = 0.40f
    override val phase5HpThresholdRatio: Float = 0.20f

    const val ID_GALAXY_TEN_NOVA = "cosmic_galaxy_ten_nova"
    const val ID_GALAXY_TEN_ECLIPSE = "cosmic_galaxy_ten_eclipse"
    const val ID_GALAXY_TEN_INFINITY = "cosmic_galaxy_ten_infinity"

    override val openingPatternId: String = ID_GALAXY_TEN_NOVA

    override val patterns: List<BossPattern> = listOf(
        BossPattern(
            id = ID_GALAXY_TEN_NOVA,
            displayName = "Onlu Süpernova Kılıcı",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.50f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.40f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.REVERSE_UP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.15f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 44f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 3.0f,
            weightPhase2 = 3.0f
        ),
        BossPattern(
            id = ID_GALAXY_TEN_ECLIPSE,
            displayName = "Onlu Galaksi Tutulması",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.50f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.40f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.REVERSE_UP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.15f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 44f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 2.8f,
            weightPhase2 = 2.8f
        ),
        BossPattern(
            id = ID_GALAXY_TEN_INFINITY,
            displayName = "Onlu Sonsuzluk Yarığı",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.REVERSE_UP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.OVERHEAD_CHOP, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.HORIZONTAL_SWEEP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.40f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.QUICK_THRUST, lungeDistance = 38f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.HIGH_ARC_CLEAVE, lungeDistance = 36f),
                SwordHitSpec(windupSec = 0.42f, activeSec = 0.13f, damage = 10, style = SwordSwingStyle.DIAGONAL_DOWN, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.41f, activeSec = 0.12f, damage = 10, style = SwordSwingStyle.REVERSE_UP, lungeDistance = 34f),
                SwordHitSpec(windupSec = 0.49f, activeSec = 0.15f, damage = 10, style = SwordSwingStyle.HEAVY_FINISHER, lungeDistance = 44f, glintLeadSec = 0.24f)
            ),
            recoverySec = 0.36f,
            minPhase = 1,
            weightPhase1 = 2.6f,
            weightPhase2 = 2.8f
        )
    )
}

/**
 * Generates a fresh, guaranteed-solvable randomized 2D crimson laser maze for Cosmic Entity Phase 4.
 * Row 0 = bottom (lowest world Y), Row (rows-1) = top (highest world Y).
 */
object CosmicMazeGenerator {
    data class GeneratedMaze(
        val cols: Int,
        val rows: Int,
        val startRow: Int,
        val exitRow: Int,
        val cells: List<com.example.game.model.CosmicMazeCell>
    )

    fun generate(
        cols: Int = 9,
        rows: Int = 5,
        rng: kotlin.random.Random = kotlin.random.Random.Default
    ): GeneratedMaze {
        val total = cols * rows
        val top = BooleanArray(total) { true }
        val right = BooleanArray(total) { true }
        val bottom = BooleanArray(total) { true }
        val left = BooleanArray(total) { true }
        val visited = BooleanArray(total) { false }

        fun idx(c: Int, r: Int) = r * cols + c

        val startRow = rng.nextInt(rows)
        val exitRow = rng.nextInt(rows)

        // Iterative randomized DFS backtracker -> guaranteed spanning tree connecting every cell
        val stack = ArrayDeque<Pair<Int, Int>>()
        visited[idx(0, startRow)] = true
        stack.addLast(0 to startRow)

        val dirs = arrayOf(
            intArrayOf(0, 1),   // UP (+row)
            intArrayOf(1, 0),   // RIGHT (+col)
            intArrayOf(0, -1),  // DOWN (-row)
            intArrayOf(-1, 0)   // LEFT (-col)
        )

        while (stack.isNotEmpty()) {
            val (c, r) = stack.last()
            val neighbors = mutableListOf<Int>()
            for (d in 0 until 4) {
                val nc = c + dirs[d][0]
                val nr = r + dirs[d][1]
                if (nc in 0 until cols && nr in 0 until rows && !visited[idx(nc, nr)]) {
                    neighbors.add(d)
                }
            }
            if (neighbors.isEmpty()) {
                stack.removeLast()
            } else {
                val d = neighbors[rng.nextInt(neighbors.size)]
                val nc = c + dirs[d][0]
                val nr = r + dirs[d][1]
                val curIdx = idx(c, r)
                val nxtIdx = idx(nc, nr)
                when (d) {
                    0 -> { top[curIdx] = false; bottom[nxtIdx] = false }
                    1 -> { right[curIdx] = false; left[nxtIdx] = false }
                    2 -> { bottom[curIdx] = false; top[nxtIdx] = false }
                    3 -> { left[curIdx] = false; right[nxtIdx] = false }
                }
                visited[nxtIdx] = true
                stack.addLast(nc to nr)
            }
        }

        // Lightly braid 3 random internal walls so there are occasional tactical choices without losing maze challenge
        repeat(3) {
            val c = rng.nextInt(cols - 1)
            val r = rng.nextInt(rows - 1)
            val curIdx = idx(c, r)
            if (rng.nextBoolean()) {
                right[curIdx] = false
                left[idx(c + 1, r)] = false
            } else {
                top[curIdx] = false
                bottom[idx(c, r + 1)] = false
            }
        }

        // Open the golden exit portal on the right edge of (cols - 1, exitRow)
        right[idx(cols - 1, exitRow)] = false

        val cells = List(total) { i ->
            com.example.game.model.CosmicMazeCell(
                col = i % cols,
                row = i / cols,
                wallTop = top[i],
                wallRight = right[i],
                wallBottom = bottom[i],
                wallLeft = left[i]
            )
        }
        return GeneratedMaze(
            cols = cols,
            rows = rows,
            startRow = startRow,
            exitRow = exitRow,
            cells = cells
        )
    }
}
