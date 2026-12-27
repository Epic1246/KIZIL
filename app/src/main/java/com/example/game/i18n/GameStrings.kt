package com.example.game.i18n

import com.example.game.model.BossType
import com.example.game.model.CosmicRiftAttackKind
import com.example.game.model.TutorialStep
import java.util.Locale

enum class GameLanguage(val code: String) {
    TR("tr"),
    EN("en");

    companion object {
        fun fromCode(code: String?): GameLanguage? = when (code?.lowercase(Locale.ROOT)) {
            "tr" -> TR
            "en" -> EN
            else -> null
        }

        fun fromSystemLocale(locale: Locale = Locale.getDefault()): GameLanguage =
            if (locale.language.equals("tr", ignoreCase = true)) TR else EN
    }
}

/**
 * Centralized Turkish / English string provider for both Compose UI and [com.example.game.engine.CombatEngine].
 * Keeps runtime language switching instantaneous with zero Activity recreation and zero gameplay side effects.
 */
object GameStrings {

    private fun pick(lang: GameLanguage, tr: String, en: String): String =
        if (lang == GameLanguage.EN) en else tr

    // ---- Title / Menu ----
    fun appTitle(lang: GameLanguage) = pick(lang, "KIZIL KILIÇ", "CRIMSON BLADE")
    fun menuSubtitle(lang: GameLanguage) = pick(lang, "紅  ·  KILIÇ DÜELLOSU", "紅  ·  SWORD DUEL")
    fun hardModeToggle(lang: GameLanguage, enabled: Boolean) = if (enabled) {
        pick(lang, "ZOR MOD  ·  AÇIK", "HARD MODE  ·  ON")
    } else {
        pick(lang, "ZOR MOD  ·  KAPALI", "HARD MODE  ·  OFF")
    }
    fun startBattle(lang: GameLanguage) = pick(lang, "SAVAŞA BAŞLA", "START DUEL")
    fun titleControlGuide(lang: GameLanguage) = pick(
        lang,
        "SOL: BLOK   ·   SAĞ: SALDIRI   ·   ↑ ZIPLA   ·   ↓ TUT: EĞİL   ·   ←/→ KAÇIN",
        "LEFT: PARRY   ·   RIGHT: ATTACK   ·   ↑ JUMP   ·   ↓ HOLD: CROUCH   ·   ←/→ DODGE"
    )
    fun tutorialButton(lang: GameLanguage) = pick(lang, "EĞİTİM", "TUTORIAL")

    // ---- Boss Titles, Names & Menu Labels ----
    fun bossTitle(bossType: BossType, lang: GameLanguage): String = when (bossType) {
        BossType.CRIMSON_RONIN -> pick(lang, "KIZIL RONİN", "CRIMSON RONIN")
        BossType.WHITE_KUNOICHI -> pick(lang, "BEYAZ GÖLGE", "WHITE SHADOW")
        BossType.MIND_READER -> pick(lang, "ZİHİN OKUYAN", "MIND READER")
        BossType.CELESTIAL_ANGEL -> pick(lang, "GÖK MELEĞİ", "CELESTIAL ANGEL")
        BossType.COSMIC_ENTITY -> pick(lang, "KOZMİK VARLIK", "COSMIC ENTITY")
    }

    fun bossName(bossType: BossType, lang: GameLanguage): String = when (bossType) {
        BossType.CRIMSON_RONIN -> "KARAN"
        BossType.WHITE_KUNOICHI -> pick(lang, "YUKİNA", "YUKINA")
        BossType.MIND_READER -> pick(lang, "YOMİ", "YOMI")
        BossType.CELESTIAL_ANGEL -> pick(lang, "SERAF", "SERAPH")
        BossType.COSMIC_ENTITY -> pick(lang, "ASTRALİS", "ASTRALIS")
    }

