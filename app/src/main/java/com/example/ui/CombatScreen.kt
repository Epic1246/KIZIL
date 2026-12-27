package com.example.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.game.input.combatControls
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.example.game.i18n.GameLanguage
import com.example.game.i18n.GameStrings
import com.example.game.model.BossAction
import com.example.game.model.BossType
import com.example.game.model.CombatSnapshot
import com.example.game.model.CombatStats
import com.example.game.model.ScreenMode
import com.example.game.model.TutorialStep
import com.example.game.render.AnimeSpriteBank
import com.example.game.render.ArenaRenderer.renderArena
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CombatScreen(
    viewModel: CombatViewModel = viewModel()
) {
    // Diff-filtered HUD state: recomposes ONLY when actual UI values change (never 60Hz!)
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val snapshotState = viewModel.snapshotState
    val context = LocalContext.current

    val backdropBitmap: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, key1 = context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.img_sunset_arena_bg_1798035507454)
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }

    val spriteBank: AnimeSpriteBank? by produceState<AnimeSpriteBank?>(initialValue = null, key1 = context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                AnimeSpriteBank.loadFromResources(context.resources)
            }.getOrNull()
        }
    }

    // 60-120 FPS frame-synced combat loop
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dt = (frameNanos - lastFrameNanos) / 1_000_000_000f
                    viewModel.tick(dt)
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    // Handle system Back button cleanly across sub-states
    BackHandler(enabled = hud.screenMode != ScreenMode.TITLE) {
        when (hud.screenMode) {
            ScreenMode.PLAYING -> viewModel.togglePause()
            ScreenMode.PAUSED -> viewModel.togglePause()
            ScreenMode.TUTORIAL -> viewModel.skipTutorial()
            ScreenMode.BOSS_INTRO -> viewModel.skipBossIntro()
            ScreenMode.VICTORY, ScreenMode.DEFEAT -> viewModel.returnToTitle()
            ScreenMode.TITLE -> Unit
        }
    }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DuskDeepVoid)
            .onSizeChanged { containerSize = it }
    ) {
        // 1. Live Interactive Arena Canvas — reads snapshotState STRICTLY in Draw phase (0 recompositions/sec!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("combat_arena_canvas")
                .combatControls(
                    enabled = hud.screenMode == ScreenMode.PLAYING || hud.screenMode == ScreenMode.TUTORIAL,
                    onLeftParryTap = { comp -> viewModel.onParryTap(comp) },
                    onRightAttackTap = { viewModel.onAttackTap() },
                    onSwipeUp = { viewModel.onJumpSwipe(hold = true) },
                    onSwipeDown = { viewModel.onCrouchSwipe(hold = true) },
                    onSwipeLeft = { viewModel.onDodgeLeft(hold = true) },
                    onSwipeRight = { viewModel.onDodgeRight(hold = true) },
                    onSwipeRelease = { input -> viewModel.onSwipeRelease(input) }
                )
        ) {
            renderArena(
                snapshot = snapshotState.value,
                backdropBitmap = backdropBitmap,
                spriteBank = spriteBank
            )
        }

        // 2. Floating World-Space Callouts (zero stagger box & zero 1/3 combo box!)
        if (hud.hasCallouts && containerSize.width > 0) {
            FloatingCalloutsLayer(snapshotState = snapshotState, containerSize = containerSize)
        }

        // 3. In-Combat Cinematic HUD (visible ONLY in live combat / pause, never during title, tutorial, or cream boss intro)
        if (hud.screenMode == ScreenMode.PLAYING || hud.screenMode == ScreenMode.PAUSED) {
            CombatHudOverlay(
                hud = hud,
                snapshotState = snapshotState,
                onPauseClick = { viewModel.togglePause() }
            )
        }

        // 3b. Fast Aesthetic Interactive Tutorial Overlay (rendered directly over the warm-cream menu canvas!)
        AnimatedVisibility(
            visible = hud.screenMode == ScreenMode.TUTORIAL,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TutorialOverlay(
                step = hud.tutorialStep,
                progress = hud.tutorialProgress,
                target = hud.tutorialTarget,
                feedbackText = hud.tutorialFeedbackText,
                feedbackIsError = hud.tutorialFeedbackIsError,
                language = hud.language,
                onSkip = { viewModel.skipTutorial() }
            )
        }

        // 4. Dynamic Phase Transition Banner (positioned high at TopCenter, menu-consistent cream/sumi style, zero info subtitle)
        AnimatedVisibility(
            visible = hud.phaseBannerVisible && !hud.mindControlActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 48.dp)
        ) {
            PhaseTransitionBanner(
                title = hud.phaseBannerTitle.ifBlank { GameStrings.defaultPhase2Banner(hud.language) }
            )
        }

        // 5. Title Overlay (Minimalist Cream Top-Left Vertical List with sequential Boss Locking + Hard Mode toggle + compact top-right Language switcher)
        AnimatedVisibility(
            visible = hud.screenMode == ScreenMode.TITLE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TitleScreenOverlay(
                selectedBoss = hud.bossType,
                unlockedBossCount = hud.unlockedBossCount,
                hardMode = hud.hardMode,
                language = hud.language,
                onSelectBoss = { viewModel.selectBoss(it) },
                onToggleHardMode = { viewModel.toggleHardMode() },
                onSelectLanguage = { viewModel.setLanguage(it) },
                onStartBattle = { viewModel.startBattle() },
                onStartTutorial = { viewModel.startTutorial() }
            )
        }

        // 6. Pause Overlay
        AnimatedVisibility(
            visible = hud.screenMode == ScreenMode.PAUSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PauseOverlay(
                language = hud.language,
                onResume = { viewModel.togglePause() },
                onRestart = { viewModel.startBattle() },
                onMainMenu = { viewModel.returnToTitle() }
            )
        }

        // 7. Victory / Defeat Overlay
        AnimatedVisibility(
            visible = hud.screenMode == ScreenMode.VICTORY || hud.screenMode == ScreenMode.DEFEAT,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val nextBossType = when (hud.bossType) {
                BossType.CRIMSON_RONIN -> BossType.WHITE_KUNOICHI
                BossType.WHITE_KUNOICHI -> BossType.MIND_READER
                BossType.MIND_READER -> BossType.CELESTIAL_ANGEL
                BossType.CELESTIAL_ANGEL -> BossType.COSMIC_ENTITY
                BossType.COSMIC_ENTITY -> null
            }
            DuelResultOverlay(
                bossType = hud.bossType,
                stats = hud.resultStats ?: CombatStats(),
                isVictory = hud.screenMode == ScreenMode.VICTORY,
                language = hud.language,
                onRematch = { viewModel.startBattle() },
                onNextBoss = { nextBossType?.let { viewModel.startBattleForBoss(it) } },
                onMainMenu = { viewModel.returnToTitle() }
            )
        }

        // 8. Warm-Cream Pre-Boss Intro Curtain ("1 / 5" .. "5 / 5") — highest Z-order, INSTANT opaque entry (zero arena flash!) and slow fade-out!
        AnimatedVisibility(
            visible = hud.screenMode == ScreenMode.BOSS_INTRO,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(durationMillis = 720))
        ) {
            BossIntroCreamOverlay(
                bossType = hud.bossType,
                bossTitle = hud.bossTitle,
                bossName = hud.bossName,
                hardMode = hud.hardMode,
                language = hud.language,
                onTapToSkip = { viewModel.skipBossIntro() }
            )
        }
    }
}

