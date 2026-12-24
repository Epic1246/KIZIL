package com.example.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMartialArts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import com.example.game.model.BossAction
import com.example.game.model.BossType
import com.example.game.model.CombatSnapshot
import com.example.game.model.ScreenMode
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
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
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

    // 60+ FPS frame-synced combat loop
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
    BackHandler(enabled = snapshot.screenMode != ScreenMode.TITLE) {
        when (snapshot.screenMode) {
            ScreenMode.PLAYING -> viewModel.togglePause()
            ScreenMode.PAUSED -> viewModel.togglePause()
            ScreenMode.VICTORY, ScreenMode.DEFEAT -> viewModel.returnToTitle()
            ScreenMode.TITLE -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DuskDeepVoid)
    ) {
        // 1. Live Interactive Sunset Silhouette Arena Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("combat_arena_canvas")
                .combatControls(
                    enabled = snapshot.screenMode == ScreenMode.PLAYING,
                    onLeftParryTap = { comp -> viewModel.onParryTap(comp) },
                    onRightAttackTap = { viewModel.onAttackTap() },
                    onSwipeUp = { viewModel.onJumpSwipe() },
                    onSwipeDown = { viewModel.onCrouchSwipe() },
                    onSwipeLeft = { viewModel.onDodgeLeft() },
                    onSwipeRight = { viewModel.onDodgeRight() }
                )
        ) {
            renderArena(
                snapshot = snapshot,
                backdropBitmap = backdropBitmap,
                spriteBank = spriteBank
            )
        }

        // 2. Floating World-Space Callouts + Compact Overhead Boss Combo Box (1/3) + 3s Stagger Bar
        if (snapshot.screenMode != ScreenMode.TITLE) {
            if (snapshot.boss.action == BossAction.SWORD_COMBO && snapshot.screenMode == ScreenMode.PLAYING) {
                BossOverheadComboBadge(snapshot = snapshot)
            }
            if (snapshot.boss.action == BossAction.STAGGERED && snapshot.screenMode == ScreenMode.PLAYING) {
                BossOverheadStaggerBadge(snapshot = snapshot)
            }
            if (snapshot.callouts.isNotEmpty()) {
                FloatingCalloutsLayer(snapshot = snapshot)
            }
        }

        // 3. In-Combat Cinematic HUD
        if (snapshot.screenMode != ScreenMode.TITLE) {
            CombatHudOverlay(
                snapshot = snapshot,
                onPauseClick = { viewModel.togglePause() },
                onSoundToggle = { viewModel.toggleSound() }
            )
        }

        // 4. Dynamic Phase Transition Banner (Phase II / Phase III)
        AnimatedVisibility(
            visible = snapshot.phase2BannerTimer > 0f && snapshot.screenMode == ScreenMode.PLAYING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            PhaseTransitionBanner(
                title = snapshot.phaseBannerTitle.ifBlank { stringResource(R.string.boss_1_phase2_banner) },
                subtitle = snapshot.phaseBannerSubtitle.ifBlank { "KILIÇLAR HIZLANDI — DÖRTLÜ FIRTINA AÇILDI" },
                isWhiteKunoichi = snapshot.bossType == BossType.WHITE_KUNOICHI
            )
        }

        // 5. Title Overlay (Anime-Styled Boss I & Boss II Selector)
        AnimatedVisibility(
            visible = snapshot.screenMode == ScreenMode.TITLE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            TitleScreenOverlay(
                selectedBoss = snapshot.bossType,
                soundEnabled = snapshot.soundEnabled,
                worldTime = snapshot.worldTime,
                onSelectBoss = { viewModel.selectBoss(it) },
                onStartBattle = { viewModel.startBattle() },
                onToggleSound = { viewModel.toggleSound() }
            )
        }

        // 6. Pause Overlay
        AnimatedVisibility(
            visible = snapshot.screenMode == ScreenMode.PAUSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            PauseOverlay(
                onResume = { viewModel.togglePause() },
                onRestart = { viewModel.startBattle() },
                onMainMenu = { viewModel.returnToTitle() }
            )
        }

        // 7. Victory / Defeat Overlay
        AnimatedVisibility(
            visible = snapshot.screenMode == ScreenMode.VICTORY || snapshot.screenMode == ScreenMode.DEFEAT,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            DuelResultOverlay(
                snapshot = snapshot,
                isVictory = snapshot.screenMode == ScreenMode.VICTORY,
                onRematch = { viewModel.startBattle() },
                onNextBoss = { viewModel.startBattleForBoss(BossType.WHITE_KUNOICHI) },
                onMainMenu = { viewModel.returnToTitle() }
            )
        }
    }
}