    fun bossMenuLabel(bossType: BossType, lang: GameLanguage): String = when (bossType) {
        BossType.CRIMSON_RONIN -> "KARAN"
        BossType.WHITE_KUNOICHI -> pick(lang, "YUKİNA", "YUKINA")
        BossType.MIND_READER -> pick(lang, "ZİHİN OKUYAN", "MIND READER")
        BossType.CELESTIAL_ANGEL -> pick(lang, "GÖK MELEĞİ", "CELESTIAL ANGEL")
        BossType.COSMIC_ENTITY -> pick(lang, "KOZMİK VARLIK", "COSMIC ENTITY")
    }

    // ---- Boss Intro Screen ----
    fun bossIntroSubtitle(order: Int, total: Int, hardMode: Boolean, lang: GameLanguage): String {
        val base = if (order == total) {
            pick(lang, "$total BOSTAN $order. BOSS  ·  SON BOSS", "BOSS $order OF $total  ·  FINAL BOSS")
        } else {
            pick(lang, "$total BOSTAN $order. BOSS", "BOSS $order OF $total")
        }
        return if (hardMode) "$base  ·  ${hardModeTag(lang)}" else base
    }

    // ---- HUD ----
    fun pauseContentDescription(lang: GameLanguage) = pick(lang, "Oyunu duraklat", "Pause game")
    fun warriorLabel(lang: GameLanguage) = pick(lang, "SAVAŞÇI", "WARRIOR")
    fun phaseLabel(phase: Int, lang: GameLanguage): String {
        val roman = when (phase) {
            2 -> "II"
            3 -> "III"
            4 -> "IV"
            else -> "V"
        }
        return pick(lang, "FAZ $roman", "PHASE $roman")
    }
    fun hardModeTag(lang: GameLanguage) = pick(lang, "ZOR MOD", "HARD MODE")
    fun twinCloneBadge(lang: GameLanguage) = pick(lang, "İKİZ GÖLGE", "TWIN SHADOW")
    fun cosmicRiftBadge(wave: Int, total: Int, lang: GameLanguage) =
        pick(lang, "BOYUT YARIĞI  ·  $wave / $total", "DIMENSIONAL RIFT  ·  $wave / $total")
    fun cosmicQuadAssaultBadge(remainingSec: Int, lang: GameLanguage) =
        pick(lang, "4 BOSS SALDIRISI  ·  ${remainingSec}s", "QUAD BOSS ASSAULT  ·  ${remainingSec}s")
    fun cloneStormTitle(lang: GameLanguage) = pick(lang, "YÜZ GÖLGE", "HUNDRED SHADOWS")
    fun cloneStormUnit(lang: GameLanguage) = pick(lang, "BEDEN", "CLONES")
    fun mindControlBadge(lang: GameLanguage) = pick(lang, "ZİHİN KONTROLÜ", "MIND CONTROL")
    fun mindControlScrambledSub(lang: GameLanguage) = pick(lang, "KONTROLLERİN BOZULDU", "CONTROLS SCRAMBLED")
    fun frenzy99Title(lang: GameLanguage) = pick(lang, "SONSUZ KIYAMET", "ENDLESS CATACLYSM")
    fun frenzyStrikesUnit(lang: GameLanguage) = pick(lang, "VURUŞ", "STRIKES")
    fun frenzyUrgency(lang: GameLanguage) = pick(lang, "PES ETME", "DON'T GIVE UP")
    fun defaultPhase2Banner(lang: GameLanguage) = pick(lang, "FAZ II — KIZIL ÖFKE", "PHASE II — CRIMSON FURY")