@Composable
private fun FloatingCalloutsLayer(
    snapshotState: State<CombatSnapshot>,
    containerSize: IntSize
) {
    val snapshot = snapshotState.value
    val wPx = containerSize.width.toFloat()
    val hPx = containerSize.height.toFloat()
    val cam = snapshot.camera
    val baseScale = (hPx / 320f) * cam.zoom
    val groundY = hPx * 0.82f + (cam.y - 102f) * baseScale * 0.45f

    Box(modifier = Modifier.fillMaxSize()) {
        for (c in snapshot.callouts) {
            key(c.id) {
                val sx = wPx * 0.5f + (c.x - cam.x) * baseScale
                val sy = groundY - c.y * baseScale
                val alphaVal = (c.life / c.maxLife).coerceIn(0f, 1f)

                Text(
                    text = c.text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = (16f * c.scale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    ),
                    color = c.color,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = sx - 90f
                            translationY = sy - 18f
                            alpha = alphaVal
                        }
                        .widthIn(min = 180.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CombatHudOverlay(
    hud: CombatHudState,
    snapshotState: State<CombatSnapshot>,
    onPauseClick: () -> Unit
) {
    val hudCream = Color(0xFFF7F4EC)
    val hudSumi = Color(0xFF141312)
    val hudCrimson = Color(0xFF9E1A2B)
    val hudHealSage = Color(0xFF277A52)
    val hudTextHalo = Shadow(color = hudCream.copy(alpha = 0.96f), offset = Offset.Zero, blurRadius = 8f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 8.dp)
    ) {
        // TOP BAR: Prominent, ultra-clean minimalist cream & sumi-black HP bars matching the new menu aesthetic
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Minimalist Pause Button + Prominent Player Vitality Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onPauseClick,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("pause_button")
                        .background(hudCream.copy(alpha = 0.92f), CircleShape)
                        .border(1.dp, hudSumi.copy(alpha = 0.48f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = GameStrings.pauseContentDescription(hud.language),
                        tint = hudSumi,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                Column(modifier = Modifier.width(216.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = GameStrings.warriorLabel(hud.language),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MarcellusFontFamily,
                                fontSize = 11.5.sp,
                                letterSpacing = 2.6.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = hudTextHalo
                            ),
                            color = hudSumi
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hud.playerHealGlow) {
                                Text(
                                    text = "+5",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MarcellusFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = hudTextHalo
                                    ),
                                    color = hudHealSage
                                )
                            }
                            Text(
                                text = "${hud.playerHp}/${hud.playerMaxHp}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MarcellusFontFamily,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    shadow = hudTextHalo
                                ),
                                color = hudSumi
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(hudCream.copy(alpha = 0.94f))
                            .border(
                                1.2.dp,
                                if (hud.playerHealGlow) hudHealSage else hudSumi.copy(alpha = 0.84f),
                                RoundedCornerShape(1.5.dp)
                            )
                    ) {
                        val ratio = (hud.playerHp.toFloat() / hud.playerMaxHp).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .background(if (hud.playerHealGlow) hudHealSage else hudCrimson)
                        )
                    }
                }
            }

            // Right: Aesthetic Prominent Sculpted Boss Nameplate, Hairline Cream/Sumi Health Bar & Quiet Status Text
            Column(
                modifier = Modifier.widthIn(min = 258.dp, max = 336.dp),
                horizontalAlignment = Alignment.End
            ) {
                val isKunoichi = hud.bossType == BossType.WHITE_KUNOICHI
                val isMindReader = hud.bossType == BossType.MIND_READER
                val isAngel = hud.bossType == BossType.CELESTIAL_ANGEL
                val isCosmic = hud.bossType == BossType.COSMIC_ENTITY
                val bossAccentGlow = when {
                    isCosmic -> Color(0xFF9C7BFF)
                    isAngel -> Color(0xFFF6C64A)
                    isMindReader -> Color(0xFFE0308C)
                    isKunoichi -> Color(0xFFE0324E)
                    else -> Color(0xFFD9383A)
                }
                val bossEpithetColor = when {
                    isCosmic -> Color(0xFFD8CCFF)
                    isAngel -> Color(0xFFFFE59E)
                    isMindReader -> Color(0xFFF5B8DA)
                    isKunoichi -> Color(0xFFFFD0D8)
                    else -> Color(0xFFF3D4B0)
                }

                // Calligraphic dark-sumi feathered nameplate so every Boss name pops with prestige across daylight, clouds, and deep cosmos
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFF0E0B10).copy(alpha = 0.56f),
                                    Color(0xFF0C090F).copy(alpha = 0.80f)
                                )
                            ),
                            shape = RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)
                        )
                        .padding(start = 26.dp, end = 8.dp, top = 2.dp, bottom = 3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hud.bossPhase >= 2) {
                            val phaseLabel = GameStrings.phaseLabel(hud.bossPhase, hud.language)
                            Text(
                                text = phaseLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MarcellusFontFamily,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 1.6.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color(0xFFFFF8EC),
                                modifier = Modifier
                                    .background(bossAccentGlow.copy(alpha = 0.42f), RoundedCornerShape(1.5.dp))
                                    .border(0.6.dp, bossAccentGlow.copy(alpha = 0.85f), RoundedCornerShape(1.5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (hud.hardMode) {
                            Text(
                                text = GameStrings.hardModeTag(hud.language),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MarcellusFontFamily,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 1.6.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = hudCream,
                                modifier = Modifier
                                    .background(Color(0xFF9E1A2B).copy(alpha = 0.94f), RoundedCornerShape(1.5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = "◈  ${hud.bossTitle}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MarcellusFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 3.0.sp,
                                fontWeight = FontWeight.Normal,
                                shadow = Shadow(
                                    color = Color(0xFF07050A),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 6f
                                )
                            ),
                            color = bossEpithetColor
                        )
                    }

                    Box(contentAlignment = Alignment.CenterEnd) {
                        // Subtle colored ambient aura behind the sculpted boss name
                        Text(
                            text = hud.bossName,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = CinzelFontFamily,
                                fontSize = 21.sp,
                                lineHeight = 23.sp,
                                letterSpacing = 5.4.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = bossAccentGlow.copy(alpha = 0.72f),
                                    offset = Offset.Zero,
                                    blurRadius = 14f
                                )
                            ),
                            color = bossAccentGlow.copy(alpha = 0.36f)
                        )
                        // Razor-sharp sculpted ivory foreground lettering
                        Text(
                            text = hud.bossName,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = CinzelFontFamily,
                                fontSize = 21.sp,
                                lineHeight = 23.sp,
                                letterSpacing = 5.4.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = Color(0xFF060408),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 8f
                                )
                            ),
                            color = Color(0xFFFFFCF3)
                        )
                    }
                }

                // Delicate boss-accented calligraphic hairline separating nameplate and HP bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    bossAccentGlow.copy(alpha = 0.85f),
                                    Color(0xFFFFF5D6).copy(alpha = 0.92f)
                                )
                            )
                        )
                )

                Spacer(modifier = Modifier.height(3.dp))

                val bossFillColor = when {
                    isCosmic && hud.bossPhase >= 4 -> Color(0xFF3E1C78)
                    isCosmic -> Color(0xFF17275E)
                    isAngel && hud.bossPhase >= 3 -> Color(0xFFD99A12)
                    isAngel -> Color(0xFFC48E1A)
                    isMindReader && hud.bossPhase >= 2 -> Color(0xFF7A193F)
                    isMindReader -> Color(0xFF1F1828)
                    isKunoichi && hud.bossPhase >= 3 -> Color(0xFF9E1A2B)
                    isKunoichi -> Color(0xFFA82135)
                    hud.bossPhase >= 2 -> Color(0xFF9E1A2B)
                    else -> hudSumi
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(11.5.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(hudCream.copy(alpha = 0.95f))
                        .border(1.2.dp, hudSumi.copy(alpha = 0.88f), RoundedCornerShape(1.5.dp))
                ) {
                    val bossRatio = (hud.bossHp.toFloat() / hud.bossMaxHp).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bossRatio)
                            .align(Alignment.CenterEnd)
                            .background(bossFillColor)
                    )
                    if (hud.bossTotalPhases >= 5 &&
                        hud.bossPhase3ThresholdRatio != null &&
                        hud.bossPhase4ThresholdRatio != null &&
                        hud.bossPhase5ThresholdRatio != null
                    ) {
                        val p2 = hud.bossPhase2ThresholdRatio
                        val p3 = hud.bossPhase3ThresholdRatio
                        val p4 = hud.bossPhase4ThresholdRatio
                        val p5 = hud.bossPhase5ThresholdRatio
                        Row(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.weight((1f - p2).coerceAtLeast(0.01f)))
                            Box(modifier = Modifier.width(1.5.dp).fillMaxHeight().background(hudCream.copy(alpha = 0.95f)))
                            Spacer(modifier = Modifier.weight((p2 - p3).coerceAtLeast(0.01f)))
                            Box(modifier = Modifier.width(1.5.dp).fillMaxHeight().background(hudCream.copy(alpha = 0.95f)))
                            Spacer(modifier = Modifier.weight((p3 - p4).coerceAtLeast(0.01f)))
                            Box(modifier = Modifier.width(1.5.dp).fillMaxHeight().background(hudCream.copy(alpha = 0.95f)))
                            Spacer(modifier = Modifier.weight((p4 - p5).coerceAtLeast(0.01f)))
                            Box(modifier = Modifier.width(1.5.dp).fillMaxHeight().background(hudCream.copy(alpha = 0.95f)))
                            Spacer(modifier = Modifier.weight(p5.coerceAtLeast(0.01f)))
                        }
                    } else if (hud.bossTotalPhases >= 3 && hud.bossPhase3ThresholdRatio != null) {
                        val p2 = hud.bossPhase2ThresholdRatio.coerceIn(0.25f, 0.85f)
                        val p3 = hud.bossPhase3ThresholdRatio.coerceIn(0.05f, p2 - 0.05f)
                        Row(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.weight((1f - p2).coerceAtLeast(0.01f)))
                            Box(
                                modifier = Modifier
                                    .width(1.5.dp)
                                    .fillMaxHeight()
                                    .background(hudCream.copy(alpha = 0.95f))
                            )
                            Spacer(modifier = Modifier.weight((p2 - p3).coerceAtLeast(0.01f)))
                            Box(
                                modifier = Modifier
                                    .width(1.5.dp)
                                    .fillMaxHeight()
                                    .background(hudCream.copy(alpha = 0.95f))
                            )
                            Spacer(modifier = Modifier.weight(p3.coerceAtLeast(0.01f)))
                        }
                    } else {
                        val p2 = hud.bossPhase2ThresholdRatio.coerceIn(0.10f, 0.85f)
                        Row(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.weight((1f - p2).coerceAtLeast(0.01f)))
                            Box(
                                modifier = Modifier
                                    .width(1.5.dp)
                                    .fillMaxHeight()
                                    .background(hudCream.copy(alpha = 0.95f))
                            )
                            Spacer(modifier = Modifier.weight(p2.coerceAtLeast(0.01f)))
                        }
                    }
                }

                if (hud.cosmicQuadActive) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = GameStrings.cosmicQuadAssaultBadge(
                            remainingSec = hud.cosmicQuadRemainingSec,
                            lang = hud.language
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MarcellusFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = hudTextHalo
                        ),
                        color = hudSumi
                    )
                } else if (hud.cosmicRiftActive && hud.cosmicRiftWaveTotal > 0) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = GameStrings.cosmicRiftBadge(
                            wave = min(hud.cosmicRiftWaveIndex + 1, hud.cosmicRiftWaveTotal),
                            total = hud.cosmicRiftWaveTotal,
                            lang = hud.language
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MarcellusFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = hudTextHalo
                        ),
                        color = hudSumi
                    )
                } else if (hud.twinCloneActive) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = GameStrings.twinCloneBadge(hud.language),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MarcellusFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = hudTextHalo
                        ),
                        color = hudSumi
                    )
                }
            }
        }

        // TERRIFYING GIANT 99-HIT FRENZY TYPOGRAPHY OVERLAY — anchored high at top-left / top-right corner!
        if (hud.bossAction == BossAction.FRENZY_99 && hud.screenMode == ScreenMode.PLAYING) {
            val bossOnRight = hud.frenzyBossOnRight
            Frenzy99TerrorOverlay(
                hud = hud,
                snapshotState = snapshotState,
                isRightSide = bossOnRight,
                modifier = Modifier
                    .align(if (bossOnRight) Alignment.TopEnd else Alignment.TopStart)
                    .padding(
                        start = if (bossOnRight) 0.dp else 8.dp,
                        end = if (bossOnRight) 8.dp else 0.dp,
                        top = 32.dp
                    )
            )
        }

        // BOSS 2 PHASE 3 — 100-TO-1 TERRIFYING BODY COUNTDOWN (anchored high at the top edge)
        if (hud.bossAction == BossAction.CLONE_STORM_100 && hud.screenMode == ScreenMode.PLAYING) {
            CloneStorm100Overlay(
                hud = hud,
                snapshotState = snapshotState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 0.dp)
            )
        }

        // BOSS 3 PHASE 2 — TERRIFYING UPPER-CENTER MIND CONTROL GLITCH TYPOGRAPHY
        if (hud.mindControlActive) {
            MindControlTerrorOverlay(
                language = hud.language,
                snapshotState = snapshotState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun PhaseTransitionBanner(
    title: String
) {
    val paperCream = Color(0xFFF7F4EC)
    val sumiBlack = Color(0xFF161514)
    val hairline = sumiBlack.copy(alpha = 0.28f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        paperCream.copy(alpha = 0.90f),
                        paperCream.copy(alpha = 0.94f),
                        paperCream.copy(alpha = 0.90f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 46.dp, vertical = 9.dp)
    ) {
        Box(
            modifier = Modifier
                .width(76.dp)
                .height(0.8.dp)
                .background(hairline)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 18.sp,
                letterSpacing = 5.2.sp,
                fontWeight = FontWeight.Normal
            ),
            color = sumiBlack
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(76.dp)
                .height(0.8.dp)
                .background(hairline)
        )
    }
}

@Composable
private fun CloneStorm100Overlay(
    hud: CombatHudState,
    snapshotState: State<CombatSnapshot>,
    modifier: Modifier = Modifier
) {
    val total = hud.cloneStormTotal.coerceAtLeast(1)
    val completed = hud.cloneStormCompletedCount.coerceIn(0, total)
    val remaining = if (hud.cloneStormIntroActive) {
        total
    } else {
        (total - completed).coerceIn(1, total)
    }
    val remainingRatio = (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val intensity = (1f - remainingRatio).coerceIn(0f, 1f)
    val shakeAmp = if (hud.cloneStormIntroActive) 4.2f else (2.4f + intensity * 5.2f)

    Column(
        modifier = modifier
            .testTag("clone_storm_100_overlay")
            .graphicsLayer {
                val t = snapshotState.value.worldTime
                translationX = sin(t * 84f) * (shakeAmp * 0.52f)
                translationY = cos(t * 108f) * (shakeAmp * 0.30f)
            }
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF1A0107).copy(alpha = 0.80f),
                        Color(0xFF34010C).copy(alpha = 0.90f),
                        Color(0xFF1A0107).copy(alpha = 0.80f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 24.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = GameStrings.cloneStormTitle(hud.language),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 11.sp,
                letterSpacing = 4.4.sp,
                fontWeight = FontWeight.Black,
                shadow = Shadow(
                    color = Color(0xFF990016),
                    offset = Offset.Zero,
                    blurRadius = 14f
                )
            ),
            color = UnblockableRed
        )

        // Terrifying 100 -> 1 chromatic-aberration countdown numeral
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$remaining",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 46.sp,
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    ),
                    color = Color(0xFF7D0012).copy(alpha = 0.78f),
                    modifier = Modifier.graphicsLayer {
                        val t = snapshotState.value.worldTime
                        translationX = -(sin(t * 64f) * (3.2f + intensity * 4.5f))
                        translationY = -1.8f
                    }
                )
                Text(
                    text = "$remaining",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 46.sp,
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    ),
                    color = UnblockableRed.copy(alpha = 0.80f),
                    modifier = Modifier.graphicsLayer {
                        val t = snapshotState.value.worldTime
                        translationX = sin(t * 64f) * (3.2f + intensity * 4.5f)
                        translationY = 2.0f
                    }
                )
                Text(
                    text = "$remaining",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 46.sp,
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp,
                        shadow = Shadow(
                            color = Color(0xFFFF0024),
                            offset = Offset.Zero,
                            blurRadius = 24f
                        )
                    ),
                    color = Color(0xFFFFECEF)
                )
            }
            Text(
                text = GameStrings.cloneStormUnit(hud.language),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = 12.sp,
                    letterSpacing = 3.0.sp,
                    fontWeight = FontWeight.Black,
                    shadow = Shadow(
                        color = Color(0xFFB3001B),
                        offset = Offset.Zero,
                        blurRadius = 12f
                    )
                ),
                color = Color(0xFFFFADB8),
                modifier = Modifier.padding(bottom = 7.dp)
            )
        }

        Box(
            modifier = Modifier
                .width(156.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Black.copy(alpha = 0.85f))
                .border(0.8.dp, UnblockableRed.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(remainingRatio)
                    .background(
                        Brush.horizontalGradient(
                            listOf(SunsetCrimsonDark, UnblockableRed, Color(0xFFFFD8DF))
                        )
                    )
            )
        }
    }
}