@Composable
private fun BossOverheadComboBadge(snapshot: CombatSnapshot) {
    val activePattern = snapshot.boss.activePattern ?: return
    val total = activePattern.hits.size
    if (total <= 0) return
    val currentNum = min(snapshot.boss.currentHitIndex + 1, total)
    val isParried = snapshot.boss.comboParriedCount >= currentNum
    val headOffsetY = if (snapshot.bossType == BossType.WHITE_KUNOICHI) 210f else 230f

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val cam = snapshot.camera
        val baseScale = (hPx / 320f) * cam.zoom
        val groundY = hPx * 0.82f + (cam.y - 102f) * baseScale * 0.45f

        val rawSx = wPx * 0.5f + (snapshot.boss.x - cam.x) * baseScale
        val rawSy = groundY - (snapshot.boss.y + headOffsetY) * baseScale
        val clampedSx = rawSx.coerceIn(48f, (wPx - 48f).coerceAtLeast(48f))
        val clampedSy = rawSy.coerceIn(60f, (hPx - 44f).coerceAtLeast(60f))

        var badgeWidthPx by remember { mutableIntStateOf(0) }
        var badgeHeightPx by remember { mutableIntStateOf(0) }

        val borderAccent = if (isParried) ParryFlashGold else Color(0xFFFFD866)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .onSizeChanged {
                    badgeWidthPx = it.width
                    badgeHeightPx = it.height
                }
                .offset {
                    IntOffset(
                        (clampedSx - badgeWidthPx * 0.5f).roundToInt(),
                        (clampedSy - badgeHeightPx * 0.5f).roundToInt()
                    )
                }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1A0710).copy(alpha = 0.96f),
                            Color(0xFF0A050C).copy(alpha = 0.96f)
                        )
                    ),
                    RoundedCornerShape(4.dp)
                )
                .border(1.5.dp, borderAccent, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("boss_combo_counter")
        ) {
            Text(
                text = "$currentNum/$total",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    shadow = Shadow(
                        color = if (isParried) ParryFlashGold else SunsetCrimson,
                        offset = Offset(0f, 0f),
                        blurRadius = 10f
                    )
                ),
                color = if (isParried) ParryFlashGold else Color(0xFFFFFDF2)
            )
        }
    }
}

@Composable
private fun BossOverheadStaggerBadge(snapshot: CombatSnapshot) {
    val boss = snapshot.boss
    val remaining = (boss.actionDuration - boss.actionTimer).coerceAtLeast(0f)
    val frac = (remaining / boss.actionDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val cam = snapshot.camera
        val baseScale = (hPx / 320f) * cam.zoom
        val groundY = hPx * 0.82f + (cam.y - 102f) * baseScale * 0.45f

        val rawSx = wPx * 0.5f + (boss.x - cam.x) * baseScale
        val rawSy = groundY - (boss.y + 238f) * baseScale
        val clampedSx = rawSx.coerceIn(72f, (wPx - 72f).coerceAtLeast(72f))
        val clampedSy = rawSy.coerceIn(66f, (hPx - 48f).coerceAtLeast(66f))

        var badgeWidthPx by remember { mutableIntStateOf(0) }
        var badgeHeightPx by remember { mutableIntStateOf(0) }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .onSizeChanged {
                    badgeWidthPx = it.width
                    badgeHeightPx = it.height
                }
                .offset {
                    IntOffset(
                        (clampedSx - badgeWidthPx * 0.5f).roundToInt(),
                        (clampedSy - badgeHeightPx * 0.5f).roundToInt()
                    )
                }
                .background(DuskDeepVoid.copy(alpha = 0.82f), RoundedCornerShape(7.dp))
                .border(1.dp, ParryFlashGold.copy(alpha = 0.85f), RoundedCornerShape(7.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("boss_stagger_badge")
        ) {
            Text(
                text = "SERSEMLEDİ ${String.format("%.1f", remaining)}s",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                ),
                color = ParryFlashGold
            )
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .background(Brush.horizontalGradient(listOf(SunsetEmberOrange, ParryFlashGold)))
                )
            }
        }
    }
}