    // ---- Pause & Result Overlays ----
    fun statusPaused(lang: GameLanguage) = pick(lang, "DURAKLATILDI", "PAUSED")
    fun btnResume(lang: GameLanguage) = pick(lang, "DEVAM ET", "RESUME")
    fun btnRestart(lang: GameLanguage) = pick(lang, "BAŞTAN BAŞLA", "RESTART")
    fun btnMainMenu(lang: GameLanguage) = pick(lang, "ANA EKRAN", "MAIN MENU")
    fun btnRematch(lang: GameLanguage) = pick(lang, "TEKRAR DENE", "REMATCH")
    fun statusVictory(lang: GameLanguage) = pick(lang, "ZAFER", "VICTORY")
    fun statusDefeat(lang: GameLanguage) = pick(lang, "YENİLGİ", "DEFEAT")
    fun defeatSubtitle(lang: GameLanguage) = pick(
        lang,
        "Kılıcın ritmini oku. Her blok +5 can yeniler.",
        "Read the rhythm of the blade. Each parry restores +5 HP."
    )
    fun victorySubtitle(bossType: BossType, lang: GameLanguage): String = when (bossType) {
        BossType.CRIMSON_RONIN -> pick(
            lang,
            "Kızıl Ronin Karan yenildi. Sonraki rakip ufukta bekliyor.",
            "Crimson Ronin Karan has fallen. The next rival awaits on the horizon."
        )
        BossType.WHITE_KUNOICHI -> pick(
            lang,
            "Beyaz Gölge Yukina ve yüz klonu aşıldı. Kılıcın gölgelerden hızlı.",
            "White Shadow Yukina and her hundred clones are overcome. Your blade outpaces the shadows."
        )
        BossType.MIND_READER -> pick(
            lang,
            "Zihin Okuyan Yomi'nin zihin kontrolü kırıldı. Gökyüzünden bir kanat sesi yükseliyor.",
            "Mind Reader Yomi's psychic grip is shattered. The beat of wings echoes from the heavens."
        )
        BossType.CELESTIAL_ANGEL -> pick(
            lang,
            "Gök Meleği Seraf bulutlardan yere indirildi. Evrenin ötesinden kozmik bir varlık uyanıyor.",
            "Celestial Angel Seraph is brought down from the clouds. Beyond the stars, a cosmic presence awakens."
        )
        BossType.COSMIC_ENTITY -> pick(
            lang,
            "Kozmik Varlık Astralis ve tüm boyut yarıkları yenildi! Kılıcın evrenin efendisi oldu.",
            "Cosmic Entity Astralis and every dimensional rift are conquered! Your blade now rules the cosmos."
        )
    }
    fun nextBossButton(currentBoss: BossType, lang: GameLanguage): String = when (currentBoss) {
        BossType.CRIMSON_RONIN -> pick(lang, "SONRAKİ BOSS: YUKİNA", "NEXT BOSS: YUKINA")
        BossType.WHITE_KUNOICHI -> pick(lang, "SONRAKİ BOSS: ZİHİN OKUYAN", "NEXT BOSS: MIND READER")
        BossType.MIND_READER -> pick(lang, "SONRAKİ BOSS: GÖK MELEĞİ", "NEXT BOSS: CELESTIAL ANGEL")
        else -> pick(lang, "SON BOSS: KOZMİK VARLIK", "FINAL BOSS: COSMIC ENTITY")
    }
    fun statDuration(lang: GameLanguage) = pick(lang, "Süre", "Duration")
    fun statParries(lang: GameLanguage) = pick(lang, "Mükemmel Blok", "Perfect Parries")
    fun statCounters(lang: GameLanguage) = pick(lang, "Ağır Çekim Karşı", "Slow-Mo Counters")
    fun statMaxStreak(lang: GameLanguage) = pick(lang, "En İyi Blok Serisi", "Best Parry Streak")