@Composable
private fun MindControlTerrorOverlay(
    language: GameLanguage,
    snapshotState: State<CombatSnapshot>,
    modifier: Modifier = Modifier
) {
    val titleText = GameStrings.mindControlBadge(language)
    val subText = GameStrings.mindControlScrambledSub(language)

    Column(
        modifier = modifier
            .testTag("mind_control_scrambled_hint")
            .graphicsLayer {
                val t = snapshotState.value.worldTime
                val spike = if (sin(t * 17.3f) * cos(t * 7.1f) > 0.72f) 1f else 0f
                translationX = sin(t * 62f) * (2.2f + spike * 7.5f)
                translationY = cos(t * 78f) * (1.2f + spike * 3.0f)
            }
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF1A0224).copy(alpha = 0.72f),
                        Color(0xFF2D0328).copy(alpha = 0.86f),
                        Color(0xFF1A0224).copy(alpha = 0.72f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 32.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 3-layer chromatic-aberration horror typography
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = 24.sp,
                    letterSpacing = 5.4.sp,
                    fontWeight = FontWeight.Black
                ),
                color = Color(0xFFFF0E5C).copy(alpha = 0.80f),
                modifier = Modifier.graphicsLayer {
                    val t = snapshotState.value.worldTime
                    translationX = -(3.4f + sin(t * 54f) * 4.2f)
                    translationY = -1.6f
                }
            )
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = 24.sp,
                    letterSpacing = 5.4.sp,
                    fontWeight = FontWeight.Black
                ),
                color = Color(0xFF1AE6EE).copy(alpha = 0.72f),
                modifier = Modifier.graphicsLayer {
                    val t = snapshotState.value.worldTime
                    translationX = 3.4f + cos(t * 48f) * 4.2f
                    translationY = 1.8f
                }
            )
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = 24.sp,
                    letterSpacing = 5.4.sp,
                    fontWeight = FontWeight.Black,
                    shadow = Shadow(
                        color = Color(0xFFE0147A),
                        offset = Offset.Zero,
                        blurRadius = 26f
                    )
                ),
                color = Color(0xFFFFEFF8)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = subText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 11.sp,
                letterSpacing = 3.8.sp,
                fontWeight = FontWeight.Black,
                shadow = Shadow(
                    color = Color(0xFF9E0038),
                    offset = Offset.Zero,
                    blurRadius = 14f
                )
            ),
            color = Color(0xFFFFB2D4),
            modifier = Modifier.graphicsLayer {
                val t = snapshotState.value.worldTime
                alpha = 0.68f + 0.32f * sin(t * 14f)
            }
        )
    }
}