@Composable
private fun FloatingCalloutsLayer(snapshot: CombatSnapshot) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val cam = snapshot.camera
        val baseScale = (hPx / 320f) * cam.zoom
        val groundY = hPx * 0.82f + (cam.y - 102f) * baseScale * 0.45f

        for (c in snapshot.callouts) {
            val sx = wPx * 0.5f + (c.x - cam.x) * baseScale
            val sy = groundY - c.y * baseScale
            val alpha = (c.life / c.maxLife).coerceIn(0f, 1f)

            Text(
                text = c.text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = (16f * c.scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = c.color.copy(alpha = alpha),
                modifier = Modifier
                    .offset { IntOffset((sx - 90f).roundToInt(), (sy - 18f).roundToInt()) }
                    .widthIn(min = 180.dp)
                    .alpha(alpha),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CombatHudOverlay(
    snapshot: CombatSnapshot,
    onPauseClick: () -> Unit,
    onSoundToggle: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // TOP BAR: Player HP (Left) + Boss 1 HP & Combo Parry Pips (Right) + Utility Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Player Vitality + Quick Controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onPauseClick,
                    modifier = Modifier
                        .testTag("pause_button")
                        .background(DuskDeepVoid.copy(alpha = 0.55f), CircleShape)
                        .border(1.dp, SunsetGold.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = stringResource(R.string.cd_pause_button),
                        tint = SunsetCreamText,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onSoundToggle,
                    modifier = Modifier
                        .testTag("sound_toggle_button")
                        .background(DuskDeepVoid.copy(alpha = 0.55f), CircleShape)
                        .border(1.dp, SunsetGold.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (snapshot.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = stringResource(R.string.cd_sound_toggle),
                        tint = SunsetGold,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Column(modifier = Modifier.width(184.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SAVAŞÇI",
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetPaleGold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (snapshot.player.healFlashTimer > 0.02f) {
                                Text(
                                    text = "+5",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color(0xFF5CF2A0)
                                )
                            }
                            Text(
                                text = "${snapshot.player.hp}/${snapshot.player.maxHp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetCreamText
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(DuskDeepVoid.copy(alpha = 0.85f))
                            .border(
                                1.dp,
                                if (snapshot.player.healFlashTimer > 0.05f) Color(0xFF5CF2A0) else SunsetGold.copy(alpha = 0.55f),
                                RoundedCornerShape(3.dp)
                            )
                    ) {
                        val ratio = (snapshot.player.hp.toFloat() / snapshot.player.maxHp).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .background(
                                    Brush.horizontalGradient(
                                        if (snapshot.player.healFlashTimer > 0.05f) {
                                            listOf(Color(0xFF1F9D63), Color(0xFF5CF2A0), SunsetPaleGold)
                                        } else {
                                            listOf(SunsetCrimsonDark, PlayerHpCrimson, SunsetEmberOrange)
                                        }
                                    )
                                )
                        )
                    }
                }
            }

            // Right: Boss Nameplate, Multi-Phase Health Bar (2-Phase or 3-Phase), and Twin Clone Badge
            Column(
                modifier = Modifier.widthIn(min = 250.dp, max = 360.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (snapshot.boss.phase >= 2) {
                        val phaseLabel = if (snapshot.boss.phase >= 3) "FAZ III" else "FAZ II"
                        val badgeBg = if (snapshot.boss.phase >= 3) Color(0xFFFFEDF1) else BossPhase2Flame
                        val badgeFg = if (snapshot.boss.phase >= 3) Color(0xFF960018) else DuskDeepVoid
                        Text(
                            text = phaseLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                            color = badgeFg,
                            modifier = Modifier
                                .background(badgeBg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${snapshot.bossTitle} — ${snapshot.bossName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (snapshot.bossType == BossType.WHITE_KUNOICHI) Color(0xFFF6F9FF) else SunsetPaleGold
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                // Boss HP Bar with Phase Threshold Notches (1 notch at 50% for Boss 1, 2 notches at 66% & 33% for Boss 2)
                val isKunoichi = snapshot.bossType == BossType.WHITE_KUNOICHI
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(DuskDeepVoid.copy(alpha = 0.88f))
                        .border(
                            1.dp,
                            when {
                                isKunoichi && snapshot.boss.phase >= 3 -> Color(0xFFFFD8E2)
                                isKunoichi -> Color(0xFFE6334D)
                                snapshot.boss.phase >= 2 -> BossPhase2Flame
                                else -> SunsetGold.copy(alpha = 0.65f)
                            },
                            RoundedCornerShape(4.dp)
                        )
                ) {
                    val bossRatio = (snapshot.boss.hp.toFloat() / snapshot.boss.maxHp).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bossRatio)
                            .align(Alignment.CenterEnd)
                            .background(
                                Brush.horizontalGradient(
                                    when {
                                        isKunoichi && snapshot.boss.phase >= 3 -> listOf(Color(0xFFFFFFFF), Color(0xFFFF4D6B), Color(0xFF8C041A))
                                        isKunoichi -> listOf(Color(0xFFF3F7FF), Color(0xFFE52242), Color(0xFF8F061D))
                                        snapshot.boss.phase >= 2 -> listOf(SunsetGold, BossPhase2Flame, SunsetCrimson)
                                        else -> listOf(SunsetEmberOrange, BossHpCrimson, SunsetCrimsonDark)
                                    }
                                )
                            )
                    )
                    if (snapshot.bossTotalPhases >= 3 && snapshot.bossPhase3ThresholdRatio != null) {
                        // Exact 3-phase notches aligned to right-to-left Boss HP bar (Phase II & low-HP Phase III!)
                        val p2 = snapshot.bossPhase2ThresholdRatio.coerceIn(0.25f, 0.85f)
                        val p3 = snapshot.bossPhase3ThresholdRatio.coerceIn(0.05f, p2 - 0.05f)
                        Row(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.weight((1f - p2).coerceAtLeast(0.01f)))
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(SunsetPaleGold.copy(alpha = 0.90f))
                            )
                            Spacer(modifier = Modifier.weight((p2 - p3).coerceAtLeast(0.01f)))
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(Color(0xFFFFD8E2).copy(alpha = 0.96f))
                            )
                            Spacer(modifier = Modifier.weight(p3.coerceAtLeast(0.01f)))
                        }
                    } else {
                        // 50% Phase II threshold notch
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(SunsetPaleGold.copy(alpha = 0.85f))
                        )
                    }
                }

                if (snapshot.twinClone?.active == true && snapshot.screenMode == ScreenMode.PLAYING) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.twin_clone_active_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                        color = Color(0xFFFFD8E0),
                        modifier = Modifier
                            .background(Color(0xFF280610).copy(alpha = 0.80f), RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0xFFE52242).copy(alpha = 0.70f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // TERRIFYING 99-HIT FRENZY TYPOGRAPHY OVERLAY — HUGE & dynamically placed on Boss's side!
        if (snapshot.boss.action == BossAction.FRENZY_99 && snapshot.screenMode == ScreenMode.PLAYING) {
            val bossOnRight = snapshot.boss.x >= snapshot.player.x
            Frenzy99TerrorOverlay(
                snapshot = snapshot,
                isRightSide = bossOnRight,
                modifier = Modifier
                    .align(if (bossOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(
                        start = if (bossOnRight) 0.dp else 4.dp,
                        end = if (bossOnRight) 4.dp else 0.dp,
                        top = 24.dp
                    )
            )
        }

        // BOSS 2 PHASE 3 — 100-CLONE FLYING KICK STORM COUNTER (top-center, clear of zoomed-out arena)
        if (snapshot.boss.action == BossAction.CLONE_STORM_100 && snapshot.screenMode == ScreenMode.PLAYING) {
            CloneStorm100Overlay(
                snapshot = snapshot,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
            )
        }

        // BOTTOM FADING SPLIT-ZONE & SWIPE HINTS (fades away cleanly after opening seconds)
        if (snapshot.controlHintAlpha > 0.02f) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .alpha(snapshot.controlHintAlpha * 0.85f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ControlChip(
                        icon = Icons.Filled.Shield,
                        label = stringResource(R.string.hint_left_parry),
                        accent = ParryFlashGold
                    )
                    ControlChip(
                        icon = Icons.Filled.SportsMartialArts,
                        label = stringResource(R.string.hint_right_attack),
                        accent = SunsetEmberOrange
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hint_swipes),
                    style = MaterialTheme.typography.labelSmall,
                    color = SunsetPaleGold.copy(alpha = 0.85f),
                    modifier = Modifier
                        .background(DuskDeepVoid.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ControlChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .background(DuskDeepVoid.copy(alpha = 0.62f), RoundedCornerShape(10.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SunsetCreamText)
    }
}

@Composable
private fun PhaseTransitionBanner(
    title: String,
    subtitle: String,
    isWhiteKunoichi: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, DuskDeepVoid.copy(alpha = 0.88f), Color.Transparent)
                )
            )
            .padding(horizontal = 48.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 4.sp),
            color = if (isWhiteKunoichi) Color(0xFFFFF2F5) else BossPhase2Flame
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = if (isWhiteKunoichi) Color(0xFFFF6680) else SunsetPaleGold
        )
    }
}

@Composable
private fun CloneStorm100Overlay(
    snapshot: CombatSnapshot,
    modifier: Modifier = Modifier
) {
    val total = snapshot.cloneStormTotal.coerceAtLeast(1)
    val completed = snapshot.cloneStormCompletedCount.coerceIn(0, total)
    val progress = (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .testTag("clone_storm_100_overlay")
            .background(Color(0xFF14050C).copy(alpha = 0.82f), RoundedCornerShape(12.dp))
            .border(1.2.dp, Color(0xFFFF3854).copy(alpha = 0.80f), RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.clone_storm_title),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = CinzelFontFamily,
                letterSpacing = 2.6.sp,
                fontWeight = FontWeight.Black
            ),
            color = Color(0xFFFFC5D0)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (snapshot.cloneStormIntroActive) "100 KLON!" else "$completed / $total",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp
                ),
                color = Color.White
            )
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (snapshot.cloneStormIntroActive) 1f else progress)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFFFFFF), Color(0xFFFF3854), Color(0xFF9C041B))
                            )
                        )
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.clone_storm_hint),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            ),
            color = ParryFlashGold
        )
    }
}

