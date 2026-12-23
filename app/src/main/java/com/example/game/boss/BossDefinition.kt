package com.example.game.boss

import com.example.game.model.AttackCategory
import com.example.game.model.BossPattern
import com.example.game.model.SwordHitSpec
import com.example.game.model.SwordSwingStyle

interface BossDefinition {
    val id: String
    val title: String
    val name: String
    val maxHp: Int
    val phase2HpThresholdRatio: Float
    val patterns: List<BossPattern>
}

object CrimsonRoninBoss : BossDefinition {
    override val id: String = "boss_1_crimson_ronin"
    override val title: String = "KIZIL RONİN"
    override val name: String = "KARAN"
    override val maxHp: Int = 1600
    override val phase2HpThresholdRatio: Float = 0.50f

    const val ID_OVERHEAD_CLEAVE = "overhead_cleave"
    const val ID_TWIN_CROSS = "twin_cross"
    const val ID_OVERHEAD_THRUST = "overhead_thrust"
    const val ID_TRIPLE_FLURRY = "triple_flurry"
    const val ID_LOW_MIXUP_TRIPLE = "low_mixup_triple"
    const val ID_QUAD_STORM = "quad_crimson_storm"
    const val ID_UNBLOCKABLE_THRUST = "unblockable_thrust"
    const val ID_SKY_LEAP_SLAM = "sky_leap_slam"
    const val ID_ARCANE_BEAM = "arcane_beam"

    override val patterns: List<BossPattern> = listOf(
        BossPattern(
            id = ID_OVERHEAD_CLEAVE,
            displayName = "Dikey Kesik",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.56f,
                    activeSec = 0.14f,
                    damage = 16,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.50f,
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
                    damage = 14,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 38f
                ),
                SwordHitSpec(
                    windupSec = 0.43f,
                    activeSec = 0.14f,
                    damage = 17,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 36f
                )
            ),
            recoverySec = 0.56f,
            minPhase = 1,
            weightPhase1 = 2.6f,
            weightPhase2 = 2.1f
        ),
        BossPattern(
            id = ID_OVERHEAD_THRUST,
            displayName = "Yüksek Kesik ve Saplama",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.13f,
                    damage = 14,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 36f
                ),
                SwordHitSpec(
                    windupSec = 0.42f,
                    activeSec = 0.12f,
                    damage = 17,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 42f
                )
            ),
            recoverySec = 0.56f,
            minPhase = 1,
            weightPhase1 = 1.8f,
            weightPhase2 = 1.7f
        ),
        BossPattern(
            id = ID_TRIPLE_FLURRY,
            displayName = "Üçlü Gök Kesimi",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.52f,
                    activeSec = 0.12f,
                    damage = 13,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.40f,
                    activeSec = 0.12f,
                    damage = 14,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.49f,
                    activeSec = 0.15f,
                    damage = 20,
                    style = SwordSwingStyle.HEAVY_FINISHER,
                    lungeDistance = 46f,
                    glintLeadSec = 0.24f
                )
            ),
            recoverySec = 0.62f,
            minPhase = 1,
            weightPhase1 = 2.4f,
            weightPhase2 = 2.3f
        ),
        BossPattern(
            id = ID_LOW_MIXUP_TRIPLE,
            displayName = "Alçak Çelme Üçlüsü",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.50f,
                    activeSec = 0.12f,
                    damage = 13,
                    style = SwordSwingStyle.DIAGONAL_DOWN,
                    lungeDistance = 32f
                ),
                SwordHitSpec(
                    windupSec = 0.41f,
                    activeSec = 0.12f,
                    damage = 14,
                    style = SwordSwingStyle.REVERSE_UP,
                    lungeDistance = 30f
                ),
                SwordHitSpec(
                    windupSec = 0.46f,
                    activeSec = 0.14f,
                    damage = 18,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 40f
                )
            ),
            recoverySec = 0.60f,
            minPhase = 1,
            weightPhase1 = 0.85f,
            weightPhase2 = 0.85f
        ),
        BossPattern(
            id = ID_QUAD_STORM,
            displayName = "Dörtlü Kızıl Fırtına",
            category = AttackCategory.PARRYABLE_SWORD,
            hits = listOf(
                SwordHitSpec(
                    windupSec = 0.48f,
                    activeSec = 0.12f,
                    damage = 12,
                    style = SwordSwingStyle.OVERHEAD_CHOP,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.36f,
                    activeSec = 0.12f,
                    damage = 13,
                    style = SwordSwingStyle.HIGH_ARC_CLEAVE,
                    lungeDistance = 30f
                ),
                SwordHitSpec(
                    windupSec = 0.36f,
                    activeSec = 0.11f,
                    damage = 14,
                    style = SwordSwingStyle.QUICK_THRUST,
                    lungeDistance = 34f
                ),
                SwordHitSpec(
                    windupSec = 0.49f,
                    activeSec = 0.15f,
                    damage = 22,
                    style = SwordSwingStyle.HEAVY_FINISHER,
                    lungeDistance = 48f,
                    glintLeadSec = 0.24f
                )
            ),
            recoverySec = 0.64f,
            minPhase = 2,
            weightPhase1 = 0f,
            weightPhase2 = 2.8f
        ),
        BossPattern(
            id = ID_UNBLOCKABLE_THRUST,
            displayName = "Kızıl Deliş",
            category = AttackCategory.UNBLOCKABLE,
            recoverySec = 0.80f,
            minPhase = 1,
            weightPhase1 = 1.20f,
            weightPhase2 = 1.55f
        ),
        BossPattern(
            id = ID_SKY_LEAP_SLAM,
            displayName = "Gökyüzü Çöküşü",
            category = AttackCategory.JUMP_SHOCKWAVE,
            recoverySec = 0.62f,
            minPhase = 1,
            weightPhase1 = 2.45f,
            weightPhase2 = 2.95f
        ),
        BossPattern(
            id = ID_ARCANE_BEAM,
            displayName = "Kızıl Işın",
            category = AttackCategory.CROUCH_BEAM,
            recoverySec = 0.62f,
            minPhase = 1,
            weightPhase1 = 2.45f,
            weightPhase2 = 2.95f
        )
    )
}