@Composable
private fun Frenzy99TerrorOverlay(
    hud: CombatHudState,
    snapshotState: State<CombatSnapshot>,
    isRightSide: Boolean,
    modifier: Modifier = Modifier
) {
    val progress = if (hud.frenzyIntroActive) 0f else (hud.frenzyHitIndex.toFloat() / hud.frenzyTotalHits.toFloat()).coerceIn(0f, 1f)
    val shakeAmp = if (hud.frenzyIntroActive) 7.5f else (3.5f + progress * 9.0f)

    val primaryNum = if (hud.frenzyIntroActive) {
        "99"
    } else {
        "${min(hud.frenzyHitIndex + 1, hud.frenzyTotalHits)}"
    }
    val secondaryTag = if (hud.frenzyIntroActive) GameStrings.frenzyStrikesUnit(hud.language) else "/ ${hud.frenzyTotalHits}"

    val urgencyText = GameStrings.frenzyUrgency(hud.language)

    val panelColors = if (isRightSide) {
        listOf(
            Color.Transparent,
            Color(0xFF1D0206).copy(alpha = 0.72f),
            Color(0xFF42020D).copy(alpha = 0.90f)
        )
    } else {
        listOf(
            Color(0xFF42020D).copy(alpha = 0.90f),
            Color(0xFF1D0206).copy(alpha = 0.72f),
            Color.Transparent
        )
    }
    val panelShape = if (isRightSide) {
        RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
    } else {
        RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp)
    }

    Column(
        modifier = modifier
            .testTag("frenzy_99_terror_overlay")
            .graphicsLayer {
                val t = snapshotState.value.worldTime
                translationX = sin(t * 96f) * (shakeAmp * 0.55f)
                translationY = cos(t * 124f) * (shakeAmp * 0.35f)
            }
            .background(Brush.horizontalGradient(panelColors), panelShape)
            .padding(
                start = if (isRightSide) 16.dp else 10.dp,
                end = if (isRightSide) 10.dp else 16.dp,
                top = 5.dp,
                bottom = 5.dp
            ),
        horizontalAlignment = if (isRightSide) Alignment.End else Alignment.Start
    ) {
        Text(
            text = GameStrings.frenzy99Title(hud.language),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 15.sp,
                letterSpacing = 4.2.sp,
                fontWeight = FontWeight.Black,
                shadow = Shadow(
                    color = Color(0xFF8C0012),
                    offset = Offset(0f, 0f),
                    blurRadius = 14f
                )
            ),
            color = UnblockableRed
        )

        // Giant terrifying top-corner chromatic-aberration numerals — stays high at the top, huge & unmistakable!
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = if (isRightSide) Alignment.CenterEnd else Alignment.CenterStart) {
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 114.sp,
                        lineHeight = 98.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    color = Color(0xFF8C0014).copy(alpha = 0.72f),
                    modifier = Modifier.graphicsLayer {
                        val t = snapshotState.value.worldTime
                        translationX = -(sin(t * 72f) * (4.5f + progress * 6.5f))
                        translationY = -2.5f
                    }
                )
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 114.sp,
                        lineHeight = 98.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    color = UnblockableRed.copy(alpha = 0.78f),
                    modifier = Modifier.graphicsLayer {
                        val t = snapshotState.value.worldTime
                        translationX = sin(t * 72f) * (4.5f + progress * 6.5f)
                        translationY = 3.0f
                    }
                )
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 114.sp,
                        lineHeight = 98.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        shadow = Shadow(
                            color = Color(0xFFFF0024),
                            offset = Offset(0f, 0f),
                            blurRadius = 30f
                        )
                    ),
                    color = Color(0xFFFFEDF0)
                )
            }
            Text(
                text = secondaryTag,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = if (hud.frenzyIntroActive) 26.sp else 30.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                    shadow = Shadow(
                        color = Color(0xFFB3001B),
                        offset = Offset(0f, 0f),
                        blurRadius = 16f
                    )
                ),
                color = Color(0xFFFFB8C2),
                modifier = Modifier.padding(bottom = 14.dp)
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        Box(
            modifier = Modifier
                .width(224.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.85f))
                .border(1.2.dp, UnblockableRed.copy(alpha = 0.88f), RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (hud.frenzyIntroActive) 1f else progress)
                    .background(
                        Brush.horizontalGradient(
                            listOf(SunsetCrimsonDark, UnblockableRed, Color(0xFFFFD8DF))
                        )
                    )
            )
        }

        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = urgencyText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 13.5.sp,
                letterSpacing = 2.4.sp,
                fontWeight = FontWeight.Black
            ),
            color = if (hud.frenzyUrgencyTier >= 3) ParryFlashGold else Color(0xFFFFB5C0)
        )
    }
}