@Composable
private fun Frenzy99TerrorOverlay(
    snapshot: CombatSnapshot,
    isRightSide: Boolean,
    modifier: Modifier = Modifier
) {
    val boss = snapshot.boss
    val t = snapshot.worldTime
    val progress = if (boss.frenzyIntroActive) 0f else (boss.frenzyHitIndex.toFloat() / boss.frenzyTotalHits.toFloat()).coerceIn(0f, 1f)
    val shakeAmp = if (boss.frenzyIntroActive) 7.5f else (3.5f + progress * 9.0f)
    val shakeX = (sin(t * 96f) * shakeAmp).roundToInt()
    val shakeY = (cos(t * 124f) * shakeAmp * 0.62f).roundToInt()
    val ghostShiftX = (sin(t * 72f) * (5.0f + progress * 6.5f)).roundToInt()

    val primaryNum = if (boss.frenzyIntroActive) {
        "99"
    } else {
        "${min(boss.frenzyHitIndex + 1, boss.frenzyTotalHits)}"
    }
    val secondaryTag = if (boss.frenzyIntroActive) "VURUŞ" else "/ ${boss.frenzyTotalHits}"

    val urgencyText = when {
        boss.frenzyIntroActive -> "HAZIRLAN!!"
        boss.frenzyCurrentStrikeDur < 0.16f -> "DURMA!! SPAMLA!!"
        boss.frenzyCurrentStrikeDur < 0.28f -> "HIZLANIYOR!"
        else -> "RİTMİ YAKALA..."
    }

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
            .offset { IntOffset(shakeX, shakeY) }
            .background(Brush.horizontalGradient(panelColors), panelShape)
            .padding(
                start = if (isRightSide) 26.dp else 12.dp,
                end = if (isRightSide) 12.dp else 26.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        horizontalAlignment = if (isRightSide) Alignment.End else Alignment.Start
    ) {
        Text(
            text = stringResource(R.string.frenzy_99_title),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 18.sp,
                letterSpacing = 5.5.sp,
                fontWeight = FontWeight.Black,
                shadow = Shadow(
                    color = Color(0xFF8C0012),
                    offset = Offset(0f, 0f),
                    blurRadius = 12f
                )
            ),
            color = UnblockableRed
        )

        // MONSTROUS layered horror chromatic-aberration numerals dynamically anchored to Boss's side!
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = if (isRightSide) Alignment.CenterEnd else Alignment.CenterStart) {
                // Deep dark crimson horror echo layer
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 124.sp,
                        lineHeight = 112.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    ),
                    color = Color(0xFF8C0014).copy(alpha = 0.65f),
                    modifier = Modifier.offset { IntOffset(-ghostShiftX, -3) }
                )
                // Bright blood-scarlet chromatic aberration ghost
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 124.sp,
                        lineHeight = 112.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    ),
                    color = UnblockableRed.copy(alpha = 0.72f),
                    modifier = Modifier.offset { IntOffset(ghostShiftX, 4) }
                )
                // Searing incandescent bone-white core numeral
                Text(
                    text = primaryNum,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = CinzelFontFamily,
                        fontSize = 124.sp,
                        lineHeight = 112.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        shadow = Shadow(
                            color = Color(0xFFFF0024),
                            offset = Offset(0f, 0f),
                            blurRadius = 28f
                        )
                    ),
                    color = Color(0xFFFFEDF0)
                )
            }
            Text(
                text = secondaryTag,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontSize = if (boss.frenzyIntroActive) 28.sp else 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.5.sp,
                    shadow = Shadow(
                        color = Color(0xFFB3001B),
                        offset = Offset(0f, 0f),
                        blurRadius = 14f
                    )
                ),
                color = Color(0xFFFFB8C2),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Side-aligned Tempo Acceleration Bar
        Box(
            modifier = Modifier
                .width(220.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.85f))
                .border(1.dp, UnblockableRed.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (boss.frenzyIntroActive) (boss.frenzyIntroTimer / 1.35f).coerceIn(0f, 1f) else progress)
                    .background(
                        Brush.horizontalGradient(
                            listOf(SunsetCrimsonDark, UnblockableRed, Color(0xFFFFD8DF))
                        )
                    )
            )
        }

        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = urgencyText,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = CinzelFontFamily,
                fontSize = 15.sp,
                letterSpacing = 2.8.sp,
                fontWeight = FontWeight.Black
            ),
            color = if (boss.frenzyCurrentStrikeDur < 0.20f) ParryFlashGold else Color(0xFFFFB5C0)
        )
    }
}

