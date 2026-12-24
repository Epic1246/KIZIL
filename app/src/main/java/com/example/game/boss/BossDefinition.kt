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
    val openingPatternId: String
    val patterns: List<BossPattern>
}

object BossCatalog {
    val all: List<BossDefinition> = listOf(CrimsonRoninBoss, WhiteShadowKunoichiBoss, MindReaderBoss)

    fun byType(type: BossType): BossDefinition = when (type) {
        BossType.CRIMSON_RONIN -> CrimsonRoninBoss
        BossType.WHITE_KUNOICHI -> WhiteShadowKunoichiBoss
        BossType.MIND_READER -> MindReaderBoss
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