@Composable
private fun MinimalCreamHairline(
    inkColor: Color = Color(0xFF161514).copy(alpha = 0.20f),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(0.8.dp)
            .background(inkColor)
    )
}

@Composable
private fun MinimalCreamCenteredAction(
    text: String,
    onClick: () -> Unit,
    inkColor: Color,
    modifier: Modifier = Modifier,
    primary: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = if (primary) 16.5.sp else 13.sp,
                letterSpacing = if (primary) 4.4.sp else 3.0.sp,
                fontWeight = FontWeight.Normal
            ),
            color = inkColor
        )
        if (primary) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(0.9.dp)
                    .background(inkColor.copy(alpha = 0.56f))
            )
        }
    }
}

@Composable
private fun TitleScreenOverlay(
    selectedBoss: BossType,
    unlockedBossCount: Int,
    hardMode: Boolean,
    language: GameLanguage,
    onSelectBoss: (BossType) -> Unit,
    onToggleHardMode: () -> Unit,
    onSelectLanguage: (GameLanguage) -> Unit,
    onStartBattle: () -> Unit,
    onStartTutorial: () -> Unit
) {
    val paperCream = Color(0xFFF7F4EC)
    val paperCreamEdge = Color(0xFFF1ECE0)
    val sumiBlack = Color(0xFF161514)
    val mutedInk = Color(0xFF7D7870)
    val hairlineInk = sumiBlack.copy(alpha = 0.18f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFFAF8F2), paperCream, paperCreamEdge)
                )
            )
    ) {
        // Quiet minimalist Japanese sumi-ink emblem watermark on the far right (echoing app icon)
        Image(
            painter = painterResource(id = R.drawable.ic_kizil_kilic_minimal_fg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
                .size(230.dp)
                .alpha(0.085f)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 34.dp, top = 20.dp, end = 28.dp, bottom = 14.dp)
        ) {
            // Compact, aesthetic minimalist language switcher at top-right (TR · EN)
            MinimalCreamLanguageToggle(
                language = language,
                inkColor = sumiBlack,
                mutedColor = mutedInk,
                hairlineColor = hairlineInk,
                onSelectLanguage = onSelectLanguage,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("language_switcher")
            )

            // Top-left vertical minimalist menu list
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = GameStrings.appTitle(language),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MarcellusFontFamily,
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        letterSpacing = 5.5.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = sumiBlack
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = GameStrings.menuSubtitle(language),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MarcellusFontFamily,
                        fontSize = 10.5.sp,
                        letterSpacing = 3.2.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = mutedInk
                )

                Spacer(modifier = Modifier.height(12.dp))

                MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(40.dp))

                Spacer(modifier = Modifier.height(10.dp))

                // Boss list stacked vertically from top-left (sequentially unlocked!)
                MinimalCreamBossItem(
                    numeral = "I",
                    name = GameStrings.bossMenuLabel(BossType.CRIMSON_RONIN, language),
                    selected = selectedBoss == BossType.CRIMSON_RONIN,
                    unlocked = BossType.CRIMSON_RONIN.orderNumber <= unlockedBossCount,
                    inkColor = sumiBlack,
                    mutedColor = mutedInk,
                    onClick = { onSelectBoss(BossType.CRIMSON_RONIN) },
                    modifier = Modifier.testTag("select_boss_1")
                )
                MinimalCreamBossItem(
                    numeral = "II",
                    name = GameStrings.bossMenuLabel(BossType.WHITE_KUNOICHI, language),
                    selected = selectedBoss == BossType.WHITE_KUNOICHI,
                    unlocked = BossType.WHITE_KUNOICHI.orderNumber <= unlockedBossCount,
                    inkColor = sumiBlack,
                    mutedColor = mutedInk,
                    onClick = { onSelectBoss(BossType.WHITE_KUNOICHI) },
                    modifier = Modifier.testTag("select_boss_2")
                )
                MinimalCreamBossItem(
                    numeral = "III",
                    name = GameStrings.bossMenuLabel(BossType.MIND_READER, language),
                    selected = selectedBoss == BossType.MIND_READER,
                    unlocked = BossType.MIND_READER.orderNumber <= unlockedBossCount,
                    inkColor = sumiBlack,
                    mutedColor = mutedInk,
                    onClick = { onSelectBoss(BossType.MIND_READER) },
                    modifier = Modifier.testTag("select_boss_3")
                )
                MinimalCreamBossItem(
                    numeral = "IV",
                    name = GameStrings.bossMenuLabel(BossType.CELESTIAL_ANGEL, language),
                    selected = selectedBoss == BossType.CELESTIAL_ANGEL,
                    unlocked = BossType.CELESTIAL_ANGEL.orderNumber <= unlockedBossCount,
                    inkColor = sumiBlack,
                    mutedColor = mutedInk,
                    onClick = { onSelectBoss(BossType.CELESTIAL_ANGEL) },
                    modifier = Modifier.testTag("select_boss_4")
                )
                MinimalCreamBossItem(
                    numeral = "V",
                    name = GameStrings.bossMenuLabel(BossType.COSMIC_ENTITY, language),
                    selected = selectedBoss == BossType.COSMIC_ENTITY,
                    unlocked = BossType.COSMIC_ENTITY.orderNumber <= unlockedBossCount,
                    inkColor = sumiBlack,
                    mutedColor = mutedInk,
                    onClick = { onSelectBoss(BossType.COSMIC_ENTITY) },
                    modifier = Modifier.testTag("select_boss_5")
                )

                Spacer(modifier = Modifier.height(12.dp))

                MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(40.dp))

                Spacer(modifier = Modifier.height(12.dp))

                // Minimalist Hard Mode difficulty toggle
                val hardModeInteraction = remember { MutableInteractionSource() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(
                            interactionSource = hardModeInteraction,
                            indication = null,
                            onClick = onToggleHardMode
                        )
                        .padding(vertical = 3.dp)
                        .testTag("toggle_hard_mode_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(
                                if (hardMode) Color(0xFF9E1A2B) else Color.Transparent,
                                CircleShape
                            )
                            .border(
                                width = 1.1.dp,
                                color = if (hardMode) Color(0xFF9E1A2B) else mutedInk,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = GameStrings.hardModeToggle(language, hardMode),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MarcellusFontFamily,
                            fontSize = 11.5.sp,
                            letterSpacing = 2.4.sp,
                            fontWeight = if (hardMode) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (hardMode) Color(0xFF9E1A2B) else mutedInk
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary start action shifted comfortably lower (sound toggle removed)
                MinimalCreamListAction(
                    text = GameStrings.startBattle(language),
                    inkColor = sumiBlack,
                    primary = true,
                    onClick = onStartBattle,
                    modifier = Modifier.testTag("start_battle_button")
                )
            }

            // Quiet bottom-left control guide
            Text(
                text = GameStrings.titleControlGuide(language),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = mutedInk.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.BottomStart)
            )

            // Quiet bottom-right replay tutorial link
            MinimalCreamListAction(
                text = GameStrings.tutorialButton(language),
                inkColor = mutedInk,
                primary = false,
                onClick = onStartTutorial,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .testTag("title_tutorial_button")
            )
        }
    }
}