private val AnimeCutCardShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 3.dp, bottomStart = 3.dp)
private val AnimeCutModalShape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp, topEnd = 4.dp, bottomStart = 4.dp)
private val AnimeCutButtonShape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp, topEnd = 2.dp, bottomStart = 2.dp)

@Composable
private fun AnimeTitleAtmosphereCanvas(worldTime: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Subtle drifting anime sakura petals across the sunlit title canvas
        for (i in 0 until 14) {
            val speed = 0.045f + (i % 4) * 0.014f
            val pxNorm = (1.12f - ((worldTime * speed + i * 0.137f) % 1.24f))
            val pyNorm = ((worldTime * (speed * 0.55f) + i * 0.213f) % 1.16f) - 0.08f
            val sway = sin(worldTime * 2.4f + i * 1.3f) * 16f
            val cx = pxNorm * w + sway
            val cy = pyNorm * h
            val rx = 6.5f + (i % 3) * 2.2f
            val ry = 3.2f + (i % 2) * 1.4f
            val petalColor = if (i % 3 == 0) Color(0xFFFF6E87) else Color(0xFFFFD8E2)
            drawOval(
                color = petalColor.copy(alpha = 0.52f),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f)
            )
        }
    }
}

@Composable
private fun AnimeBrushDivider(
    accent: Color = SunsetCrimson,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.height(10.dp)) {
        val midY = size.height * 0.5f
        val slash = Path().apply {
            moveTo(0f, midY + 1.5f)
            quadraticTo(size.width * 0.35f, midY - 3.0f, size.width * 0.5f, midY - 2.2f)
            quadraticTo(size.width * 0.65f, midY - 1.4f, size.width, midY)
            quadraticTo(size.width * 0.65f, midY + 2.8f, size.width * 0.5f, midY + 2.4f)
            quadraticTo(size.width * 0.35f, midY + 1.8f, 0f, midY + 1.5f)
            close()
        }
        drawPath(
            path = slash,
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, accent.copy(alpha = 0.92f), SunsetGold, accent.copy(alpha = 0.92f), Color.Transparent)
            )
        )
        // Center metallic gold diamond ornament
        val cx = size.width * 0.5f
        val d = 4.2f
        val diamond = Path().apply {
            moveTo(cx, midY - d)
            lineTo(cx + d, midY)
            lineTo(cx, midY + d)
            lineTo(cx - d, midY)
            close()
        }
        drawPath(diamond, color = SunsetPaleGold)
    }
}