    // ---- Tutorial UI ----
    fun tutorialSkip(lang: GameLanguage) = pick(lang, "ATLA", "SKIP")
    fun tutorialHeader(stepOrdinal: String, lang: GameLanguage) =
        pick(lang, "EĞİTİM  ·  $stepOrdinal", "TUTORIAL  ·  $stepOrdinal")
    fun tutorialCompleteOrdinal(lang: GameLanguage) = pick(lang, "TAMAMLANDI", "COMPLETED")
    fun tutorialControlFooter(lang: GameLanguage) = pick(
        lang,
        "SOL TARAF: BLOK   ·   SAĞ TARAF: SALDIRI   ·   ↑ ZIPLA   ·   ↓ TUT: EĞİL   ·   ←/→ KAÇIN",
        "LEFT SIDE: PARRY   ·   RIGHT SIDE: ATTACK   ·   ↑ JUMP   ·   ↓ HOLD: CROUCH   ·   ←/→ DODGE"
    )
    fun tutorialStepTitle(step: TutorialStep, lang: GameLanguage): String = when (step) {
        TutorialStep.PARRY_TIMING -> pick(lang, "BLOK ZAMANLAMASI", "PARRY TIMING")
        TutorialStep.PARRY_COMBO -> pick(lang, "KOMBO BLOK", "COMBO PARRY")
        TutorialStep.ATTACK -> pick(lang, "SALDIRI", "ATTACK")
        TutorialStep.JUMP_SHOCKWAVE -> pick(lang, "ŞOK DALGASI", "SHOCKWAVE")
        TutorialStep.CROUCH_BEAM -> pick(lang, "IŞIN SALDIRISI", "BEAM ATTACK")
        TutorialStep.DODGE_SWIPE -> pick(lang, "AĞIR DARBE", "UNBLOCKABLE")
        TutorialStep.COMPLETE -> pick(lang, "HAZIRSIN", "READY")
    }
    fun tutorialStepInstruction(step: TutorialStep, lang: GameLanguage): String = when (step) {
        TutorialStep.PARRY_TIMING -> pick(lang, "KILIÇ TAM DEĞDİĞİNDE SOLA DOKUN", "TAP LEFT RIGHT AS THE BLADE HITS")
        TutorialStep.PARRY_COMBO -> pick(lang, "ART ARDA 2 VURUŞU BLOKLA", "PARRY 2 CONSECUTIVE STRIKES")
        TutorialStep.ATTACK -> pick(lang, "SAĞ TARAFA DOKUNARAK SALDIR", "TAP THE RIGHT SIDE TO ATTACK")
        TutorialStep.JUMP_SHOCKWAVE -> pick(lang, "BOSS ZIPLADIKTAN SONRA DALGADAN ↑ ATLA", "SWIPE ↑ TO JUMP OVER THE SHOCKWAVE")
        TutorialStep.CROUCH_BEAM -> pick(lang, "IŞIN GELİRKEN ↓ KAYDIRIP BASILI TUT", "SWIPE ↓ AND HOLD UNDER THE BEAM")
        TutorialStep.DODGE_SWIPE -> pick(lang, "KIRMIZI UYARIDA ← VEYA → KAYDIR", "SWIPE ← OR → ON THE RED WARNING")
        TutorialStep.COMPLETE -> pick(lang, "DÜELLOYA HAZIRSIN", "YOU ARE READY FOR THE DUEL")
    }
    fun tutorialStepSubHint(step: TutorialStep, lang: GameLanguage): String = when (step) {
        TutorialStep.PARRY_TIMING -> pick(lang, "ÖNCEDEN BASMA  ·  TAM TEMAS ANINI BEKLE", "DON'T PRESS EARLY  ·  WAIT FOR IMPACT")
        TutorialStep.PARRY_COMBO -> pick(lang, "HER VURUŞTA AYRI DOKUN", "TAP ONCE FOR EACH STRIKE")
        TutorialStep.JUMP_SHOCKWAVE -> pick(lang, "DALGA GELİRKEN YUKARI KAYDIR", "SWIPE UP AS THE WAVE APPROACHES")
        TutorialStep.CROUCH_BEAM -> pick(lang, "IŞIN BİTENE KADAR PARMAĞINI BASILI TUT", "KEEP HOLDING UNTIL THE BEAM ENDS")
        TutorialStep.DODGE_SWIPE -> pick(lang, "BLOKLANAMAZ  ·  YANA KAÇIN", "UNBLOCKABLE  ·  DODGE SIDEWAYS")
        else -> ""
    }