@Composable
private fun MinimalCreamLanguageToggle(
    language: GameLanguage,
    inkColor: Color,
    mutedColor: Color,
    hairlineColor: Color,
    onSelectLanguage: (GameLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val trInteraction = remember { MutableInteractionSource() }
    val enInteraction = remember { MutableInteractionSource() }
    val crimsonDot = Color(0xFF9E1A2B)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .border(0.8.dp, hairlineColor, RoundedCornerShape(2.dp))
            .background(Color(0xFFFAF8F2).copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        val isTr = language == GameLanguage.TR
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable(
                    interactionSource = trInteraction,
                    indication = null,
                    onClick = { onSelectLanguage(GameLanguage.TR) }
                )
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .testTag("lang_tr_button")
        ) {
            Text(
                text = "TR",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 10.5.sp,
                    letterSpacing = 2.0.sp,
                    fontWeight = if (isTr) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isTr) inkColor else mutedColor.copy(alpha = 0.78f)
            )
            Box(
                modifier = Modifier
                    .padding(top = 1.5.dp)
                    .width(12.dp)
                    .height(1.dp)
                    .background(if (isTr) crimsonDot else Color.Transparent)
            )
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(0.8.dp)
                .height(11.dp)
                .background(hairlineColor)
        )

        val isEn = language == GameLanguage.EN
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable(
                    interactionSource = enInteraction,
                    indication = null,
                    onClick = { onSelectLanguage(GameLanguage.EN) }
                )
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .testTag("lang_en_button")
        ) {
            Text(
                text = "EN",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 10.5.sp,
                    letterSpacing = 2.0.sp,
                    fontWeight = if (isEn) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isEn) inkColor else mutedColor.copy(alpha = 0.78f)
            )
            Box(
                modifier = Modifier
                    .padding(top = 1.5.dp)
                    .width(12.dp)
                    .height(1.dp)
                    .background(if (isEn) crimsonDot else Color.Transparent)
            )
        }
    }
}