@Composable
private fun AnimeKanjiSeal(
    kanji: String,
    accent: Color = SunsetCrimson,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(accent.copy(alpha = 0.18f), RoundedCornerShape(3.dp))
            .border(1.4.dp, accent.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = kanji,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.sp
            ),
            color = Color(0xFFFFD8DF)
        )
    }
}

@Composable
private fun TitleScreenOverlay(
    selectedBoss: BossType,
    soundEnabled: Boolean,
    worldTime: Float,
    onSelectBoss: (BossType) -> Unit,
    onStartBattle: () -> Unit,
    onToggleSound: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0A0612).copy(alpha = 0.38f),
                        Color.Transparent,
                        Color(0xFF0C0510).copy(alpha = 0.62f)
                    )
                )
            )
    ) {
        AnimeTitleAtmosphereCanvas(worldTime = worldTime)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 10.dp)
        ) {
            // Top-left subtle anime version/theme tag
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .background(Color(0xFF100816).copy(alpha = 0.72f), AnimeCutButtonShape)
                    .border(1.dp, SunsetGold.copy(alpha = 0.42f), AnimeCutButtonShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "一騎討ち",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Black),
                    color = SunsetCrimson
                )
                Text(
                    text = "BOSS RUSH",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.8.sp),
                    color = SunsetPaleGold.copy(alpha = 0.88f)
                )
            }

            // Sound toggle top-right (beveled anime lacquer icon button)
            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("title_sound_button")
                    .background(Color(0xFF120918).copy(alpha = 0.76f), AnimeCutButtonShape)
                    .border(1.2.dp, SunsetGold.copy(alpha = 0.55f), AnimeCutButtonShape)
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.cd_sound_toggle),
                    tint = SunsetGold,
                    modifier = Modifier.size(21.dp)
                )
            }

            // Center Anime Crest + Boss Selector + Katana CTA
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.game_subtitle),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        letterSpacing = 4.2.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 5f)
                    ),
                    color = SunsetGold
                )

                // Title with crimson katana brush-slash backing & traditional red Hanko Kanji stamp!
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.width(340.dp).height(46.dp)) {
                        val slashPath = Path().apply {
                            moveTo(size.width * 0.04f, size.height * 0.78f)
                            quadraticTo(size.width * 0.45f, size.height * 0.36f, size.width * 0.96f, size.height * 0.20f)
                            quadraticTo(size.width * 0.52f, size.height * 0.62f, size.width * 0.04f, size.height * 0.78f)
                            close()
                        }
                        drawPath(
                            path = slashPath,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    SunsetCrimson.copy(alpha = 0.78f),
                                    Color(0xFFFF3854).copy(alpha = 0.85f),
                                    Color.Transparent
                                )
                            )
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name).uppercase(),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 36.sp,
                                letterSpacing = 4.5.sp,
                                fontWeight = FontWeight.Black,
                                shadow = Shadow(Color(0xFF42040D), Offset(0f, 3f), 14f)
                            ),
                            color = Color(0xFFFFF8E6)
                        )
                        AnimeKanjiSeal(kanji = "紅剣", accent = Color(0xFFE0203A))
                    }
                }

                AnimeBrushDivider(
                    accent = if (selectedBoss == BossType.WHITE_KUNOICHI) Color(0xFFFF3854) else SunsetCrimson,
                    modifier = Modifier.width(230.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Aesthetic Anime Boss I & Boss II Selector Cards
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BossSelectorChip(
                        kanji = "鬼",
                        tag = "BOSS I • 3 FAZ",
                        name = "KIZIL RONİN KARAN",
                        selected = selectedBoss == BossType.CRIMSON_RONIN,
                        accent = SunsetCrimson,
                        onClick = { onSelectBoss(BossType.CRIMSON_RONIN) },
                        modifier = Modifier.testTag("select_boss_1")
                    )
                    BossSelectorChip(
                        kanji = "影",
                        tag = "BOSS II • 3 FAZ",
                        name = "BEYAZ GÖLGE YUKİNA",
                        selected = selectedBoss == BossType.WHITE_KUNOICHI,
                        accent = Color(0xFFFF3854),
                        isWhiteTheme = true,
                        onClick = { onSelectBoss(BossType.WHITE_KUNOICHI) },
                        modifier = Modifier.testTag("select_boss_2")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Anime Cut-Corner Lacquer Katana CTA Button
                Surface(
                    onClick = onStartBattle,
                    shape = AnimeCutButtonShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, SunsetGold.copy(alpha = 0.88f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .testTag("start_battle_button")
                        .height(48.dp)
                        .widthIn(min = 236.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF7A091B), SunsetCrimson, Color(0xFFE02640), Color(0xFF8C0D22))
                                )
                            )
                            .padding(horizontal = 24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = SunsetPaleGold,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.btn_start_battle),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    letterSpacing = 2.6.sp,
                                    fontWeight = FontWeight.Black,
                                    shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1.5f), 4f)
                                ),
                                color = Color(0xFFFFF8E6)
                            )
                        }
                    }
                }
            }

            // Sleek Anime Ink Control Legend Scroll along bottom edge
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .background(Color(0xFF0E0713).copy(alpha = 0.82f), AnimeCutButtonShape)
                    .border(1.dp, SunsetGold.copy(alpha = 0.42f), AnimeCutButtonShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SOL: BLOK (±150ms)", style = MaterialTheme.typography.labelSmall, color = ParryFlashGold)
                Text("◆", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = SunsetGold.copy(alpha = 0.5f))
                Text("SAĞ: SALDIRI", style = MaterialTheme.typography.labelSmall, color = SunsetEmberOrange)
                Text("◆", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = SunsetGold.copy(alpha = 0.5f))
                Text("↑: ZIPLA", style = MaterialTheme.typography.labelSmall, color = SunsetCreamText)
                Text("◆", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = SunsetGold.copy(alpha = 0.5f))
                Text("↓: EĞİL", style = MaterialTheme.typography.labelSmall, color = ArcaneViolet)
                Text("◆", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = SunsetGold.copy(alpha = 0.5f))
                Text("←/→: KAÇIN", style = MaterialTheme.typography.labelSmall, color = UnblockableRed)
            }
        }
    }
}