    // ---- Tutorial Engine Feedback ----
    fun tutDodgeComplete(lang: GameLanguage) = pick(lang, "MÜKEMMEL KAÇINMA — HAZIRSIN!", "PERFECT DODGE — YOU'RE READY!")
    fun tutDodgeProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "MÜKEMMEL KAÇIŞ!  $done / $target", "PERFECT DODGE!  $done / $target")
    fun tutRedWarningHint(lang: GameLanguage) =
        pick(lang, "KIRMIZI UYARIDA ← VEYA → KAYDIR", "SWIPE ← OR → ON THE RED WARNING")
    fun tutJumpComplete(lang: GameLanguage) =
        pick(lang, "HARİKA ZIPLAYIŞ! ŞİMDİ IŞINDA BASILI EĞİL", "GREAT JUMP! NOW HOLD CROUCH UNDER THE BEAM")
    fun tutJumpProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "GÜZEL ZIPLAYIŞ!  $done / $target", "NICE JUMP!  $done / $target")
    fun tutCrouchComplete(lang: GameLanguage) =
        pick(lang, "MÜKEMMEL! ŞİMDİ AĞIR DARBEDEN KAÇIN", "PERFECT! NOW DODGE THE HEAVY THRUST")
    fun tutCrouchProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "HARİKA EĞİLME!  $done / $target", "GREAT CROUCH!  $done / $target")
    fun tutCrouchEarlyRelease(lang: GameLanguage) =
        pick(lang, "ERKEN BIRAKTIN — BASILI TUT!", "RELEASED TOO EARLY — KEEP HOLDING!")
    fun tutParryComplete(lang: GameLanguage) =
        pick(lang, "MÜKEMMEL BLOK! ŞİMDİ 2'Lİ KOMBO", "PERFECT PARRY! NOW A 2-HIT COMBO")
    fun tutParryProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "MÜKEMMEL BLOK!  $done / $target", "PERFECT PARRY!  $done / $target")
    fun tutComboComplete(lang: GameLanguage) =
        pick(lang, "KOMBO BLOKLANDI! ŞİMDİ SALDIR", "COMBO PARRIED! NOW STRIKE BACK")
    fun tutComboProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "KOMBO BLOK!  $done / $target", "COMBO PARRY!  $done / $target")
    fun tutComboSecondHit(lang: GameLanguage) =
        pick(lang, "DEVAM — 2. VURUŞU DA BLOKLA!", "KEEP GOING — PARRY THE 2ND STRIKE!")
    fun tutEarlyParry(lang: GameLanguage) =
        pick(lang, "ERKEN BASTIN — KILIÇ TAM DEĞDİĞİNDE DOKUN", "TOO EARLY — TAP RIGHT AT BLADE IMPACT")
    fun tutAttackComplete(lang: GameLanguage) =
        pick(lang, "HARİKA SALDIRI! ŞİMDİ DALGADAN ZIPLA", "GREAT STRIKES! NOW JUMP THE WAVE")
    fun tutAttackProgress(done: Int, target: Int, lang: GameLanguage) =
        pick(lang, "GÜZEL VURUŞ!  $done / $target", "NICE HIT!  $done / $target")
    fun tutDamageHint(step: TutorialStep, lang: GameLanguage): String = when (step) {
        TutorialStep.PARRY_TIMING -> pick(lang, "KILIÇ TAM DEĞDİĞİNDE SOLA DOKUN — ÖNCEDEN BASMA", "TAP LEFT AT IMPACT — DON'T PRESS EARLY")
        TutorialStep.PARRY_COMBO -> pick(lang, "ART ARDA 2 VURUŞTA SOLA DOKUN", "TAP LEFT ON BOTH CONSECUTIVE HITS")
        TutorialStep.JUMP_SHOCKWAVE -> pick(lang, "BOSS ZIPLADIKTAN SONRA DALGADAN ↑ ATLA", "SWIPE ↑ TO JUMP OVER THE SHOCKWAVE")
        TutorialStep.CROUCH_BEAM -> pick(lang, "AŞAĞI KAYDIRIP BASILI TUT — BIRAKMA!", "SWIPE DOWN AND HOLD — DON'T RELEASE!")
        TutorialStep.DODGE_SWIPE -> pick(lang, "KIRMIZI UYARIDA ← VEYA → KAYDIR", "SWIPE ← OR → ON THE RED WARNING")
        else -> pick(lang, "TEKRAR DENE", "TRY AGAIN")
    }

    // ---- Combat Engine Callouts & Phase Banners ----
    fun calloutCrimsonCounter(lang: GameLanguage) = pick(lang, "KIZIL KARŞI DARBE!", "CRIMSON COUNTER!")
    fun calloutStaggered(durLabel: String, lang: GameLanguage) =
        pick(lang, "SERSEMLEDİ! ($durLabel)", "STAGGERED! ($durLabel)")
    fun calloutRead(lang: GameLanguage) = pick(lang, "OKUNDU!", "READ!")
    fun calloutKnockedDownDmg(dmg: Int, lang: GameLanguage) =
        pick(lang, "YERE SERİLDİ! -$dmg", "KNOCKED DOWN! -$dmg")
    fun calloutPlayerKnockedDown(lang: GameLanguage) = pick(lang, "YERE SERİLDİN!", "KNOCKED DOWN!")
    fun calloutDodge(lang: GameLanguage) = pick(lang, "KAÇIŞ!", "DODGE!")
    fun calloutPerfectDodge(lang: GameLanguage) = pick(lang, "MÜKEMMEL KAÇIŞ!", "PERFECT DODGE!")
    fun calloutDodgedCrush(lang: GameLanguage) = pick(lang, "EZİLMEKTEN KAÇTIN!", "DODGED CRUSH!")
    fun calloutRiftFrenzyRepelled(lang: GameLanguage) =
        pick(lang, "YARIK HİDDETİ SAVUŞTURULDU!", "RIFT FRENZY REPELLED!")
    fun calloutRiftClosed(lang: GameLanguage) = pick(lang, "YARIK KAPANDI!", "RIFT SEALED!")
    fun callout99FullStagger(lang: GameLanguage) = pick(lang, "99/99 SERSEMLEDİ! (10s)", "99/99 STAGGERED! (10s)")
    fun callout99EndedStagger(lang: GameLanguage) =
        pick(lang, "99 VURUŞ BİTTİ — 10s SERSEMLEDİ!", "99 STRIKES OVER — 10s STAGGERED!")
    fun callout100ClonesEndedStagger(lang: GameLanguage) =
        pick(lang, "100 BEDEN BİTTİ — 10s SERSEMLEDİ!", "100 CLONES OVER — 10s STAGGERED!")
    fun calloutAngelCrashedStagger(lang: GameLanguage) =
        pick(lang, "YERE ÇAKILDI! 10s SERSEMLEDİ!", "CRASHED DOWN! 10s STAGGERED!")
    fun calloutRiftCollapsedStagger(lang: GameLanguage) =
        pick(lang, "BOYUTLAR ÇÖKTÜ — 10s SERSEMLEDİ!", "DIMENSIONS COLLAPSED — 10s STAGGERED!")
    fun calloutGiantSwordDraw(lang: GameLanguage) =
        pick(lang, "DEV KILIÇ — BLOKLA!", "COLOSSAL BLADE — PARRY!")
    fun calloutGiantExhausted(lang: GameLanguage) =
        pick(lang, "YORULDU!", "EXHAUSTED!")
    fun calloutQuadPortalsOpen(lang: GameLanguage) =
        pick(lang, "4 BOYUT YARIĞI AÇILDI!", "4 DIMENSIONAL RIFTS OPENED!")
    fun calloutQuadAllTired(lang: GameLanguage) =
        pick(lang, "TÜM BOSSLAR YORULDU!", "ALL BOSSES EXHAUSTED!")
    fun calloutAttackCopied(lang: GameLanguage) = pick(lang, "SALDIRI KOPYALANDI!", "ATTACK COPIED!")
    fun calloutMindBroken(lang: GameLanguage) = pick(lang, "ZİHİN KIRILDI!", "MIND SHATTERED!")

    fun bannerAttackCopiedSub(lang: GameLanguage) =
        pick(lang, "HAREKETLERİN SANA KARŞI KULLANILIYOR!", "YOUR MOVES ARE TURNED AGAINST YOU!")
    fun bannerMindControlSubIntro(lang: GameLanguage) =
        pick(lang, "ZİHNİN ELE GEÇİRİLDİ...", "YOUR MIND HAS BEEN SEIZED...")
    fun bannerPhase2MindControlTitle(lang: GameLanguage) =
        pick(lang, "FAZ II — ZİHİN KONTROLÜ", "PHASE II — MIND CONTROL")
    fun bannerPhase2MindControlSub(lang: GameLanguage) =
        pick(lang, "TÜM KONTROLLER RASTGELE DEĞİŞTİ!", "ALL CONTROLS RANDOMIZED!")
    fun bannerPhase3FrenzyTitle(lang: GameLanguage) =
        pick(lang, "FAZ III — SONSUZ KIYAMET", "PHASE III — ENDLESS CATACLYSM")
    fun bannerPhase3FrenzySub(lang: GameLanguage) =
        pick(lang, "99 VURUŞ FIRTINASI — TÜM DARBELERİ BLOKLA!", "99-STRIKE STORM — PARRY EVERY BLOW!")
    fun bannerPhase3CloneStormTitle(lang: GameLanguage) =
        pick(lang, "FAZ III — YÜZ GÖLGE FIRTINASI", "PHASE III — HUNDRED SHADOWS STORM")
    fun bannerPhase3CloneStormSub(lang: GameLanguage) =
        pick(lang, "100 BEDEN — SAĞ/SOL KAÇIN VE ZIPLA!", "100 CLONES — DODGE LEFT/RIGHT & JUMP!")
    fun bannerPhase2AngelTitle(lang: GameLanguage) =
        pick(lang, "FAZ II — GÖRÜNMEZ NUR", "PHASE II — UNSEEN RADIANCE")
    fun bannerPhase2AngelSub(lang: GameLanguage) =
        pick(lang, "AĞIR ÇEKİMDE KAYBOLDU — RUHANİ SESLERLE BLOKLA & EĞİL", "VANISHED IN SLOW-MO — LISTEN TO PARRY & CROUCH")
    fun bannerPhase3AngelTitle(lang: GameLanguage) =
        pick(lang, "FAZ III — GÖK BULUTLARI", "PHASE III — SKY CLOUDS")
    fun bannerPhase3AngelSub(lang: GameLanguage) =
        pick(lang, "4 YÖNLÜ KAYDIRMA İLE KAÇIN  ·  GÖRÜNMEZ KILIÇLARI SESTEN BLOKLA", "4-WAY SWIPE TO DODGE  ·  PARRY UNSEEN BLADES BY SOUND")
    fun bannerPhase2CosmicTitle(lang: GameLanguage) =
        pick(lang, "FAZ II — HIZLI GALAKSİ KILICI", "PHASE II — HYPER GALAXY BLADE")
    fun bannerPhase2CosmicSub(lang: GameLanguage) =
        pick(lang, "0.75 HIZDA 10 KOMBO — REFLEKSLERİNİ ZORLA!", "10-HIT COMBO AT 0.75× — PUSH YOUR REFLEXES!")
    fun bannerPhase3CosmicTitle(lang: GameLanguage) =
        pick(lang, "FAZ III — DEV KOZMİK EZİŞ", "PHASE III — GIANT COSMIC CRUSH")
    fun bannerPhase3CosmicSub(lang: GameLanguage) =
        pick(lang, "DEVASA BÜYÜDÜ — SAĞ/SOL KAÇIN VE EL ŞOK DALGALARINDAN ZIPLA!", "TITANIC GROWTH — DODGE SIDEWAYS & JUMP HAND SHOCKWAVES!")
    fun bannerPhase4CosmicTitle(lang: GameLanguage) =
        pick(lang, "FAZ IV — YILDIZ KIYAMETİ", "PHASE IV — STARFALL CATACLYSM")
    fun bannerPhase5CosmicTitle(lang: GameLanguage) =
        pick(lang, "FAZ V — BOYUT YARIĞI", "PHASE V — DIMENSIONAL RIFT")
    fun bannerPhase2KunoichiTitle(lang: GameLanguage) =
        pick(lang, "FAZ II — İKİZ GÖLGE", "PHASE II — TWIN SHADOW")
    fun bannerPhase2KunoichiSub(lang: GameLanguage) =
        pick(lang, "SAĞ VE SOLDAN SIRALI 8/8 SALDIRI — OTOMATİK YÖNLÜ BLOK", "SEQUENTIAL 8/8 PINCER ASSAULT — AUTO-DIRECTION PARRY")
    fun bannerPhase2RoninSub(lang: GameLanguage) =
        pick(lang, "KILIÇLAR HIZLANDI — DÖRTLÜ FIRTINA AÇILDI", "BLADES ACCELERATED — QUAD STORM UNLOCKED")

    fun cosmicRiftKindLabel(kind: CosmicRiftAttackKind, lang: GameLanguage): String = when (kind) {
        CosmicRiftAttackKind.KARAN_P1_SWORD -> pick(lang, "KARAN • FAZ I", "KARAN • PHASE I")
        CosmicRiftAttackKind.KARAN_P2_UNBLOCKABLE -> pick(lang, "KARAN • KIZIL İNFAZ", "KARAN • CRIMSON EXECUTION")
        CosmicRiftAttackKind.KARAN_P2_SKY_LEAP -> pick(lang, "KARAN • GÖK ÇÖKÜŞÜ", "KARAN • SKY CRASH")
        CosmicRiftAttackKind.KARAN_P2_LONG_BEAM -> pick(lang, "KARAN • KIZIL IŞIN", "KARAN • CRIMSON BEAM")
        CosmicRiftAttackKind.KARAN_P3_MINI_FRENZY -> pick(lang, "KARAN • KISA HİDDET", "KARAN • MINI FRENZY")
        CosmicRiftAttackKind.YUKINA_P1_SWORD -> pick(lang, "YUKİNA • FAZ I", "YUKINA • PHASE I")
        CosmicRiftAttackKind.YUKINA_P2_TWIN_PINCER -> pick(lang, "YUKİNA • İKİZ GÖLGE", "YUKINA • TWIN SHADOW")
        CosmicRiftAttackKind.YUKINA_P3_MINI_CLONE_STORM -> pick(lang, "YUKİNA • KISA KLON FIRTINASI", "YUKINA • MINI CLONE STORM")
        CosmicRiftAttackKind.YOMI_MIRROR_BLITZ -> pick(lang, "YOMİ • ZİHİN YANKISI", "YOMI • MIND ECHO")
        CosmicRiftAttackKind.SERAF_P1_FLIGHT_SWOOP -> pick(lang, "SERAF • GÖK DALIŞI", "SERAPH • SKY SWOOP")
        CosmicRiftAttackKind.SERAF_MINI_INVISIBLE_SWORD -> pick(lang, "SERAF • KISA GÖRÜNMEZ İLAHİ", "SERAPH • UNSEEN HYMN")
    }
}