@Composable
private fun MinimalCreamBossItem(
    numeral: String,
    name: String,
    selected: Boolean,
    unlocked: Boolean,
    inkColor: Color,
    mutedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .then(
                if (unlocked) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 4.5.dp, horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier.width(18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selected && unlocked) {
                Box(
                    modifier = Modifier
                        .width(11.dp)
                        .height(1.dp)
                        .background(inkColor)
                )
            } else if (!unlocked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = mutedColor.copy(alpha = 0.42f),
                    modifier = Modifier.size(11.dp)
                )
            }
        }
        Text(
            text = numeral,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 12.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.Normal
            ),
            color = when {
                !unlocked -> mutedColor.copy(alpha = 0.34f)
                selected -> inkColor
                else -> mutedColor.copy(alpha = 0.72f)
            },
            modifier = Modifier.width(28.dp)
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 15.5.sp,
                letterSpacing = 3.4.sp,
                fontWeight = FontWeight.Normal
            ),
            color = when {
                !unlocked -> mutedColor.copy(alpha = 0.34f)
                selected -> inkColor
                else -> mutedColor.copy(alpha = 0.78f)
            }
        )
    }
}

@Composable
private fun MinimalCreamListAction(
    text: String,
    inkColor: Color,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = if (primary) 16.sp else 12.5.sp,
                letterSpacing = if (primary) 4.2.sp else 2.8.sp,
                fontWeight = FontWeight.Normal
            ),
            color = inkColor
        )
        if (primary) {
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(0.9.dp)
                    .background(inkColor.copy(alpha = 0.58f))
            )
        }
    }
}

@Composable
private fun TutorialOverlay(
    step: TutorialStep,
    progress: Int,
    target: Int,
    feedbackText: String,
    feedbackIsError: Boolean,
    language: GameLanguage,
    onSkip: () -> Unit
) {
    val sumiBlack = Color(0xFF161514)
    val mutedInk = Color(0xFF7D7870)
    val crimsonInk = Color(0xFF8B1726)
    val sageInk = Color(0xFF277A52)
    val hairlineInk = sumiBlack.copy(alpha = 0.22f)

    val stepOrdinal = when (step) {
        TutorialStep.PARRY_TIMING -> "I  /  VI"
        TutorialStep.PARRY_COMBO -> "II  /  VI"
        TutorialStep.ATTACK -> "III  /  VI"
        TutorialStep.JUMP_SHOCKWAVE -> "IV  /  VI"
        TutorialStep.CROUCH_BEAM -> "V  /  VI"
        TutorialStep.DODGE_SWIPE -> "VI  /  VI"
        TutorialStep.COMPLETE -> GameStrings.tutorialCompleteOrdinal(language)
    }
    val stepTitle = GameStrings.tutorialStepTitle(step, language)
    val mainGuide = GameStrings.tutorialStepInstruction(step, language)
    val emphasisNote = GameStrings.tutorialStepSubHint(step, language).ifBlank { null }

    // Outer Box stays touch-transparent so every tap/swipe goes straight to live practice Canvas!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("tutorial_overlay")
    ) {
        // Quiet emblem watermark echoing the minimalist cream menu
        Image(
            painter = painterResource(id = R.drawable.ic_kizil_kilic_minimal_fg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
                .size(200.dp)
                .alpha(0.055f)
        )

        // Quiet top-right skip button
        MinimalCreamListAction(
            text = GameStrings.tutorialSkip(language),
            inkColor = mutedInk,
            primary = false,
            onClick = onSkip,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("tutorial_skip_button")
        )

        // Top-left aesthetic instruction calligraphy (leaves center arena clear for boss leaps & combat!)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 6.dp)
                .widthIn(max = 380.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = GameStrings.tutorialHeader(stepOrdinal, language),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 3.0.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = mutedInk,
                textAlign = TextAlign.Start
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = stepTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 18.sp,
                    letterSpacing = 4.4.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = sumiBlack,
                textAlign = TextAlign.Start
            )

            Spacer(modifier = Modifier.height(5.dp))
            MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(84.dp))
            Spacer(modifier = Modifier.height(7.dp))

            Text(
                text = mainGuide,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 13.5.sp,
                    letterSpacing = 2.0.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = sumiBlack,
                textAlign = TextAlign.Start
            )

            if (emphasisNote != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = emphasisNote,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MarcellusFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = 2.2.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = crimsonInk,
                    textAlign = TextAlign.Start
                )
            }

            if (step != TutorialStep.COMPLETE && target > 1) {
                Spacer(modifier = Modifier.height(7.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until target) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (i < progress) sumiBlack else sumiBlack.copy(alpha = 0.20f))
                        )
                    }
                }
            }

            if (feedbackText.isNotBlank()) {
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = feedbackText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MarcellusFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = 2.0.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = if (feedbackIsError) crimsonInk else sageInk,
                    textAlign = TextAlign.Start
                )
            }
        }

        // Quiet bottom-center whisper bar
        Text(
            text = GameStrings.tutorialControlFooter(language),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontWeight = FontWeight.Normal
            ),
            color = mutedInk.copy(alpha = 0.80f),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun BossIntroCreamOverlay(
    bossType: BossType,
    bossTitle: String,
    bossName: String,
    hardMode: Boolean,
    language: GameLanguage,
    onTapToSkip: () -> Unit
) {
    val paperTop = Color(0xFFFAF8F2)
    val paperCream = Color(0xFFF7F4EC)
    val paperEdge = Color(0xFFF1ECE0)
    val sumiBlack = Color(0xFF161514)
    val mutedInk = Color(0xFF7D7870)
    val hairlineInk = sumiBlack.copy(alpha = 0.22f)
    val order = bossType.orderNumber
    val total = BossType.entries.size
    val subtitle = GameStrings.bossIntroSubtitle(order, total, hardMode, language)
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(paperTop, paperCream, paperEdge)))
            .clickable(interactionSource = interaction, indication = null, onClick = onTapToSkip)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("boss_intro_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_kizil_kilic_minimal_fg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
                .size(230.dp)
                .alpha(0.08f)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Text(
                text = "$order  /  $total",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 40.sp,
                    letterSpacing = 10.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = sumiBlack
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 11.5.sp,
                    letterSpacing = 3.8.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = mutedInk
            )

            Spacer(modifier = Modifier.height(14.dp))
            MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(108.dp))
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "$bossTitle  ·  $bossName",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 18.sp,
                    letterSpacing = 4.8.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = sumiBlack,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PauseOverlay(
    language: GameLanguage,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    val paperTop = Color(0xFFFAF8F2).copy(alpha = 0.94f)
    val paperMid = Color(0xFFF7F4EC).copy(alpha = 0.95f)
    val paperEdge = Color(0xFFF1ECE0).copy(alpha = 0.96f)
    val sumiBlack = Color(0xFF161514)
    val mutedInk = Color(0xFF7D7870)
    val hairlineInk = sumiBlack.copy(alpha = 0.20f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(paperTop, paperMid, paperEdge)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_kizil_kilic_minimal_fg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
                .size(210.dp)
                .alpha(0.065f)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = GameStrings.statusPaused(language),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 26.sp,
                    letterSpacing = 7.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = sumiBlack
            )

            MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(120.dp))

            Spacer(modifier = Modifier.height(10.dp))

            MinimalCreamCenteredAction(
                text = GameStrings.btnResume(language),
                onClick = onResume,
                inkColor = sumiBlack,
                primary = true,
                modifier = Modifier.testTag("resume_button")
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalCreamCenteredAction(
                    text = GameStrings.btnRestart(language),
                    onClick = onRestart,
                    inkColor = mutedInk,
                    modifier = Modifier.testTag("pause_restart_button")
                )
                Box(
                    modifier = Modifier
                        .width(0.8.dp)
                        .height(14.dp)
                        .background(hairlineInk)
                )
                MinimalCreamCenteredAction(
                    text = GameStrings.btnMainMenu(language),
                    onClick = onMainMenu,
                    inkColor = mutedInk,
                    modifier = Modifier.testTag("pause_menu_button")
                )
            }
        }
    }
}