@Composable
private fun PauseOverlay(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF1C0918).copy(alpha = 0.72f), Color(0xFF07040B).copy(alpha = 0.88f))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 460.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1F0F1C).copy(alpha = 0.96f), Color(0xFF100814).copy(alpha = 0.97f))
                    ),
                    AnimeCutModalShape
                )
                .border(1.5.dp, SunsetGold.copy(alpha = 0.65f), AnimeCutModalShape)
                .padding(horizontal = 26.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimeKanjiSeal(kanji = "休", accent = SunsetGold)
                Text(
                    text = stringResource(R.string.status_paused),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        letterSpacing = 3.5.sp,
                        fontWeight = FontWeight.Black
                    ),
                    color = SunsetPaleGold
                )
            }

            AnimeBrushDivider(accent = SunsetCrimson, modifier = Modifier.fillMaxWidth(0.78f))

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onResume,
                    shape = AnimeCutButtonShape,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(46.dp)
                        .testTag("resume_button"),
                    border = BorderStroke(1.2.dp, SunsetGold.copy(alpha = 0.75f)),
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson, contentColor = Color(0xFFFFF8E6))
                ) {
                    Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black))
                }
                OutlinedButton(
                    onClick = onRestart,
                    shape = AnimeCutButtonShape,
                    border = BorderStroke(1.dp, SunsetGold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("pause_restart_button")
                ) {
                    Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge, color = SunsetGold)
                }
                OutlinedButton(
                    onClick = onMainMenu,
                    shape = AnimeCutButtonShape,
                    border = BorderStroke(1.dp, SunsetMutedText.copy(alpha = 0.38f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(46.dp)
                        .testTag("pause_menu_button")
                ) {
                    Text(stringResource(R.string.btn_main_menu), style = MaterialTheme.typography.labelLarge, color = SunsetCreamText.copy(alpha = 0.86f))
                }
            }
        }
    }
}

