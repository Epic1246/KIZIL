package com.example.game.engine

import androidx.compose.ui.graphics.Color
import com.example.game.boss.BossDefinition
import com.example.game.boss.CrimsonRoninBoss
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class CombatEngine(
    private val bossDef: BossDefinition = CrimsonRoninBoss,
    private val onSoundEvent: (CombatSoundEvent) -> Unit = {}
) {
    companion object {
        const val ARENA_HALF_WIDTH = 440f
        const val MIN_CHAR_SEPARATION = 66f
        const val MELEE_ENGAGE_DISTANCE = 158f
        const val PLAYER_ATTACK_REACH = 185f
        const val BOSS_SWORD_REACH = 195f

        // Exact -100ms / +100ms (200ms total) parry timing window
        const val PARRY_EARLY_WINDOW_SEC = 0.105f
        const val PARRY_LATE_GRACE_SEC = 0.100f
        const val PARRY_WHIFF_DURATION_SEC = 0.24f

        // Fast, athletic jump arc (~0.72s airtime, ~225u peak) that cleanly vaults shockwaves
        const val JUMP_INITIAL_VY = 1240f
        const val GRAVITY = 3420f

        const val CROUCH_DURATION_SEC = 0.80f
        const val DODGE_DURATION_SEC = 0.29f
        const val DODGE_IFRAMES_SEC = 0.23f
        const val DODGE_SPEED = 780f

        const val SLOWMO_COUNTER_DURATION_SEC = 1.48f
    }

    private val rng = Random(System.currentTimeMillis())
    private var hitstopTimer = 0f
    private var nextId = 1L
    private var patternIndexHint = 0
    private var state = createInitialSnapshot(ScreenMode.TITLE, StrikeTimingPreset.BALANCED_ARC)

    fun getSnapshot(): CombatSnapshot = state

    private fun createInitialSnapshot(
        mode: ScreenMode,
        preset: StrikeTimingPreset = state.strikeTimingPreset
    ): CombatSnapshot {
        val embers = List(28) { spawnAmbientEmber(randomX = true, isPhase2 = false) }
        return CombatSnapshot(
            screenMode = mode,
            bossTitle = bossDef.title,
            bossName = bossDef.name,
            player = PlayerState(
                x = -135f,
                y = 0f,
                facing = 1f,
                hp = 100,
                maxHp = 100,
                scarf = List(7) { ScarfNode(-135f - it * 11f, 134f) }
            ),
            boss = BossState(
                x = 145f,
                y = 0f,
                facing = -1f,
                hp = bossDef.maxHp,
                maxHp = bossDef.maxHp,
                phase = 1,
                attackCooldown = 0.85f,
                cloak = List(8) { ScarfNode(145f + it * 13f, 152f) }
            ),
            ambientEmbers = embers,
            controlHintAlpha = 1f,
            strikeTimingPreset = preset
        )
    }

    fun selectStrikeTimingPreset(preset: StrikeTimingPreset) {
        state = state.copy(strikeTimingPreset = preset)
    }

    fun startNewBattle() {
        hitstopTimer = 0f
        patternIndexHint = 0
        state = createInitialSnapshot(ScreenMode.PLAYING, state.strikeTimingPreset)
    }

    fun returnToTitle() {
        hitstopTimer = 0f
        state = createInitialSnapshot(ScreenMode.TITLE, state.strikeTimingPreset)
    }

    fun togglePause() {
        state = when (state.screenMode) {
            ScreenMode.PLAYING -> state.copy(screenMode = ScreenMode.PAUSED)
            ScreenMode.PAUSED -> state.copy(screenMode = ScreenMode.PLAYING)
            else -> state
        }
    }

    fun toggleSound(): Boolean {
        val next = !state.soundEnabled
        state = state.copy(soundEnabled = next)
        return next
    }

    private fun emitSound(event: CombatSoundEvent) {
        if (state.soundEnabled) onSoundEvent(event)
    }

    // ------------------------------------------------------------------------
    // PLAYER INPUT HANDLERS
    // ------------------------------------------------------------------------

    fun onParryInput(tapLatencyCompensationSec: Float = 0f) {
        if (state.screenMode != ScreenMode.PLAYING) return
        val p = state.player
        if (p.action == PlayerAction.DEAD || p.action == PlayerAction.SLOWMO_COUNTER) return

        state = state.copy(leftZonePulse = 1f)

        // 1. Check LATE (-100ms) grace buffer first!
        val pending = state.pendingImpact
        if (pending != null && (pending.remainingSec + tapLatencyCompensationSec) >= 0f &&
            p.action != PlayerAction.PARRY_WHIFF
        ) {
            resolveSuccessfulParry(pending)
            return
        }

        // Cannot start fresh parry if currently whiffed, hurt, mid-air, or mid-dodge
        if (p.action == PlayerAction.PARRY_WHIFF ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.JUMP ||
            p.action == PlayerAction.AIR_SLASH ||
            p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT
        ) {
            return
        }

        // 2. Enter +100ms EARLY active parry window
        val effectiveWindow = max(0.065f, PARRY_EARLY_WINDOW_SEC - tapLatencyCompensationSec * 0.5f)
        state = state.copy(
            player = p.copy(
                action = PlayerAction.PARRY_STANCE,
                actionTimer = 0f,
                actionDuration = effectiveWindow,
                parryWindowTimer = effectiveWindow,
                queuedAttack = false,
                vx = 0f
            )
        )
    }

    fun onAttackInput() {
        if (state.screenMode != ScreenMode.PLAYING) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.HURT ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.PARRY_WHIFF
        ) return

        state = state.copy(rightZonePulse = 1f)

        // Mid-air stylish air slash
        if (p.action == PlayerAction.JUMP && p.y > 40f) {
            state = state.copy(
                player = p.copy(
                    action = PlayerAction.AIR_SLASH,
                    actionTimer = 0f,
                    actionDuration = 0.28f,
                    attackHitDealt = false
                )
            )
            emitSound(CombatSoundEvent.PlayerSwing)
            return
        }

        // Queue combo chain if already swinging
        if (p.action == PlayerAction.ATTACK_1 || p.action == PlayerAction.ATTACK_2) {
            if (p.actionTimer >= p.actionDuration * 0.35f) {
                state = state.copy(player = p.copy(queuedAttack = true))
            }
            return
        }

        if (p.action == PlayerAction.ATTACK_3 ||
            p.action == PlayerAction.DODGE_LEFT ||
            p.action == PlayerAction.DODGE_RIGHT
        ) return

        startPlayerAttack(PlayerAction.ATTACK_1)
    }

    private fun startPlayerAttack(attackAction: PlayerAction) {
        val p = state.player
        val b = state.boss
        val dirToBoss = if (b.x >= p.x) 1f else -1f
        val dist = abs(b.x - p.x)
        val lungeVx = if (dist > 115f) dirToBoss * 340f else dirToBoss * 110f
        val duration = when (attackAction) {
            PlayerAction.ATTACK_1 -> 0.27f
            PlayerAction.ATTACK_2 -> 0.26f
            PlayerAction.ATTACK_3 -> 0.36f
            else -> 0.28f
        }
        state = state.copy(
            player = p.copy(
                facing = dirToBoss,
                action = attackAction,
                actionTimer = 0f,
                actionDuration = duration,
                attackHitDealt = false,
                queuedAttack = false,
                vx = lungeVx
            )
        )
        emitSound(CombatSoundEvent.PlayerSwing)
    }

    fun onJumpSwipe() {
        if (state.screenMode != ScreenMode.PLAYING) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT
        ) return
        if (p.y > 4f) return // already airborne

        state = state.copy(
            player = p.copy(
                action = PlayerAction.JUMP,
                actionTimer = 0f,
                actionDuration = 0.75f,
                vy = JUMP_INITIAL_VY,
                vx = p.vx * 0.35f,
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        emitSound(CombatSoundEvent.JumpWhoosh)
        spawnDustBurst(p.x, 4f, 9)
    }

    fun onCrouchSwipe() {
        if (state.screenMode != ScreenMode.PLAYING) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT
        ) return

        // If slightly airborne while falling, fast-drop into crouch
        val newVy = if (p.y > 0f) min(p.vy, -720f) else 0f
        state = state.copy(
            player = p.copy(
                action = PlayerAction.CROUCH,
                actionTimer = 0f,
                actionDuration = CROUCH_DURATION_SEC,
                vy = newVy,
                vx = 0f,
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        spawnDustBurst(p.x, 2f, 5)
    }

    fun onDodgeSwipe(direction: Float) {
        if (state.screenMode != ScreenMode.PLAYING) return
        val p = state.player
        if (p.action == PlayerAction.DEAD ||
            p.action == PlayerAction.SLOWMO_COUNTER ||
            p.action == PlayerAction.HURT
        ) return

        val action = if (direction < 0f) PlayerAction.DODGE_LEFT else PlayerAction.DODGE_RIGHT
        // Cancel pending impact ONLY if dodging away from an unblockable or early enough?
        // Pending impact is strictly for parryable sword strikes; let dodge keep crisp i-frames against everything else!
        state = state.copy(
            player = p.copy(
                action = action,
                actionTimer = 0f,
                actionDuration = DODGE_DURATION_SEC,
                iFramesTimer = DODGE_IFRAMES_SEC,
                vx = sign(direction) * DODGE_SPEED,
                parryWindowTimer = 0f,
                queuedAttack = false
            )
        )
        emitSound(CombatSoundEvent.DodgeWhoosh)
        spawnDustBurst(p.x, 4f, 8)
    }

    // ------------------------------------------------------------------------
    // MAIN SIMULATION TICK
    // ------------------------------------------------------------------------

    fun tick(rawDt: Float) {
        val realDt = rawDt.coerceIn(0f, 0.05f)
        if (realDt <= 0f) return

        if (state.screenMode == ScreenMode.PAUSED) return

        // Title screen ambient life
        if (state.screenMode == ScreenMode.TITLE) {
            updateAmbientWorld(realDt)
            updateCloths(realDt)
            return
        }

        // Camera shake & subtle UI flashes always update in real-time
        updateCamera(realDt)
        updateScreenFlashes(realDt)

        // Hitstop freezes simulation briefly for weighty impact feel,
        // while keeping pendingImpact grace buffer responsive!
        if (hitstopTimer > 0f) {
            hitstopTimer = max(0f, hitstopTimer - realDt)
            updateParticles(realDt * 0.25f)
            return
        }

        // Slow-motion cinematic counter runs its own choreography on realDt
        if (state.player.action == PlayerAction.SLOWMO_COUNTER) {
            updateSlowMoCounter(realDt)
            val scaledDt = realDt * state.timeScale
            updateAmbientWorld(scaledDt)
            updateParticles(scaledDt)
            updateTrails(scaledDt)
            updateCallouts(realDt)
            updateCloths(scaledDt)
            return
        }

        val dt = realDt * state.timeScale

        // Fade control hints after first 7 seconds of combat
        val elapsed = if (state.screenMode == ScreenMode.PLAYING) state.stats.elapsedSec + realDt else state.stats.elapsedSec
        val nextHintAlpha = if (elapsed > 5.5f) max(0f, state.controlHintAlpha - realDt * 0.45f) else state.controlHintAlpha

        state = state.copy(
            worldTime = state.worldTime + dt,
            stats = state.stats.copy(elapsedSec = elapsed),
            controlHintAlpha = nextHintAlpha,
            phase2BannerTimer = max(0f, state.phase2BannerTimer - realDt),
            eclipseFactor = if (state.boss.phase >= 2) min(1f, state.eclipseFactor + realDt * 1.4f) else state.eclipseFactor
        )

        updatePendingImpact(realDt)
        updatePlayer(dt)
        if (state.screenMode == ScreenMode.PLAYING) {
            updateBoss(dt)
            updateShockwaves(dt)
            updateArcaneBeam(dt)
            enforceArenaBoundsAndSeparation()
        } else {
            // Victory or Defeat screen keeps smooth post-duel animation
            updatePostDuel(dt)
        }

        updateAmbientWorld(dt)
        updateParticles(dt)
        updateTrails(dt)
        updateCallouts(realDt)
        updateCloths(dt)
    }

    private fun updatePendingImpact(realDt: Float) {
        val pending = state.pendingImpact ?: return
        val remaining = pending.remainingSec - realDt
        if (remaining > 0f) {
            state = state.copy(pendingImpact = pending.copy(remainingSec = remaining))
        } else {
            // 100ms late grace window expired -> player takes the sword hit!
            state = state.copy(pendingImpact = null)
            applyDamageToPlayer(pending.damage, pending.knockbackDir)
        }
    }

    private fun resolveSuccessfulParry(pending: PendingImpact) {
        val p = state.player
        val b = state.boss
        val nextComboParried = b.comboParriedCount + 1
        val newStreak = state.stats.currentParryStreak + 1
        val isFullComboParry = pending.totalHits >= 2 && nextComboParried >= pending.totalHits

        val nextStats = state.stats.copy(
            perfectParries = state.stats.perfectParries + 1,
            currentParryStreak = newStreak,
            maxParryStreak = max(state.stats.maxParryStreak, newStreak)
        )

        state = state.copy(
            pendingImpact = null,
            player = p.copy(
                action = PlayerAction.PARRY_SUCCESS,
                actionTimer = 0f,
                actionDuration = 0.24f,
                parryWindowTimer = 0f,
                facing = if (b.x >= p.x) 1f else -1f
            ),
            boss = b.copy(
                comboParriedCount = nextComboParried
            ),
            stats = nextStats,
            parryFlashAlpha = if (isFullComboParry) 0.85f else 0.45f,
            camera = state.camera.copy(
                shakeIntensity = max(state.camera.shakeIntensity, if (isFullComboParry) 18f else 9f)
            )
        )

        spawnParrySparks(pending.contactX, pending.contactY, if (isFullComboParry) 32 else 18)
        emitSound(CombatSoundEvent.ParryClang(nextComboParried))

        if (isFullComboParry) {
            triggerSlowMoCounter(pending.totalHits)
        } else {
            hitstopTimer = 0.055f
            val label = if (pending.totalHits >= 2) {
                "BLOK ${nextComboParried}/${pending.totalHits}"
            } else {
                "MÜKEMMEL BLOK"
            }
            spawnCallout(label, pending.contactX, pending.contactY + 34f, ParryFlashGold, 1.05f)
        }
    }

    private fun triggerSlowMoCounter(comboHitCount: Int) {
        val p = state.player
        val b = state.boss
        val dir = if (b.x >= p.x) 1f else -1f
        val targetX = (b.x + dir * 135f).coerceIn(-ARENA_HALF_WIDTH + 60f, ARENA_HALF_WIDTH - 60f)

        hitstopTimer = 0.085f
        emitSound(CombatSoundEvent.SlowMoTrigger)

        state = state.copy(
            timeScale = 0.18f,
            slowMoOverlayAlpha = 1f,
            player = p.copy(
                action = PlayerAction.SLOWMO_COUNTER,
                actionTimer = 0f,
                actionDuration = SLOWMO_COUNTER_DURATION_SEC,
                counterComboHits = comboHitCount,
                counterSlashStage = 0,
                counterStartX = p.x,
                counterTargetX = targetX,
                facing = dir,
                y = 0f,
                vx = 0f,
                vy = 0f,
                iFramesTimer = SLOWMO_COUNTER_DURATION_SEC + 0.2f
            ),
            boss = b.copy(
                action = BossAction.STAGGERED,
                actionTimer = 0f,
                actionDuration = 1.4f,
                activePattern = null,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f,
                comboParriedCount = 0
            ),
            stats = state.stats.copy(
                slowMoCounters = state.stats.slowMoCounters + 1
            )
        )

        spawnCallout("KIZIL KARŞI DARBE!", (p.x + b.x) * 0.5f, 205f, SunsetGold, 1.35f)
    }

    private fun updateSlowMoCounter(realDt: Float) {
        val p = state.player
        val b = state.boss
        val newTimer = p.actionTimer + realDt
        val t = (newTimer / p.actionDuration).coerceIn(0f, 1f)

        var slashStage = p.counterSlashStage
        var playerX = p.x
        var newTimeScale = 0.18f
        var overlay = 1f

        when {
            t < 0.30f -> {
                // Dramatic iaido coil in deep slow-motion
                newTimeScale = 0.16f
                overlay = (t / 0.16f).coerceIn(0.4f, 1f)
            }
            t < 0.72f -> {
                // Blazing dash-through multi-slash across Boss!
                val dashT = ((t - 0.30f) / 0.42f).coerceIn(0f, 1f)
                val eased = 1f - (1f - dashT) * (1f - dashT) * (1f - dashT)
                playerX = p.counterStartX + (p.counterTargetX - p.counterStartX) * eased
                newTimeScale = 0.26f
                overlay = 0.95f

                if (slashStage == 0 && dashT >= 0.15f) {
                    slashStage = 1
                    spawnCounterSlashArc(b.x, 128f, -32f, SunsetGold)
                    emitSound(CombatSoundEvent.PlayerSwing)
                    spawnParrySparks(b.x, 122f, 20)
                }
                if (slashStage == 1 && dashT >= 0.48f) {
                    slashStage = 2
                    spawnCounterSlashArc(b.x, 110f, 28f, SunsetEmberOrange)
                    emitSound(CombatSoundEvent.PlayerSwing)
                    spawnParrySparks(b.x, 108f, 24)
                }
                if (slashStage == 2 && dashT >= 0.80f) {
                    slashStage = 3
                    spawnCounterSlashArc(b.x, 134f, -10f, SunsetPaleGold)
                    emitSound(CombatSoundEvent.SlowMoFinisher)
                    val dmg = when (p.counterComboHits) {
                        2 -> 145
                        3 -> 215
                        else -> 285
                    }
                    applyDamageToBoss(dmg, heavy = true)
                    spawnParrySparks(b.x, 120f, 40)
                    state = state.copy(
                        parryFlashAlpha = 0.95f,
                        camera = state.camera.copy(shakeIntensity = 26f)
                    )
                    spawnCallout("-$dmg", b.x, 215f, SunsetEmberOrange, 1.4f)
                }
            }
            else -> {
                // Triumphant follow-through & speed restoration
                val outT = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                playerX = p.counterTargetX
                newTimeScale = 0.26f + 0.74f * outT
                overlay = 1f - outT
            }
        }

        if (t >= 1f) {
            val faceBoss = if (state.boss.x >= playerX) 1f else -1f
            state = state.copy(
                timeScale = 1f,
                slowMoOverlayAlpha = 0f,
                player = state.player.copy(
                    x = playerX,
                    facing = faceBoss,
                    action = PlayerAction.IDLE,
                    actionTimer = 0f,
                    counterSlashStage = 0
                ),
                boss = state.boss.copy(
                    facing = -faceBoss,
                    attackCooldown = if (state.boss.phase >= 2) 0.55f else 0.85f
                )
            )
        } else {
            state = state.copy(
                timeScale = newTimeScale,
                slowMoOverlayAlpha = overlay,
                player = state.player.copy(
                    x = playerX,
                    actionTimer = newTimer,
                    counterSlashStage = slashStage
                )
            )
        }
    }

    private fun spawnCounterSlashArc(cx: Float, cy: Float, angleDeg: Float, color: Color) {
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val points = List(10) { i ->
            val f = (i / 9f) * 2f - 1f
            val px = cx + dx * f * 140f
            val py = cy + dy * f * 140f + sin(f * Math.PI).toFloat() * 18f
            SlashTrailPoint(
                x = px,
                y = py,
                baseX = px - dy * 28f,
                baseY = py + dx * 28f,
                life = 0.42f,
                maxLife = 0.42f,
                color = color
            )
        }
        state = state.copy(playerTrail = state.playerTrail + points)
    }

    // ------------------------------------------------------------------------
    // PLAYER SIMULATION
    // ------------------------------------------------------------------------

    private fun updatePlayer(dt: Float) {
        var p = state.player
        if (p.action == PlayerAction.DEAD) return

        val nextIFrames = max(0f, p.iFramesTimer - dt)
        val nextHurtFlash = max(0f, p.hurtFlashTimer - dt)
        var nextAction = p.action
        var nextTimer = p.actionTimer + dt
        var nextX = p.x + p.vx * dt
        var nextY = p.y + p.vy * dt
        var nextVx = p.vx
        var nextVy = p.vy
        var nextParryWindow = max(0f, p.parryWindowTimer - dt)
        var attackHitDealt = p.attackHitDealt
        var queuedAttack = p.queuedAttack

        // Gravity & solid ground landing clamp (fixes falling through floor when nextY crosses 0)
        if (p.y > 0f || nextY > 0f || nextVy != 0f) {
            nextVy -= GRAVITY * dt
            if (nextY <= 0f && nextVy <= 0f) {
                nextY = 0f
                nextVy = 0f
                if (nextAction == PlayerAction.JUMP || nextAction == PlayerAction.AIR_SLASH) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                    spawnDustBurst(nextX, 3f, 7)
                }
            }
        }
        if (nextY < 0f) {
            nextY = 0f
            nextVy = 0f
        }

        // Friction
        if (nextAction != PlayerAction.DODGE_LEFT && nextAction != PlayerAction.DODGE_RIGHT) {
            nextVx *= max(0f, 1f - 9f * dt)
        }

        when (nextAction) {
            PlayerAction.IDLE -> {
                // Auto-face Boss
                val dirToBoss = if (state.boss.x >= nextX) 1f else -1f
                p = p.copy(facing = dirToBoss)
            }

            PlayerAction.PARRY_STANCE -> {
                if (nextParryWindow <= 0f) {
                    // Player pressed parry too early (>100ms before impact) -> Whiff penalty!
                    nextAction = PlayerAction.PARRY_WHIFF
                    nextTimer = 0f
                    emitSound(CombatSoundEvent.ParryWhiff)
                }
            }

            PlayerAction.PARRY_WHIFF -> {
                if (nextTimer >= PARRY_WHIFF_DURATION_SEC) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            PlayerAction.PARRY_SUCCESS -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            PlayerAction.ATTACK_1, PlayerAction.ATTACK_2, PlayerAction.ATTACK_3, PlayerAction.AIR_SLASH -> {
                val progress = nextTimer / p.actionDuration
                // Add katana trail during active swing
                if (progress in 0.24f..0.72f) {
                    addPlayerSwordTrail(nextX, nextY, p.facing, nextAction, progress)
                }
                // Check hit frame
                if (!attackHitDealt && progress >= 0.42f) {
                    attackHitDealt = true
                    val b = state.boss
                    val dist = abs(b.x - nextX)
                    val bossReachable = dist <= PLAYER_ATTACK_REACH &&
                        b.y < 140f &&
                        b.action != BossAction.DEFEATED &&
                        b.action != BossAction.PHASE_TRANSITION
                    if (bossReachable) {
                        val dmg = when (nextAction) {
                            PlayerAction.ATTACK_1 -> 24
                            PlayerAction.ATTACK_2 -> 28
                            PlayerAction.ATTACK_3 -> 38
                            PlayerAction.AIR_SLASH -> 32
                            else -> 24
                        }
                        applyDamageToBoss(dmg, heavy = nextAction == PlayerAction.ATTACK_3)
                        emitSound(CombatSoundEvent.PlayerHit)
                        spawnHitSparks((nextX + b.x) * 0.5f, nextY + 112f, SunsetGold, 10)
                        hitstopTimer = if (nextAction == PlayerAction.ATTACK_3) 0.042f else 0.024f
                    }
                }
                if (nextTimer >= p.actionDuration) {
                    if (queuedAttack && nextAction == PlayerAction.ATTACK_1) {
                        state = state.copy(
                            player = p.copy(x = nextX, y = nextY, vx = nextVx, vy = nextVy, iFramesTimer = nextIFrames, hurtFlashTimer = nextHurtFlash)
                        )
                        startPlayerAttack(PlayerAction.ATTACK_2)
                        return
                    } else if (queuedAttack && nextAction == PlayerAction.ATTACK_2) {
                        state = state.copy(
                            player = p.copy(x = nextX, y = nextY, vx = nextVx, vy = nextVy, iFramesTimer = nextIFrames, hurtFlashTimer = nextHurtFlash)
                        )
                        startPlayerAttack(PlayerAction.ATTACK_3)
                        return
                    } else {
                        nextAction = if (nextY > 0f) PlayerAction.JUMP else PlayerAction.IDLE
                        nextTimer = 0f
                        queuedAttack = false
                    }
                }
            }

            PlayerAction.CROUCH -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            PlayerAction.DODGE_LEFT, PlayerAction.DODGE_RIGHT -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                    nextVx = 0f
                }
            }

            PlayerAction.HURT -> {
                if (nextTimer >= p.actionDuration) {
                    nextAction = PlayerAction.IDLE
                    nextTimer = 0f
                }
            }

            else -> Unit
        }

        state = state.copy(
            player = p.copy(
                x = nextX,
                y = nextY,
                vx = nextVx,
                vy = nextVy,
                action = nextAction,
                actionTimer = nextTimer,
                parryWindowTimer = nextParryWindow,
                iFramesTimer = nextIFrames,
                hurtFlashTimer = nextHurtFlash,
                attackHitDealt = attackHitDealt,
                queuedAttack = queuedAttack
            )
        )
    }

    private fun addPlayerSwordTrail(px: Float, py: Float, facing: Float, action: PlayerAction, progress: Float) {
        val norm = ((progress - 0.24f) / 0.48f).coerceIn(0f, 1f)
        val angle = when (action) {
            PlayerAction.ATTACK_1 -> -1.1f + norm * 2.3f
            PlayerAction.ATTACK_2 -> 1.15f - norm * 2.25f
            PlayerAction.ATTACK_3 -> -1.4f + norm * 2.9f
            else -> -1.2f + norm * 2.4f
        }
        val pivotX = px + facing * 24f
        val pivotY = py + 116f
        val tipX = pivotX + facing * cos(angle) * 124f
        val tipY = pivotY - sin(angle) * 124f
        val baseX = pivotX + facing * cos(angle) * 46f
        val baseY = pivotY - sin(angle) * 46f
        val color = if (action == PlayerAction.ATTACK_3) SunsetEmberOrange else SunsetPaleGold
        val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.16f, 0.16f, color)
        state = state.copy(playerTrail = (state.playerTrail + point).takeLast(18))
    }

    // ------------------------------------------------------------------------
    // BOSS 1 AI & ATTACK EXECUTION
    // ------------------------------------------------------------------------

    private fun updateBoss(dt: Float) {
        val b = state.boss
        val p = state.player
        if (b.action == BossAction.DEFEATED) return

        val nextHurtFlash = max(0f, b.hurtFlashTimer - dt)
        val dirToPlayer = if (p.x >= b.x) 1f else -1f
        val dist = abs(p.x - b.x)

        when (b.action) {
            BossAction.PHASE_TRANSITION -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            action = BossAction.IDLE,
                            actionTimer = 0f,
                            attackCooldown = 0.48f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }

            BossAction.STAGGERED -> {
                val timer = b.actionTimer + dt
                if (timer >= b.actionDuration) {
                    state = state.copy(
                        boss = b.copy(
                            action = BossAction.IDLE,
                            actionTimer = 0f,
                            attackCooldown = 0.45f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }

            BossAction.IDLE, BossAction.APPROACH -> {
                val nextCooldown = max(0f, b.attackCooldown - dt)
                val walkSpeed = if (b.phase >= 2) 265f else 210f
                var nextX = b.x
                var nextAction = BossAction.IDLE

                if (dist > MELEE_ENGAGE_DISTANCE) {
                    nextX += dirToPlayer * walkSpeed * dt
                    nextAction = BossAction.APPROACH
                }

                state = state.copy(
                    boss = b.copy(
                        x = nextX,
                        facing = dirToPlayer,
                        action = nextAction,
                        actionTimer = b.actionTimer + dt,
                        attackCooldown = nextCooldown,
                        hurtFlashTimer = nextHurtFlash,
                        telegraphGlintAlpha = 0f,
                        dangerWarningAlpha = 0f
                    )
                )

                if (nextCooldown <= 0f) {
                    val chosen = selectNextBossPattern(dist, b.phase, b.lastSpecialId)
                    // If sword attack chosen while far, step in first until close enough
                    if (chosen.category == AttackCategory.PARRYABLE_SWORD && dist > MELEE_ENGAGE_DISTANCE + 40f) {
                        state = state.copy(
                            boss = state.boss.copy(attackCooldown = 0.14f)
                        )
                    } else {
                        startBossPattern(chosen)
                    }
                }
            }

            BossAction.SWORD_COMBO -> updateBossSwordCombo(dt, nextHurtFlash)
            BossAction.UNBLOCKABLE_THRUST -> updateBossUnblockable(dt, nextHurtFlash)
            BossAction.SKY_LEAP_SLAM -> updateBossSkyLeap(dt, nextHurtFlash)
            BossAction.ARCANE_BEAM -> updateBossArcaneBeam(dt, nextHurtFlash)
            BossAction.RETREAT -> {
                val timer = b.actionTimer + dt
                state = state.copy(
                    boss = b.copy(
                        x = b.x - dirToPlayer * 260f * dt,
                        facing = dirToPlayer,
                        actionTimer = timer,
                        hurtFlashTimer = nextHurtFlash
                    )
                )
                if (timer >= b.actionDuration) {
                    state = state.copy(boss = state.boss.copy(action = BossAction.IDLE, actionTimer = 0f))
                }
            }

            BossAction.DEFEATED -> Unit
        }
    }

    private fun selectNextBossPattern(dist: Float, phase: Int, lastSpecialId: String): BossPattern {
        val eligible = bossDef.patterns.filter { it.minPhase <= phase }
        // First 2 patterns of the fight teach sword timing cleanly
        if (patternIndexHint == 0) {
            patternIndexHint++
            return eligible.first { it.id == CrimsonRoninBoss.ID_TWIN_CROSS }
        }
        if (patternIndexHint == 1) {
            patternIndexHint++
            return eligible.first { it.id == CrimsonRoninBoss.ID_OVERHEAD_CLEAVE }
        }
        patternIndexHint++

        val weighted = eligible.map { pat ->
            var w = if (phase >= 2) pat.weightPhase2 else pat.weightPhase1
            if (pat.id == lastSpecialId && pat.category != AttackCategory.PARRYABLE_SWORD) {
                w *= 0.05f // avoid repeating non-sword specials back-to-back
            }
            if (dist > 250f && pat.category == AttackCategory.CROUCH_BEAM) {
                w *= 1.4f
            }
            if (dist > 230f && pat.category == AttackCategory.JUMP_SHOCKWAVE) {
                w *= 1.3f
            }
            pat to w
        }
        val total = weighted.sumOf { it.second.toDouble() }.toFloat()
        var pick = rng.nextFloat() * total
        for ((pat, w) in weighted) {
            pick -= w
            if (pick <= 0f) return pat
        }
        return weighted.first().first
    }

    private fun startBossPattern(pattern: BossPattern) {
        val b = state.boss
        val p = state.player
        val dir = if (p.x >= b.x) 1f else -1f

        when (pattern.category) {
            AttackCategory.PARRYABLE_SWORD -> {
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        action = BossAction.SWORD_COMBO,
                        activePattern = pattern,
                        currentHitIndex = 0,
                        hitSubPhase = HitSubPhase.WINDUP,
                        hitSubTimer = 0f,
                        hitEvaluated = false,
                        comboParriedCount = 0,
                        actionTimer = 0f,
                        telegraphGlintAlpha = 0f
                    )
                )
            }

            AttackCategory.UNBLOCKABLE -> {
                emitSound(CombatSoundEvent.UnblockableWarning)
                spawnCallout("KAÇIN!", b.x, 224f, UnblockableRed, 1.15f)
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        action = BossAction.UNBLOCKABLE_THRUST,
                        activePattern = pattern,
                        actionTimer = 0f,
                        actionDuration = 1.48f,
                        hitEvaluated = false,
                        dangerWarningAlpha = 1f,
                        lastSpecialId = pattern.id
                    )
                )
            }

            AttackCategory.JUMP_SHOCKWAVE -> {
                emitSound(CombatSoundEvent.JumpWhoosh)
                spawnCallout("ZIPLA!", b.x, 224f, SunsetEmberOrange, 1.12f)
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        action = BossAction.SKY_LEAP_SLAM,
                        activePattern = pattern,
                        skyLeapStage = SkyLeapStage.CROUCH,
                        actionTimer = 0f,
                        actionDuration = 0.20f,
                        hitEvaluated = false,
                        lastSpecialId = pattern.id
                    )
                )
            }

            AttackCategory.CROUCH_BEAM -> {
                emitSound(CombatSoundEvent.BeamCharge)
                spawnCallout("EĞİL!", b.x, 224f, ArcaneViolet, 1.12f)
                state = state.copy(
                    boss = b.copy(
                        facing = dir,
                        action = BossAction.ARCANE_BEAM,
                        activePattern = pattern,
                        actionTimer = 0f,
                        actionDuration = 1.62f,
                        hitEvaluated = false,
                        lastSpecialId = pattern.id
                    ),
                    beam = ArcaneBeamState(
                        active = false,
                        charging = true,
                        originX = b.x + dir * 48f,
                        direction = dir,
                        chargeProgress = 0f,
                        fireProgress = 0f,
                        hasHitPlayer = false
                    )
                )
            }
        }
    }

    private fun updateBossSwordCombo(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val pattern = b.activePattern ?: run {
            finishBossPattern(0.5f)
            return
        }
        val preset = state.strikeTimingPreset
        val speedMul = if (b.phase >= 2) 0.90f else 1.0f
        val hit = pattern.hits.getOrNull(b.currentHitIndex) ?: run {
            finishBossPattern(pattern.recoverySec * speedMul)
            return
        }

        val windupDur = preset.windupDuration(hit, b.phase)
        val activeDur = preset.swingDuration(hit, b.phase)
        val subTimer = b.hitSubTimer + dt
        val dir = if (p.x >= b.x) 1f else -1f

        when (b.hitSubPhase) {
            HitSubPhase.WINDUP -> {
                // Brief, crisp coil-back before the readable forward swing begins
                val progress = (subTimer / windupDur).coerceIn(0f, 1f)
                val glint = if (progress >= 0.45f) ((progress - 0.45f) / 0.55f) * 0.55f else 0f

                // Subtle closing step during windup so boss stays in close-up duel range
                val dist = abs(p.x - b.x)
                val stepVx = if (dist > 128f) dir * (hit.lungeDistance / windupDur) * 1.15f else 0f
                val nextX = b.x + stepVx * dt

                if (subTimer >= windupDur) {
                    emitSound(CombatSoundEvent.BossSwing)
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            facing = dir,
                            hitSubPhase = HitSubPhase.ACTIVE,
                            hitSubTimer = 0f,
                            hitEvaluated = false,
                            telegraphGlintAlpha = 0.6f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(
                            x = nextX,
                            facing = dir,
                            hitSubTimer = subTimer,
                            telegraphGlintAlpha = glint,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            HitSubPhase.ACTIVE -> {
                val norm = (subTimer / activeDur).coerceIn(0f, 1f)
                val curved = preset.applyCurve(norm)
                addBossSwordTrail(b.x, b.y, b.facing, hit.style, curved, b.phase >= 2)

                val nextX = b.x + b.facing * (hit.lungeDistance * 0.55f / activeDur) * dt
                var evaluated = b.hitEvaluated

                // Glint intensifies smoothly toward the exact impact point so player visually tracks contact!
                val impactNorm = preset.impactProgress
                val glintAlpha = if (norm <= impactNorm) {
                    (0.45f + 0.55f * (norm / impactNorm)).coerceIn(0f, 1f)
                } else {
                    (1f - (norm - impactNorm) / (1f - impactNorm).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                }

                // Exact impact moment as the visible sweeping blade reaches the hero!
                if (!evaluated && norm >= impactNorm) {
                    evaluated = true
                    evaluateBossSwordImpact(nextX, b.facing, hit, b.currentHitIndex, pattern.hits.size)
                    // If slow-mo counter triggered right now, abort further combo advancement
                    if (state.player.action == PlayerAction.SLOWMO_COUNTER) return
                }

                if (subTimer >= activeDur) {
                    val nextHitIndex = b.currentHitIndex + 1
                    if (nextHitIndex < pattern.hits.size) {
                        state = state.copy(
                            boss = state.boss.copy(
                                x = nextX,
                                currentHitIndex = nextHitIndex,
                                hitSubPhase = HitSubPhase.WINDUP,
                                hitSubTimer = 0f,
                                hitEvaluated = false,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    } else {
                        state = state.copy(
                            boss = state.boss.copy(
                                x = nextX,
                                hitSubPhase = HitSubPhase.RECOVERY,
                                hitSubTimer = 0f,
                                telegraphGlintAlpha = 0f,
                                hurtFlashTimer = nextHurtFlash
                            )
                        )
                    }
                } else {
                    state = state.copy(
                        boss = state.boss.copy(
                            x = nextX,
                            hitSubTimer = subTimer,
                            hitEvaluated = evaluated,
                            telegraphGlintAlpha = glintAlpha,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                }
            }

            HitSubPhase.RECOVERY -> {
                val recDur = pattern.recoverySec * speedMul
                if (subTimer >= recDur) {
                    finishBossPattern(if (b.phase >= 2) 0.44f else 0.72f)
                } else {
                    state = state.copy(
                        boss = b.copy(hitSubTimer = subTimer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }
        }
    }

    private fun evaluateBossSwordImpact(
        bossX: Float,
        bossFacing: Float,
        hit: SwordHitSpec,
        hitIndex: Int,
        totalHits: Int
    ) {
        val p = state.player
        val dist = abs(p.x - bossX)
        if (dist > BOSS_SWORD_REACH || p.y > 125f) return

        // Invulnerable dodge avoids the hit cleanly
        if (p.iFramesTimer > 0f) {
            spawnCallout("KAÇIŞ!", p.x, 190f, SunsetPaleGold, 0.95f)
            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
            return
        }

        val contactX = (bossX + p.x) * 0.5f
        val contactY = 116f
        val pending = PendingImpact(
            damage = hit.damage,
            knockbackDir = bossFacing,
            hitIndex = hitIndex,
            totalHits = totalHits,
            remainingSec = PARRY_LATE_GRACE_SEC,
            contactX = contactX,
            contactY = contactY
        )

        // Check EARLY (+100ms) active parry window!
        if (p.action == PlayerAction.PARRY_STANCE && p.parryWindowTimer > 0f) {
            resolveSuccessfulParry(pending)
            return
        }

        // If player pressed parry TOO EARLY and is currently in PARRY_WHIFF -> immediate punishment!
        if (p.action == PlayerAction.PARRY_WHIFF) {
            applyDamageToPlayer(hit.damage, bossFacing)
            return
        }

        // Otherwise hold in 100ms LATE (-100ms) grace buffer so pressing up to 100ms late still parries!
        state = state.copy(pendingImpact = pending)
    }

    private fun updateBossUnblockable(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt
        val windup = if (b.phase >= 2) 0.62f else 0.70f
        val lungeEnd = windup + 0.26f
        val endTime = lungeEnd + (if (b.phase >= 2) 0.54f else 0.68f)

        var nextX = b.x
        var evaluated = b.hitEvaluated
        var warningAlpha = 0f

        when {
            timer < windup -> {
                warningAlpha = (0.55f + 0.45f * sin(timer * 26f)).coerceIn(0f, 1f)
                // Slight recoil back before thrust
                nextX -= b.facing * 26f * dt
            }
            timer < lungeEnd -> {
                val thrustSpeed = 980f
                nextX += b.facing * thrustSpeed * dt
                // Trail
                val tipX = nextX + b.facing * 145f
                val point = SlashTrailPoint(tipX, 110f, nextX + b.facing * 35f, 110f, 0.22f, 0.22f, UnblockableRed)
                state = state.copy(bossTrail = (state.bossTrail + point).takeLast(20))

                if (!evaluated) {
                    val dist = abs(p.x - nextX)
                    if (dist <= 155f && p.y < 115f) {
                        evaluated = true
                        if (p.iFramesTimer > 0f) {
                            spawnCallout("MÜKEMMEL KAÇIŞ!", p.x, 195f, SunsetGold, 1.1f)
                            state = state.copy(stats = state.stats.copy(dodges = state.stats.dodges + 1))
                            emitSound(CombatSoundEvent.DodgeWhoosh)
                        } else {
                            // Unblockable pierces straight through parry stance!
                            applyDamageToPlayer(24, b.facing)
                        }
                    }
                }
            }
        }

        if (timer >= endTime) {
            finishBossPattern(if (b.phase >= 2) 0.48f else 0.76f)
        } else {
            state = state.copy(
                boss = state.boss.copy(
                    x = nextX,
                    actionTimer = timer,
                    hitEvaluated = evaluated,
                    dangerWarningAlpha = warningAlpha,
                    hurtFlashTimer = nextHurtFlash
                )
            )
        }
    }

    private fun updateBossSkyLeap(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val p = state.player
        val timer = b.actionTimer + dt

        when (b.skyLeapStage) {
            SkyLeapStage.CROUCH -> {
                if (timer >= 0.22f) {
                    state = state.copy(
                        boss = b.copy(
                            skyLeapStage = SkyLeapStage.ASCEND,
                            actionTimer = 0f,
                            actionDuration = 0.44f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                    spawnDustBurst(b.x, 5f, 14)
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.ASCEND -> {
                val t = (timer / 0.44f).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t)
                val nextY = eased * 335f
                val targetX = (b.x + (p.x - b.x) * 0.25f * dt * 2.5f).coerceIn(-ARENA_HALF_WIDTH + 90f, ARENA_HALF_WIDTH - 90f)
                if (t >= 1f) {
                    state = state.copy(
                        boss = b.copy(
                            x = targetX,
                            y = 335f,
                            skyLeapStage = SkyLeapStage.APEX,
                            actionTimer = 0f,
                            actionDuration = 0.24f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(
                        boss = b.copy(x = targetX, y = nextY, actionTimer = timer, hurtFlashTimer = nextHurtFlash)
                    )
                }
            }

            SkyLeapStage.APEX -> {
                if (timer >= 0.24f) {
                    state = state.copy(
                        boss = b.copy(
                            skyLeapStage = SkyLeapStage.SLAM,
                            actionTimer = 0f,
                            actionDuration = 0.17f,
                            hurtFlashTimer = nextHurtFlash
                        )
                    )
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.SLAM -> {
                val t = (timer / 0.17f).coerceIn(0f, 1f)
                val nextY = 335f * (1f - t * t)
                if (t >= 1f) {
                    // Ground impact! Spawn dual blazing ground shockwaves!
                    emitSound(CombatSoundEvent.ShockwaveSlam)
                    val speed = if (b.phase >= 2) 630f else 540f
                    val leftWave = Shockwave(id = nextId++, x = b.x - 24f, vx = -speed)
                    val rightWave = Shockwave(id = nextId++, x = b.x + 24f, vx = speed)

                    // Direct slam proximity damage if player stands right beneath boss on the ground
                    if (abs(p.x - b.x) < 74f && p.y < 60f && p.iFramesTimer <= 0f) {
                        applyDamageToPlayer(18, if (p.x >= b.x) 1f else -1f)
                    }

                    spawnDustBurst(b.x, 8f, 26)
                    spawnHitSparks(b.x, 12f, SunsetEmberOrange, 24)
                    state = state.copy(
                        boss = state.boss.copy(
                            y = 0f,
                            skyLeapStage = SkyLeapStage.LANDED,
                            actionTimer = 0f,
                            actionDuration = if (b.phase >= 2) 0.56f else 0.72f,
                            hurtFlashTimer = nextHurtFlash
                        ),
                        shockwaves = state.shockwaves + leftWave + rightWave,
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 20f))
                    )
                } else {
                    state = state.copy(boss = b.copy(y = nextY, actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }

            SkyLeapStage.LANDED -> {
                if (timer >= b.actionDuration) {
                    finishBossPattern(if (b.phase >= 2) 0.45f else 0.75f)
                } else {
                    state = state.copy(boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash))
                }
            }
        }
    }

    private fun updateBossArcaneBeam(dt: Float, nextHurtFlash: Float) {
        val b = state.boss
        val timer = b.actionTimer + dt
        val chargeDur = if (b.phase >= 2) 0.68f else 0.78f
        val fireDur = 0.48f
        val totalDur = chargeDur + fireDur + 0.36f
        val originX = b.x + b.facing * 52f

        when {
            timer < chargeDur -> {
                val chargeProg = (timer / chargeDur).coerceIn(0f, 1f)
                // Gently step back if hugging the player so beam silhouette is super clear
                val dist = abs(state.player.x - b.x)
                val retreatX = if (dist < 175f) b.x - b.facing * 135f * dt else b.x
                state = state.copy(
                    boss = b.copy(x = retreatX, actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = state.beam.copy(
                        charging = true,
                        active = false,
                        originX = retreatX + b.facing * 52f,
                        direction = b.facing,
                        chargeProgress = chargeProg
                    )
                )
            }

            timer < chargeDur + fireDur -> {
                val fireProg = ((timer - chargeDur) / fireDur).coerceIn(0f, 1f)
                if (!state.beam.active) {
                    emitSound(CombatSoundEvent.BeamFire)
                    state = state.copy(
                        camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 14f))
                    )
                }
                state = state.copy(
                    boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = state.beam.copy(
                        charging = false,
                        active = true,
                        originX = originX,
                        direction = b.facing,
                        fireProgress = fireProg
                    )
                )
            }

            timer < totalDur -> {
                state = state.copy(
                    boss = b.copy(actionTimer = timer, hurtFlashTimer = nextHurtFlash),
                    beam = ArcaneBeamState()
                )
            }

            else -> {
                state = state.copy(beam = ArcaneBeamState())
                finishBossPattern(if (b.phase >= 2) 0.48f else 0.76f)
            }
        }
    }

    private fun updateShockwaves(dt: Float) {
        if (state.shockwaves.isEmpty()) return
        val p = state.player
        val updated = mutableListOf<Shockwave>()

        for (wave in state.shockwaves) {
            val nextX = wave.x + wave.vx * dt
            val nextLife = wave.life - dt
            if (nextLife <= 0f || abs(nextX) > ARENA_HALF_WIDTH + 120f) continue

            var hit = wave.hasHitPlayer
            if (!hit) {
                val overlapX = abs(p.x - nextX) < (wave.width * 0.55f + 18f)
                val playerFeetBelowWave = p.y < wave.height - 10f
                if (overlapX && playerFeetBelowWave) {
                    if (p.iFramesTimer > 0f) {
                        hit = true
                    } else {
                        hit = true
                        applyDamageToPlayer(19, sign(wave.vx))
                    }
                }
            }
            updated.add(wave.copy(x = nextX, life = nextLife, hasHitPlayer = hit))
        }
        state = state.copy(shockwaves = updated)
    }

    private fun updateArcaneBeam(dt: Float) {
        val beam = state.beam
        if (!beam.active || beam.hasHitPlayer) return

        val p = state.player
        // Check if player is in front of beam origin
        val inFront = (p.x - beam.originX) * beam.direction > -18f
        if (!inFront) return

        // Player crouching lowers hurtbox top from 164f down to 84f — beam bottom is at 94f!
        val playerTopY = p.y + if (p.action == PlayerAction.CROUCH) 84f else 164f
        val playerBottomY = p.y
        val beamBottom = beam.yCenter - beam.halfThickness
        val beamTop = beam.yCenter + beam.halfThickness

        val hitsVertical = playerTopY > beamBottom && playerBottomY < beamTop
        if (hitsVertical) {
            if (p.iFramesTimer <= 0f) {
                state = state.copy(beam = beam.copy(hasHitPlayer = true))
                applyDamageToPlayer(22, beam.direction)
            }
        } else if (p.action == PlayerAction.CROUCH && rng.nextFloat() < 0.35f) {
            // Cool graze sparks overhead while ducking under the beam!
            spawnHitSparks(p.x, beamBottom - 2f, ArcaneViolet, 2)
        }
    }

    private fun finishBossPattern(cooldownBase: Float) {
        val jitter = rng.nextFloat() * 0.25f
        state = state.copy(
            boss = state.boss.copy(
                action = BossAction.IDLE,
                actionTimer = 0f,
                activePattern = null,
                comboParriedCount = 0,
                attackCooldown = cooldownBase + jitter,
                telegraphGlintAlpha = 0f,
                dangerWarningAlpha = 0f
            )
        )
    }

    private fun addBossSwordTrail(
        bx: Float,
        by: Float,
        facing: Float,
        style: SwordSwingStyle,
        norm: Float,
        isPhase2: Boolean
    ) {
        val angle = when (style) {
            SwordSwingStyle.OVERHEAD_CHOP, SwordSwingStyle.HEAVY_FINISHER -> -1.65f + norm * 2.95f
            SwordSwingStyle.DIAGONAL_DOWN -> -1.25f + norm * 2.45f
            SwordSwingStyle.REVERSE_UP -> 1.15f - norm * 2.35f
            SwordSwingStyle.HORIZONTAL_SWEEP -> -0.7f + norm * 1.6f
        }
        val pivotX = bx + facing * 28f
        val pivotY = by + 136f
        val tipX = pivotX + facing * cos(angle) * 165f
        val tipY = pivotY - sin(angle) * 165f
        val baseX = pivotX + facing * cos(angle) * 58f
        val baseY = pivotY - sin(angle) * 58f
        val color = if (isPhase2) BossPhase2Flame else SunsetCrimson
        val point = SlashTrailPoint(tipX, tipY, baseX, baseY, 0.20f, 0.20f, color)
        state = state.copy(bossTrail = (state.bossTrail + point).takeLast(22))
    }

    // ------------------------------------------------------------------------
    // DAMAGE & PHASE TRANSITIONS
    // ------------------------------------------------------------------------

    private fun applyDamageToPlayer(damage: Int, knockbackDir: Float) {
        val p = state.player
        if (p.action == PlayerAction.DEAD || p.action == PlayerAction.SLOWMO_COUNTER) return

        val nextHp = max(0, p.hp - damage)
        emitSound(CombatSoundEvent.PlayerHurt)
        spawnHitSparks(p.x, p.y + 108f, UnblockableRed, 16)
        hitstopTimer = 0.06f

        if (nextHp <= 0) {
            state = state.copy(
                screenMode = ScreenMode.DEFEAT,
                pendingImpact = null,
                player = p.copy(
                    hp = 0,
                    action = PlayerAction.DEAD,
                    actionTimer = 0f,
                    vx = knockbackDir * 160f,
                    hurtFlashTimer = 0.35f
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 1f,
                camera = state.camera.copy(shakeIntensity = 20f)
            )
        } else {
            state = state.copy(
                player = p.copy(
                    hp = nextHp,
                    action = PlayerAction.HURT,
                    actionTimer = 0f,
                    actionDuration = 0.28f,
                    vx = knockbackDir * 240f,
                    hurtFlashTimer = 0.24f,
                    parryWindowTimer = 0f,
                    queuedAttack = false
                ),
                stats = state.stats.copy(currentParryStreak = 0),
                playerDamageVignette = 0.85f,
                camera = state.camera.copy(shakeIntensity = max(state.camera.shakeIntensity, 14f))
            )
        }
    }

    private fun applyDamageToBoss(damage: Int, heavy: Boolean) {
        val b = state.boss
        if (b.action == BossAction.DEFEATED) return

        val phase2Threshold = (b.maxHp * bossDef.phase2HpThresholdRatio).toInt()
        var nextHp = max(0, b.hp - damage)
        var triggerPhase2 = false

        if (b.phase == 1 && nextHp <= phase2Threshold) {
            nextHp = phase2Threshold
            triggerPhase2 = true
        }

        if (nextHp <= 0) {
            emitSound(CombatSoundEvent.SlowMoFinisher)
            spawnParrySparks(b.x, 120f, 45)
            state = state.copy(
                screenMode = ScreenMode.VICTORY,
                pendingImpact = null,
                beam = ArcaneBeamState(),
                shockwaves = emptyList(),
                boss = b.copy(
                    hp = 0,
                    action = BossAction.DEFEATED,
                    actionTimer = 0f,
                    hurtFlashTimer = 0.45f,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                ),
                camera = state.camera.copy(shakeIntensity = 26f)
            )
            return
        }

        if (triggerPhase2) {
            emitSound(CombatSoundEvent.Phase2Roar)
            spawnHitSparks(b.x, 120f, BossPhase2Flame, 38)
            spawnDustBurst(b.x, 6f, 22)
            state = state.copy(
                pendingImpact = null,
                beam = ArcaneBeamState(),
                phase2BannerTimer = 2.6f,
                boss = b.copy(
                    hp = nextHp,
                    phase = 2,
                    action = BossAction.PHASE_TRANSITION,
                    actionTimer = 0f,
                    actionDuration = 1.25f,
                    activePattern = null,
                    hurtFlashTimer = 0.3f,
                    telegraphGlintAlpha = 0f,
                    dangerWarningAlpha = 0f
                ),
                camera = state.camera.copy(shakeIntensity = 24f)
            )
            return
        }

        state = state.copy(
            boss = b.copy(
                hp = nextHp,
                hurtFlashTimer = if (heavy) 0.20f else 0.12f
            ),
            camera = state.camera.copy(
                shakeIntensity = max(state.camera.shakeIntensity, if (heavy) 10f else 4f)
            )
        )
    }

    private fun enforceArenaBoundsAndSeparation() {
        var px = state.player.x.coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
        var bx = state.boss.x.coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)

        val skipSeparation = state.player.action == PlayerAction.DODGE_LEFT ||
            state.player.action == PlayerAction.DODGE_RIGHT ||
            state.player.action == PlayerAction.SLOWMO_COUNTER ||
            state.boss.y > 60f ||
            state.player.y > 60f

        if (!skipSeparation) {
            val diff = bx - px
            val absDiff = abs(diff)
            if (absDiff < MIN_CHAR_SEPARATION) {
                val pushDir = if (diff >= 0f) 1f else -1f
                val overlap = (MIN_CHAR_SEPARATION - absDiff) * 0.5f
                px = (px - pushDir * overlap).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
                bx = (bx + pushDir * overlap).coerceIn(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH)
            }
        }

        state = state.copy(
            player = state.player.copy(x = px),
            boss = state.boss.copy(x = bx)
        )
    }

    private fun updatePostDuel(dt: Float) {
        state = state.copy(
            player = state.player.copy(actionTimer = state.player.actionTimer + dt),
            boss = state.boss.copy(actionTimer = state.boss.actionTimer + dt)
        )
    }

    // ------------------------------------------------------------------------
    // CAMERA, PARTICLES, CLOTHS & VFX
    // ------------------------------------------------------------------------

    private fun updateCamera(realDt: Float) {
        val p = state.player
        val b = state.boss
        val cam = state.camera

        val midX = ((p.x + b.x) * 0.5f).coerceIn(-210f, 210f)
        val dist = abs(p.x - b.x)

        val targetZoom = when {
            p.action == PlayerAction.SLOWMO_COUNTER -> 1.32f
            b.action == BossAction.SKY_LEAP_SLAM && b.y > 60f -> 0.85f
            b.action == BossAction.PHASE_TRANSITION -> 1.12f
            dist > 340f -> 0.88f
            dist < 170f -> 1.04f
            else -> 0.96f
        }
        val targetY = when {
            b.action == BossAction.SKY_LEAP_SLAM && b.y > 80f -> 150f
            p.action == PlayerAction.SLOWMO_COUNTER -> 112f
            else -> 102f
        }

        val lerpFactor = (realDt * 6.5f).coerceIn(0f, 1f)
        val nextX = cam.x + (midX - cam.x) * lerpFactor
        val nextY = cam.y + (targetY - cam.y) * lerpFactor
        val nextZoom = cam.zoom + (targetZoom - cam.zoom) * lerpFactor

        val nextShake = max(0f, cam.shakeIntensity - realDt * 42f)
        val shakeX = if (nextShake > 0.2f) (rng.nextFloat() * 2f - 1f) * nextShake else 0f
        val shakeY = if (nextShake > 0.2f) (rng.nextFloat() * 2f - 1f) * nextShake * 0.7f else 0f

        state = state.copy(
            camera = CameraState(
                x = nextX,
                y = nextY,
                zoom = nextZoom,
                shakeIntensity = nextShake,
                shakeOffsetX = shakeX,
                shakeOffsetY = shakeY
            )
        )
    }

    private fun updateScreenFlashes(realDt: Float) {
        state = state.copy(
            parryFlashAlpha = max(0f, state.parryFlashAlpha - realDt * 3.2f),
            playerDamageVignette = max(0f, state.playerDamageVignette - realDt * 2.2f),
            leftZonePulse = max(0f, state.leftZonePulse - realDt * 4.5f),
            rightZonePulse = max(0f, state.rightZonePulse - realDt * 4.5f)
        )
    }

    private fun spawnParrySparks(x: Float, y: Float, count: Int) {
        val list = List(count) {
            val angle = rng.nextFloat() * (Math.PI * 2.0)
            val speed = 180f + rng.nextFloat() * 520f
            Particle(
                x = x,
                y = y,
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed).toFloat() + 90f,
                size = 2.5f + rng.nextFloat() * 4.5f,
                color = if (rng.nextFloat() < 0.55f) SunsetPaleGold else SunsetEmberOrange,
                life = 0.28f + rng.nextFloat() * 0.34f,
                maxLife = 0.62f,
                gravity = 640f,
                isSpark = true
            )
        }
        state = state.copy(particles = (state.particles + list).takeLast(140))
    }

    private fun spawnHitSparks(x: Float, y: Float, color: Color, count: Int) {
        val list = List(count) {
            val angle = rng.nextFloat() * (Math.PI * 2.0)
            val speed = 130f + rng.nextFloat() * 360f
            Particle(
                x = x,
                y = y,
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed).toFloat() + 60f,
                size = 2.5f + rng.nextFloat() * 4f,
                color = color,
                life = 0.22f + rng.nextFloat() * 0.28f,
                maxLife = 0.5f,
                gravity = 520f,
                isSpark = true
            )
        }
        state = state.copy(particles = (state.particles + list).takeLast(140))
    }

    private fun spawnDustBurst(x: Float, y: Float, count: Int) {
        val list = List(count) {
            Particle(
                x = x + (rng.nextFloat() - 0.5f) * 32f,
                y = y + rng.nextFloat() * 10f,
                vx = (rng.nextFloat() - 0.5f) * 210f,
                vy = 45f + rng.nextFloat() * 120f,
                size = 5f + rng.nextFloat() * 9f,
                color = SunsetEmberOrange.copy(alpha = 0.55f),
                life = 0.32f + rng.nextFloat() * 0.28f,
                maxLife = 0.6f,
                gravity = 160f,
                isSpark = false
            )
        }
        state = state.copy(particles = (state.particles + list).takeLast(140))
    }

    private fun spawnCallout(text: String, x: Float, y: Float, color: Color, scale: Float = 1f) {
        val c = FloatingCallout(
            id = nextId++,
            text = text,
            x = x,
            y = y,
            color = color,
            life = 0.78f,
            maxLife = 0.78f,
            scale = scale
        )
        state = state.copy(callouts = (state.callouts + c).takeLast(6))
    }

    private fun spawnAmbientEmber(randomX: Boolean, isPhase2: Boolean): Particle {
        return Particle(
            x = if (randomX) (rng.nextFloat() * 2f - 1f) * 520f else -520f + rng.nextFloat() * 1040f,
            y = if (randomX) rng.nextFloat() * 340f else -10f,
            vx = (if (isPhase2) -85f else -42f) + (rng.nextFloat() - 0.5f) * 35f,
            vy = (if (isPhase2) 68f else 28f) + rng.nextFloat() * 44f,
            size = 1.8f + rng.nextFloat() * 3.2f,
            color = if (rng.nextFloat() < 0.5f) SunsetGold else SunsetEmberOrange,
            life = 2.5f + rng.nextFloat() * 3.5f,
            maxLife = 6f,
            gravity = 0f,
            isSpark = true
        )
    }

    private fun updateAmbientWorld(dt: Float) {
        val isPhase2 = state.boss.phase >= 2
        val embers = state.ambientEmbers.map { e ->
            val nx = e.x + e.vx * dt
            val ny = e.y + e.vy * dt + sin(state.worldTime * 2f + e.x * 0.02f) * 14f * dt
            val nLife = e.life - dt
            if (nLife <= 0f || ny > 380f || nx < -580f) {
                spawnAmbientEmber(randomX = false, isPhase2 = isPhase2)
            } else {
                e.copy(x = nx, y = ny, life = nLife)
            }
        }
        state = state.copy(
            worldTime = state.worldTime + dt,
            ambientEmbers = embers
        )
    }

    private fun updateParticles(dt: Float) {
        if (state.particles.isEmpty()) return
        val next = state.particles.mapNotNull { pt ->
            val life = pt.life - dt
            if (life <= 0f) null
            else pt.copy(
                x = pt.x + pt.vx * dt,
                y = max(0f, pt.y + pt.vy * dt),
                vy = pt.vy - pt.gravity * dt,
                life = life
            )
        }
        state = state.copy(particles = next)
    }

    private fun updateTrails(dt: Float) {
        val nextP = state.playerTrail.mapNotNull {
            val l = it.life - dt
            if (l <= 0f) null else it.copy(life = l)
        }
        val nextB = state.bossTrail.mapNotNull {
            val l = it.life - dt
            if (l <= 0f) null else it.copy(life = l)
        }
        state = state.copy(playerTrail = nextP, bossTrail = nextB)
    }

    private fun updateCallouts(realDt: Float) {
        if (state.callouts.isEmpty()) return
        val next = state.callouts.mapNotNull { c ->
            val l = c.life - realDt
            if (l <= 0f) null else c.copy(y = c.y + 42f * realDt, life = l)
        }
        state = state.copy(callouts = next)
    }

    private fun updateCloths(dt: Float) {
        val p = state.player
        val b = state.boss
        val windX = if (b.phase >= 2) -92f else -52f

        val heroAnchorY = p.y + if (p.action == PlayerAction.CROUCH) 72f else 134f
        val nextScarf = simulateRibbon(
            nodes = p.scarf,
            anchorX = p.x - p.facing * 6f,
            anchorY = heroAnchorY,
            segLen = 11.5f,
            windX = windX - p.vx * 0.25f,
            dt = dt,
            wavePhase = state.worldTime * 9f
        )

        val bossAnchorY = b.y + 156f
        val nextCloak = simulateRibbon(
            nodes = b.cloak,
            anchorX = b.x - b.facing * 10f,
            anchorY = bossAnchorY,
            segLen = 14f,
            windX = windX * 1.15f,
            dt = dt,
            wavePhase = state.worldTime * 7.5f + 1.4f
        )

        state = state.copy(
            player = p.copy(scarf = nextScarf),
            boss = b.copy(cloak = nextCloak)
        )
    }

    private fun simulateRibbon(
        nodes: List<ScarfNode>,
        anchorX: Float,
        anchorY: Float,
        segLen: Float,
        windX: Float,
        dt: Float,
        wavePhase: Float
    ): List<ScarfNode> {
        if (nodes.isEmpty()) return nodes
        val result = ArrayList<ScarfNode>(nodes.size)
        result.add(ScarfNode(anchorX, anchorY))
        for (i in 1 until nodes.size) {
            val prev = result[i - 1]
            val cur = nodes[i]
            val flutterY = sin(wavePhase - i * 0.7f) * 32f * dt
            val tx = cur.x + windX * dt
            val ty = cur.y + flutterY - 18f * dt
            val dx = tx - prev.x
            val dy = ty - prev.y
            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(0.001f)
            val nx = prev.x + (dx / dist) * segLen
            val ny = max(4f, prev.y + (dy / dist) * segLen)
            result.add(ScarfNode(nx, ny))
        }
        return result
    }
}