@Composable
private fun DuelResultOverlay(
    bossType: BossType,
    stats: CombatStats,
    isVictory: Boolean,
    language: GameLanguage,
    onRematch: () -> Unit,
    onNextBoss: () -> Unit,
    onMainMenu: () -> Unit
) {
    val paperTop = Color(0xFFFAF8F2)
    val paperCream = Color(0xFFF7F4EC)
    val paperEdge = Color(0xFFF1ECE0)
    val sumiBlack = Color(0xFF161514)
    val mutedInk = Color(0xFF7D7870)
    val hankoCrimson = Color(0xFF8B1726)
    val titleColor = if (isVictory) sumiBlack else hankoCrimson
    val hairlineInk = (if (isVictory) sumiBlack else hankoCrimson).copy(alpha = 0.22f)
    val seconds = stats.elapsedSec.toInt()
    val formattedTime = "%02d:%02d".format(seconds / 60, seconds % 60)
    val showNextBoss = isVictory && bossType != BossType.COSMIC_ENTITY

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(paperTop, paperCream, paperEdge)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        // Quiet minimalist Japanese sumi-ink emblem watermark echoing TitleScreenOverlay
        Image(
            painter = painterResource(id = R.drawable.ic_kizil_kilic_minimal_fg),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
                .size(230.dp)
                .alpha(0.08f)
        )

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isVictory) GameStrings.statusVictory(language) else GameStrings.statusDefeat(language),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 36.sp,
                    letterSpacing = 9.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = titleColor
            )

            Spacer(modifier = Modifier.height(8.dp))
            MinimalCreamHairline(inkColor = hairlineInk, modifier = Modifier.width(128.dp))
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (!isVictory) {
                    GameStrings.defeatSubtitle(language)
                } else {
                    GameStrings.victorySubtitle(bossType, language)
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MarcellusFontFamily,
                    fontSize = 13.5.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = mutedInk,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Minimalist borderless stats row styled in warm cream & sumi ink
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalStatItem(GameStrings.statDuration(language), formattedTime, sumiBlack, mutedInk)
                MinimalStatItem(GameStrings.statParries(language), stats.perfectParries.toString(), sumiBlack, mutedInk)
                MinimalStatItem(GameStrings.statCounters(language), stats.slowMoCounters.toString(), sumiBlack, mutedInk)
                MinimalStatItem(GameStrings.statMaxStreak(language), stats.maxParryStreak.toString(), sumiBlack, mutedInk)
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (showNextBoss) {
                MinimalCreamCenteredAction(
                    text = GameStrings.nextBossButton(bossType, language),
                    onClick = onNextBoss,
                    inkColor = sumiBlack,
                    primary = true,
                    modifier = Modifier.testTag("next_boss_button")
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalCreamCenteredAction(
                    text = GameStrings.btnRematch(language),
                    onClick = onRematch,
                    inkColor = if (!showNextBoss) titleColor else mutedInk,
                    primary = !showNextBoss,
                    modifier = Modifier.testTag("rematch_button")
                )
                Box(
                    modifier = Modifier
                        .width(0.8.dp)
                        .height(14.dp)
                        .background(sumiBlack.copy(alpha = 0.20f))
                )
                MinimalCreamCenteredAction(
                    text = GameStrings.btnMainMenu(language),
                    onClick = onMainMenu,
                    inkColor = mutedInk,
                    modifier = Modifier.testTag("result_menu_button")
                )
            }
        }
    }
}

@Composable
private fun MinimalStatItem(
    label: String,
    value: String,
    inkColor: Color,
    mutedColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 20.sp,
                letterSpacing = 1.6.sp,
                fontWeight = FontWeight.Normal
            ),
            color = inkColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MarcellusFontFamily,
                fontSize = 9.5.sp,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.Normal
            ),
            color = mutedColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