@Composable
private fun BossSelectorChip(
    kanji: String,
    tag: String,
    name: String,
    selected: Boolean,
    accent: Color,
    isWhiteTheme: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgBrush = when {
        selected && isWhiteTheme -> Brush.linearGradient(listOf(Color(0xFF331424).copy(alpha = 0.96f), Color(0xFF190C1C).copy(alpha = 0.96f)))
        selected -> Brush.linearGradient(listOf(Color(0xFF341219).copy(alpha = 0.96f), Color(0xFF160A13).copy(alpha = 0.96f)))
        else -> Brush.linearGradient(listOf(Color(0xFF150C1A).copy(alpha = 0.78f), Color(0xFF0C0711).copy(alpha = 0.78f)))
    }
    val borderColor = when {
        selected && isWhiteTheme -> Color(0xFFFFEBF0)
        selected -> SunsetGold
        else -> SunsetGold.copy(alpha = 0.30f)
    }

    Surface(
        onClick = onClick,
        shape = AnimeCutCardShape,
        color = Color.Transparent,
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, borderColor),
        shadowElevation = if (selected) 8.dp else 2.dp,
        modifier = modifier.heightIn(min = 54.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .background(bgBrush)
                .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp)
        ) {
            // Vertical glowing anime katana selection bar
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(32.dp)
                    .background(
                        if (selected) accent else SunsetGold.copy(alpha = 0.25f),
                        RoundedCornerShape(2.dp)
                    )
            )
            // Character Kanji crest emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .background(
                        if (isWhiteTheme) Color(0xFFFFEDF2).copy(alpha = if (selected) 0.20f else 0.10f)
                        else accent.copy(alpha = if (selected) 0.26f else 0.12f),
                        RoundedCornerShape(4.dp)
                    )
                    .border(
                        1.dp,
                        if (isWhiteTheme) Color(0xFFFF6A82).copy(alpha = 0.85f) else SunsetGold.copy(alpha = 0.65f),
                        RoundedCornerShape(4.dp)
                    )
            ) {
                Text(
                    text = kanji,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Black),
                    color = if (isWhiteTheme) Color(0xFFFFF2F6) else SunsetPaleGold
                )
            }
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = if (isWhiteTheme) Color(0xFFFF6A82) else SunsetEmberOrange
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = if (selected) Color.White else SunsetCreamText.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
private fun DuelResultOverlay(
    snapshot: CombatSnapshot,
    isVictory: Boolean,
    onRematch: () -> Unit,
    onNextBoss: () -> Unit,
    onMainMenu: () -> Unit
) {
    val accent = if (isVictory) SunsetGold else UnblockableRed
    val seconds = snapshot.stats.elapsedSec.toInt()
    val formattedTime = "%02d:%02d".format(seconds / 60, seconds % 60)
    val showNextBoss = isVictory && snapshot.bossType == BossType.CRIMSON_RONIN

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(
                        (if (isVictory) Color(0xFF281312) else Color(0xFF2B060F)).copy(alpha = 0.78f),
                        Color(0xFF07040B).copy(alpha = 0.90f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 540.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF21101C).copy(alpha = 0.96f), Color(0xFF100712).copy(alpha = 0.97f))
                    ),
                    AnimeCutModalShape
                )
                .border(1.6.dp, accent.copy(alpha = 0.80f), AnimeCutModalShape)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimeKanjiSeal(kanji = if (isVictory) "勝" else "敗", accent = accent)
                Text(
                    text = stringResource(if (isVictory) R.string.status_victory else R.string.status_defeat),
                    style = MaterialTheme.typography.displayMedium.copy(
                        letterSpacing = 5.sp,
                        fontWeight = FontWeight.Black,
                        shadow = Shadow(accent.copy(alpha = 0.55f), Offset(0f, 0f), 14f)
                    ),
                    color = accent
                )
            }

            AnimeBrushDivider(accent = accent, modifier = Modifier.fillMaxWidth(0.72f))

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    !isVictory -> stringResource(R.string.defeat_subtitle)
                    snapshot.bossType == BossType.WHITE_KUNOICHI -> stringResource(R.string.victory_boss2_subtitle)
                    else -> stringResource(R.string.victory_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SunsetCreamText.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatPill(stringResource(R.string.stat_duration), formattedTime, Modifier.weight(1f))
                StatPill(stringResource(R.string.stat_parries), snapshot.stats.perfectParries.toString(), Modifier.weight(1f))
                StatPill(stringResource(R.string.stat_counters), snapshot.stats.slowMoCounters.toString(), Modifier.weight(1f))
                StatPill(stringResource(R.string.stat_max_streak), snapshot.stats.maxParryStreak.toString(), Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (showNextBoss) {
                Button(
                    onClick = onNextBoss,
                    shape = AnimeCutButtonShape,
                    border = BorderStroke(1.4.dp, Color(0xFFFF3854)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("next_boss_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF6F8FC),
                        contentColor = Color(0xFFB50723)
                    )
                ) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_next_boss_yukina),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                    )
                }
                Spacer(modifier = Modifier.height(9.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onMainMenu,
                    shape = AnimeCutButtonShape,
                    border = BorderStroke(1.dp, SunsetGold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("result_menu_button")
                ) {
                    Text(stringResource(R.string.btn_main_menu), style = MaterialTheme.typography.labelLarge, color = SunsetCreamText)
                }
                Button(
                    onClick = onRematch,
                    shape = AnimeCutButtonShape,
                    border = BorderStroke(1.2.dp, SunsetGold.copy(alpha = 0.78f)),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(46.dp)
                        .testTag("rematch_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetCrimson, contentColor = Color(0xFFFFF8E6))
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_rematch), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black))
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(Color(0xFF0E0713).copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .border(1.dp, SunsetGold.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Black),
            color = SunsetPaleGold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = SunsetMutedText,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
