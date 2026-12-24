package com.example.game.render

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.R

/**
 * Immutable bank of asynchronously decoded hand-drawn 2D anime sprites and parallax layers.
 * Decoded off the main thread (Dispatchers.IO) via [loadFromResources] to prevent cold-start
 * SurfaceSyncGroup stalls. Every field is nullable so missing/unloaded assets safely fall back
 * to the procedural renderers without crashing.
 */
data class AnimeSpriteBank(
    // Hero (Kızıl Samuray)
    val heroHeadIdle: ImageBitmap?,
    val heroHeadAttack: ImageBitmap?,
    val heroHeadParry: ImageBitmap?,
    val heroHeadHurt: ImageBitmap?,
    val heroTorso: ImageBitmap?,
    val heroUpperArm: ImageBitmap?,
    val heroForearm: ImageBitmap?,
    val heroThigh: ImageBitmap?,
    val heroShin: ImageBitmap?,
    val heroKatana: ImageBitmap?,
    val heroSaya: ImageBitmap?,
    val heroKfIaijutsu: ImageBitmap?,
    val heroKfWhirlwind: ImageBitmap?,
    val heroMindAgony: ImageBitmap?,

    // Boss 1 (Kızıl Ronin Karan)
    val roninHeadP1: ImageBitmap?,
    val roninHeadP2: ImageBitmap?,
    val roninTorso: ImageBitmap?,
    val roninPauldron: ImageBitmap?,
    val roninUpperArm: ImageBitmap?,
    val roninForearm: ImageBitmap?,
    val roninThigh: ImageBitmap?,
    val roninShin: ImageBitmap?,
    val roninNodachi: ImageBitmap?,
    val roninKfGuillotine: ImageBitmap?,

    // Boss 2 (Beyaz Gölge Yukina)
    val yukinaHeadIdle: ImageBitmap?,
    val yukinaHeadAttack: ImageBitmap?,
    val yukinaTorso: ImageBitmap?,
    val yukinaUpperArm: ImageBitmap?,
    val yukinaForearm: ImageBitmap?,
    val yukinaThigh: ImageBitmap?,
    val yukinaShin: ImageBitmap?,
    val yukinaNinjato: ImageBitmap?,
    val yukinaKfKujiin: ImageBitmap?,
    val yukinaDiveKick: ImageBitmap?,
    val yukinaSideRun: ImageBitmap?,

    // Boss 3 (Zihin Okuyan Yomi)
    val mindHeadIdle: ImageBitmap?,
    val mindTorso: ImageBitmap?,
    val mindUpperArm: ImageBitmap?,
    val mindForearm: ImageBitmap?,
    val mindThigh: ImageBitmap?,
    val mindShin: ImageBitmap?,
    val mindBlade: ImageBitmap?,

    // Boss 4 (Gök Meleği Seraf)
    val angelHeadIdle: ImageBitmap?,
    val angelTorso: ImageBitmap?,
    val angelWing: ImageBitmap?,
    val angelUpperArm: ImageBitmap?,
    val angelForearm: ImageBitmap?,
    val angelThigh: ImageBitmap?,
    val angelShin: ImageBitmap?,
    val angelBlade: ImageBitmap?,

    // Boss 5 (Kozmik Varlık Astralis)
    val cosmicHead: ImageBitmap?,
    val cosmicTorso: ImageBitmap?,
    val cosmicUpperArm: ImageBitmap?,
    val cosmicForearm: ImageBitmap?,
    val cosmicThigh: ImageBitmap?,
    val cosmicShin: ImageBitmap?,
    val cosmicBlade: ImageBitmap?,

    // Multi-Layer Parallax Anime Backgrounds (Yukina) + Boss-Specific Daylight Backdrops + Phase 3 Cloud Sea
    val bgSky: ImageBitmap?,
    val bgMountains: ImageBitmap?,
    val bgToriiMid: ImageBitmap?,
    val bgRonin: ImageBitmap?,
    val bgMindReader: ImageBitmap?,
    val bgAngelGround: ImageBitmap?,
    val bgClouds: ImageBitmap?,
    val bgCosmic: ImageBitmap?
) {
    val hasHeroRig: Boolean
        get() = heroHeadIdle != null && heroTorso != null && heroUpperArm != null &&
            heroForearm != null && heroThigh != null && heroShin != null && heroKatana != null

    val hasRoninRig: Boolean
        get() = roninHeadP1 != null && roninTorso != null && roninUpperArm != null &&
            roninForearm != null && roninThigh != null && roninShin != null && roninNodachi != null

    val hasYukinaRig: Boolean
        get() = yukinaHeadIdle != null && yukinaTorso != null && yukinaUpperArm != null &&
            yukinaForearm != null && yukinaThigh != null && yukinaShin != null && yukinaNinjato != null

    val hasMindReaderRig: Boolean
        get() = mindHeadIdle != null && mindTorso != null && mindUpperArm != null &&
            mindForearm != null && mindThigh != null && mindShin != null && mindBlade != null

    val hasAngelRig: Boolean
        get() = angelHeadIdle != null && angelTorso != null && angelUpperArm != null &&
            angelForearm != null && angelThigh != null && angelShin != null && angelBlade != null

    val hasCosmicRig: Boolean
        get() = cosmicHead != null && cosmicTorso != null && cosmicUpperArm != null &&
            cosmicForearm != null && cosmicThigh != null && cosmicShin != null && cosmicBlade != null

    val hasParallaxBackdrop: Boolean
        get() = bgSky != null && bgMountains != null && bgToriiMid != null

    companion object {
        fun loadFromResources(resources: Resources): AnimeSpriteBank {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
            }
            fun decode(resId: Int): ImageBitmap? = runCatching {
                BitmapFactory.decodeResource(resources, resId, opts)?.asImageBitmap()
            }.getOrNull()

            return AnimeSpriteBank(
                // Hero
                heroHeadIdle = decode(R.drawable.anime_hero_head_idle),
                heroHeadAttack = decode(R.drawable.anime_hero_head_attack),
                heroHeadParry = decode(R.drawable.anime_hero_head_parry),
                heroHeadHurt = decode(R.drawable.anime_hero_head_hurt),
                heroTorso = decode(R.drawable.anime_hero_torso),
                heroUpperArm = decode(R.drawable.anime_hero_upper_arm),
                heroForearm = decode(R.drawable.anime_hero_forearm),
                heroThigh = decode(R.drawable.anime_hero_thigh),
                heroShin = decode(R.drawable.anime_hero_shin),
                heroKatana = decode(R.drawable.anime_hero_katana),
                heroSaya = decode(R.drawable.anime_hero_saya),
                heroKfIaijutsu = decode(R.drawable.anime_hero_kf_iaijutsu),
                heroKfWhirlwind = decode(R.drawable.anime_hero_kf_whirlwind),
                heroMindAgony = decode(R.drawable.anime_hero_mind_agony),

                // Boss 1 Ronin
                roninHeadP1 = decode(R.drawable.anime_ronin_head_p1),
                roninHeadP2 = decode(R.drawable.anime_ronin_head_p2),
                roninTorso = decode(R.drawable.anime_ronin_torso),
                roninPauldron = decode(R.drawable.anime_ronin_pauldron),
                roninUpperArm = decode(R.drawable.anime_ronin_upper_arm),
                roninForearm = decode(R.drawable.anime_ronin_forearm),
                roninThigh = decode(R.drawable.anime_ronin_thigh),
                roninShin = decode(R.drawable.anime_ronin_shin),
                roninNodachi = decode(R.drawable.anime_ronin_nodachi),
                roninKfGuillotine = decode(R.drawable.anime_ronin_kf_guillotine),

                // Boss 2 Yukina
                yukinaHeadIdle = decode(R.drawable.anime_yukina_head_idle),
                yukinaHeadAttack = decode(R.drawable.anime_yukina_head_attack),
                yukinaTorso = decode(R.drawable.anime_yukina_torso),
                yukinaUpperArm = decode(R.drawable.anime_yukina_upper_arm),
                yukinaForearm = decode(R.drawable.anime_yukina_forearm),
                yukinaThigh = decode(R.drawable.anime_yukina_thigh),
                yukinaShin = decode(R.drawable.anime_yukina_shin),
                yukinaNinjato = decode(R.drawable.anime_yukina_ninjato),
                yukinaKfKujiin = decode(R.drawable.anime_yukina_kf_kujiin),
                yukinaDiveKick = decode(R.drawable.anime_yukina_dive_kick),
                yukinaSideRun = decode(R.drawable.anime_yukina_side_run),

                // Boss 3 Mind Reader
                mindHeadIdle = decode(R.drawable.anime_mind_head_idle),
                mindTorso = decode(R.drawable.anime_mind_torso),
                mindUpperArm = decode(R.drawable.anime_mind_upper_arm),
                mindForearm = decode(R.drawable.anime_mind_forearm),
                mindThigh = decode(R.drawable.anime_mind_thigh),
                mindShin = decode(R.drawable.anime_mind_shin),
                mindBlade = decode(R.drawable.anime_mind_blade),

                // Boss 4 Celestial Angel
                angelHeadIdle = decode(R.drawable.anime_angel_head_idle),
                angelTorso = decode(R.drawable.anime_angel_torso),
                angelWing = decode(R.drawable.anime_angel_wing),
                angelUpperArm = decode(R.drawable.anime_angel_upper_arm),
                angelForearm = decode(R.drawable.anime_angel_forearm),
                angelThigh = decode(R.drawable.anime_angel_thigh),
                angelShin = decode(R.drawable.anime_angel_shin),
                angelBlade = decode(R.drawable.anime_angel_blade),

                // Boss 5 Cosmic Entity (Astralis)
                cosmicHead = decode(R.drawable.anime_cosmic_head),
                cosmicTorso = decode(R.drawable.anime_cosmic_torso),
                cosmicUpperArm = decode(R.drawable.anime_cosmic_upper_arm),
                cosmicForearm = decode(R.drawable.anime_cosmic_forearm),
                cosmicThigh = decode(R.drawable.anime_cosmic_thigh),
                cosmicShin = decode(R.drawable.anime_cosmic_shin),
                cosmicBlade = decode(R.drawable.anime_cosmic_blade),

                // Parallax Backgrounds (Yukina) + Boss-Specific Daylight Backdrops + Phase 3 Cloud Sea + Cosmic Sky
                bgSky = decode(R.drawable.anime_bg_sky),
                bgMountains = decode(R.drawable.anime_bg_mountains),
                bgToriiMid = decode(R.drawable.anime_bg_torii_mid),
                bgRonin = decode(R.drawable.anime_bg_ronin),
                bgMindReader = decode(R.drawable.anime_bg_mind_reader),
                bgAngelGround = decode(R.drawable.anime_bg_angel_ground),
                bgClouds = decode(R.drawable.anime_bg_clouds),
                bgCosmic = decode(R.drawable.anime_bg_cosmic)
            )
        }
    }
}
