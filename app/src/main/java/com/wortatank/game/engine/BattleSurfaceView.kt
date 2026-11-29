package com.wortatank.game.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.wortatank.game.audio.SoundEngine
import com.wortatank.game.model.BlackHoleVortex
import com.wortatank.game.model.EmoteType
import com.wortatank.game.model.GameMode
import com.wortatank.game.model.LandMine
import com.wortatank.game.model.LaserBeam
import com.wortatank.game.model.MatchConfig
import com.wortatank.game.model.Particle
import com.wortatank.game.model.ParticleKind
import com.wortatank.game.model.Projectile
import com.wortatank.game.model.TankEntity
import com.wortatank.game.model.TankStyles
import com.wortatank.game.model.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

interface BattleListener {
    fun onHudSync(activeTank: TankEntity, wind: Float, tanks: List<TankEntity>, isActionPhase: Boolean)
    fun onToast(message: String)
    fun onWhoopsie()
    fun onMatchOver(winnerTeam: Int, winnerName: String, tanks: List<TankEntity>, teamsMode: Boolean)
    fun onLanLocalMove(idx: Int, x: Float, y: Float, slope: Float, aimAngle: Float) {}
    fun onLanLocalFire(idx: Int, aimAngle: Float, power: Float, weaponId: String, targetX: Float) {}
}

/**
 * 60fps Native Android SurfaceView Game Engine with:
 * - Smart Look-Ahead Cinematic Projectile & Impact Camera
 * - Full 16-Weapon Arsenal (Black Hole, Plasma Bounce, Volcano, Sticky, Pulse, Land Mine, Teleport, etc.)
 * - Deterministic Seeded LAN Multiplayer Sync + Local/Remote Turn Locking
 * - Multi-Tank Single Player (2-6 tanks) + AI Allies
 * - Funny Arabic Banter, Double/Triple, Whoopsie & Custom Comic Emotes
 */
class BattleSurfaceView(
    context: Context,
    val sound: SoundEngine,
    private val listener: BattleListener
) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val terrain = TerrainEngine(1600, 900)
    private val tankRenderer = TankRenderer()
    private val vfxRenderer = WeaponVfxRenderer()

    @Volatile private var running = false
    private var gameThread: Thread? = null

    private var config = MatchConfig()
    private var matchRng: Random = Random(0L)
    private var localTankIdx: Int = -1
    private var lastMoveSyncMs: Long = 0L

    private val tanks = mutableListOf<TankEntity>()
    private val projectiles = mutableListOf<Projectile>()
    private val particles = mutableListOf<Particle>()
    private val beams = mutableListOf<LaserBeam>()
    private val landMines = mutableListOf<LandMine>()
    private val blackHoles = mutableListOf<BlackHoleVortex>()

    private var activeIdx = 0
    private var phase = "aim" // aim, firing, settle, gameover
    private var wind = 0f
    private var tick = 0
    private var settleTimer = 0
    private var aiThinkTimer = 0
    private var aiPendingPlan: AiShotPlan? = null
    private var shakeMag = 0f
    private var flashAlpha = 0f

    // Shot tracking for Double/Triple/Whoopsie/Funny Miss
    private val shotDamage = mutableMapOf<Int, Int>()
    private var turnKilledEnemy = false
    private var lastImpactX = 0f
    private var lastImpactY = 0f
    private var hasImpact = false

    // Cinematic Look-Ahead Camera
    private var camX = 800f
    private var camY = 480f
    private var camTargetX = 800f
    private var camTargetY = 480f
    private var camZoom = 0.85f
    private var camTargetZoom = 0.85f
    private var impactHoldTimer = 0
    private var impactHoldX = 800f
    private var impactHoldY = 450f

    // Player controls
    @Volatile var moveLeft = false
    @Volatile var moveRight = false
    @Volatile var aimPower = 0.68f

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 254, 240, 138)
        style = Paint.Style.FILL
    }
    private val laserGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }

    private val farMissJokes = listOf(
        "😂 وين رايح فيها؟ ضربت المريخ!",
        "🎯 القذيفة راحت تسلم ع الجيران!",
        "🫣 شكلك عم تصوّب وعيونك مغمضين!",
        "✈️ هي قذيفة ولا طيارة شحن؟",
        "😅 الرمية حلوة… بس الغلط بالخريطة!"
    )
    private val nearMissJokes = listOf(
        "😱 مرّت من فوق راسه بشعرة!",
        "💨 طيّرتله الهوائي بس!",
        "😂 شعرة واحدة وكانت قاضية!"
    )
    private val selfHitJokes = listOf(
        "🤦‍♂️ يا غالي قذفت حالك!",
        "😂 نيران صديقة على نفسك!",
        "💥 نسيت تطلق لقدّام؟"
    )

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    fun startMatch(
        cfg: MatchConfig,
        seed: Long = System.currentTimeMillis(),
        localTankIdx: Int = -1,
        rosterNames: List<String> = emptyList()
    ) {
        synchronized(this) {
            config = cfg
            this.localTankIdx = localTankIdx
            matchRng = Random(seed)
            terrain.generate(cfg.theme, seed)

            tanks.clear()
            projectiles.clear()
            particles.clear()
            beams.clear()
            landMines.clear()
            blackHoles.clear()
            shotDamage.clear()

            aiPendingPlan = null
            aiThinkTimer = 0
            settleTimer = 0
            shakeMag = 0f
            flashAlpha = 0f
            moveLeft = false
            moveRight = false
            turnKilledEnemy = false
            hasImpact = false
            impactHoldTimer = 0
            lastMoveSyncMs = 0L

            val count = cfg.tankCount.coerceIn(2, 6)
            val allies = if (cfg.mode == GameMode.PVAI && count >= 3) cfg.aiAllies.coerceIn(0, count - 2) else 0
            val useTeams = cfg.teamsMode || allies > 0

            val slots = (0 until count).map { i -> 220f + i * (1160f / (count - 1).coerceAtLeast(1)) }.shuffled(matchRng)
            for (i in 0 until count) {
                val style = TankStyles.ALL[i % TankStyles.ALL.size]
                val team = when {
                    !useTeams -> i
                    cfg.mode == GameMode.PVAI && allies > 0 -> if (i <= allies) 0 else 1
                    else -> i % 2
                }
                val isAi = cfg.mode == GameMode.PVAI && i != 0
                val rosterName = if (cfg.mode == GameMode.LAN) rosterNames.getOrNull(i)?.takeIf { it.isNotBlank() } else null
                val label = when {
                    rosterName != null -> rosterName
                    i == 0 -> cfg.playerName.ifBlank { "القائد" }
                    cfg.mode == GameMode.PVAI && allies > 0 && i <= allies -> "حليف ${style.labelAr}"
                    else -> "الدبابة ${style.labelAr}"
                }
                val sx = slots[i]
                val sy = terrain.findSurfaceY(sx)
                tanks.add(
                    TankEntity(
                        idx = i, name = label, style = style, team = team,
                        isAI = isAi, aiLevel = cfg.aiLevel,
                        x = sx, y = sy, slope = terrain.computeSlope(sx, sy),
                        aimAngle = if (sx < terrain.worldW / 2f) -0.65f else -PI.toFloat() + 0.65f,
                        hp = cfg.baseHp, maxHp = cfg.baseHp
                    )
                )
            }
            activeIdx = 0
            phase = "aim"
            wind = (matchRng.nextFloat() * 0.44f - 0.22f)
            camX = tanks[0].x; camY = tanks[0].y - 60f
            camTargetX = camX; camTargetY = camY
            camZoom = 0.85f; camTargetZoom = 0.85f
            notifyHud()
        }
    }

    private fun isLocalControlled(t: TankEntity): Boolean {
        return if (config.mode == GameMode.LAN) t.idx == localTankIdx else !t.isAI
    }

    private fun emitLanMoveThrottled(t: TankEntity) {
        if (config.mode != GameMode.LAN || !isLocalControlled(t)) return
        val now = System.currentTimeMillis()
        if (now - lastMoveSyncMs >= 60L) {
            lastMoveSyncMs = now
            listener.onLanLocalMove(t.idx, t.x, t.y, t.slope, t.aimAngle)
        }
    }

    fun applyRemoteMove(idx: Int, x: Float, y: Float, slope: Float, aimAngle: Float) {
        synchronized(this) {
            if (config.mode != GameMode.LAN || idx == localTankIdx) return
            val t = tanks.getOrNull(idx) ?: return
            if (!t.isAlive) return
            val dx = x - t.x
            t.x = x.coerceIn(50f, terrain.worldW - 50f)
            t.y = y.coerceIn(0f, terrain.worldH.toFloat())
            t.slope = slope
            t.aimAngle = aimAngle
            if (abs(dx) > 0.1f) t.wheelPhase += dx * 0.06f
        }
    }

    fun applyRemoteFire(idx: Int, aimAngle: Float, power: Float, weaponId: String, targetX: Float) {
        synchronized(this) {
            if (config.mode != GameMode.LAN || idx == localTankIdx) return
            val t = tanks.getOrNull(idx) ?: return
            if (!t.isAlive) return
            if (activeIdx != idx) activeIdx = idx
            if (phase != "aim") phase = "aim"
            t.aimAngle = aimAngle
            val w = WeaponType.entries.firstOrNull { it.id == weaponId } ?: WeaponType.SHELL
            t.selectedWeapon = w
            val targetOpt = if (w == WeaponType.METEOR || w == WeaponType.TELEPORT) targetX else null
            fireCurrentTank(powerOverride = power, meteorTargetX = targetOpt, fromRemote = true)
        }
    }

    fun selectWeapon(w: WeaponType) {
        synchronized(this) {
            val t = tanks.getOrNull(activeIdx) ?: return
            if (phase != "aim" || !isLocalControlled(t)) return
            if ((t.ammo[w] ?: 0) > 0) {
                t.selectedWeapon = w
                notifyHud()
            }
        }
    }

    fun fireCurrentTank(powerOverride: Float? = null, meteorTargetX: Float? = null, fromRemote: Boolean = false) {
        synchronized(this) {
            val t = tanks.getOrNull(activeIdx) ?: return
            if (phase != "aim" || !t.isAlive) return
            if (!fromRemote && !isLocalControlled(t)) return
            performFire(t, powerOverride, meteorTargetX, fromRemote)
        }
    }

    private fun performFire(t: TankEntity, powerOverride: Float?, meteorTargetX: Float?, fromRemote: Boolean) {
        val w = t.selectedWeapon
        val rem = t.ammo[w] ?: 0
        if (rem <= 0) return
        if (rem < 900) t.ammo[w] = rem - 1

        shotDamage.clear()
        turnKilledEnemy = false
        hasImpact = false

        val pwr = (powerOverride ?: aimPower).coerceIn(0.18f, 1f)
        val resolvedTargetX = when (w) {
            WeaponType.METEOR -> meteorTargetX ?: tanks.firstOrNull { it.isAlive && it.idx != t.idx && it.team != t.team }?.x ?: 800f
            WeaponType.TELEPORT -> (meteorTargetX ?: (t.x + cos(t.aimAngle) * (150f + pwr * 450f))).coerceIn(60f, terrain.worldW - 60f)
            else -> meteorTargetX ?: 0f
        }

        if (!fromRemote && config.mode == GameMode.LAN) {
            // Flush the final position before the shot; the throttled move may be stale.
            listener.onLanLocalMove(t.idx, t.x, t.y, t.slope, t.aimAngle)
            listener.onLanLocalFire(t.idx, t.aimAngle, pwr, w.id, resolvedTargetX)
        }

        // Utility weapons
        if (w == WeaponType.SHIELD) {
            t.shieldTurns = 2
            sound.playHitMarker(true)
            listener.onToast("🛡️ تم تفعيل درع الطاقة لـ ${t.name}!")
            beginSettle(40)
            return
        }
        if (w == WeaponType.HEAL) {
            t.hp = (t.hp + (t.maxHp * 0.35f).toInt()).coerceAtMost(t.maxHp)
            sound.playHitMarker(true)
            listener.onToast("✚ تم إصلاح ${t.name}!")
            beginSettle(40)
            return
        }
        if (w == WeaponType.TELEPORT) {
            val tx = resolvedTargetX
            val ty = terrain.findSurfaceY(tx)
            particles.add(Particle(ParticleKind.FLASH, t.x, t.y - 18f, 0f, 0f, 14f, 52f, 14, 14, w.accentColor))
            for (i in 0 until 12) {
                val a = matchRng.nextFloat() * 6.28f; val s = 2f + matchRng.nextFloat() * 4.5f
                particles.add(Particle(ParticleKind.SPARK, t.x, t.y - 18f, cos(a) * s, sin(a) * s - 1f, 3f, 3f, 28, 28, w.accentColor))
            }
            t.x = tx
            t.y = ty
            t.slope = terrain.computeSlope(tx, ty)
            particles.add(Particle(ParticleKind.FLASH, tx, ty - 18f, 0f, 0f, 14f, 58f, 16, 16, Color.WHITE))
            for (i in 0 until 14) {
                val a = matchRng.nextFloat() * 6.28f; val s = 2f + matchRng.nextFloat() * 5f
                particles.add(Particle(ParticleKind.SPARK, tx, ty - 18f, cos(a) * s, sin(a) * s - 1.2f, 3f, 3f, 32, 32, w.accentColor))
            }
            impactHoldX = tx; impactHoldY = ty - 30f; impactHoldTimer = 60
            sound.playHitMarker(true)
            listener.onToast("✨ انتقال آني لـ ${t.name}!")
            beginSettle(40)
            return
        }

        t.recoil = 10f
        t.smokeTimer = 95
        phase = "firing"

        val mx = t.x + cos(t.aimAngle) * 32f
        val my = t.y - 26f + sin(t.aimAngle) * 32f

        if (w == WeaponType.METEOR) {
            val targetX = resolvedTargetX
            val sx = targetX - 240f
            val sy = -45f
            val ang = atan2(terrain.findSurfaceY(targetX) - sy, targetX - sx)
            sound.playRocket()
            projectiles.add(Projectile(t.idx, WeaponType.METEOR, sx, sy, cos(ang) * 16f, sin(ang) * 16f))
            listener.onToast("☄️ استدعاء النيزك السماوي!")
            notifyHud()
            return
        }

        if (w == WeaponType.LASER) {
            sound.playRocket()
            val ex = mx + cos(t.aimAngle) * 1400f
            val ey = my + sin(t.aimAngle) * 1400f
            beams.add(LaserBeam(mx, my, ex, ey))
            shakeMag = 10f
            val hitTankIds = mutableSetOf<Int>()
            var step = 30f
            while (step < 1400f) {
                val bx = mx + cos(t.aimAngle) * step
                val by = my + sin(t.aimAngle) * step
                if (bx < 0f || bx >= terrain.worldW || by < 0f || by >= terrain.worldH) break
                if (terrain.isSolid(bx, by)) terrain.carveCrater(bx, by, 14f, w.accentColor)
                for (tk in tanks) {
                    if (tk.isAlive && tk.idx != t.idx && tk.idx !in hitTankIds && hypot(tk.x - bx, (tk.y - 18f) - by) < 32f) {
                        hitTankIds.add(tk.idx)
                        applyDamage(tk, w.damage, t.idx)
                    }
                }
                step += 26f
            }
            beginSettle(55)
            return
        }

        val spd = 6.5f + pwr * 21.5f
        when (w) {
            WeaponType.ROCKET -> {
                sound.playRocket()
                for (i in 0 until 3) {
                    val sp = (i - 1) * 0.13f
                    projectiles.add(
                        Projectile(
                            t.idx, WeaponType.ROCKET, mx, my,
                            cos(t.aimAngle + sp) * spd * (0.94f + i * 0.05f),
                            sin(t.aimAngle + sp) * spd * (0.94f + i * 0.05f),
                            delay = i * 5
                        )
                    )
                }
            }
            WeaponType.TRIPLE -> {
                sound.playCannon()
                for (i in -1..1) {
                    val sp = i * 0.08f
                    projectiles.add(Projectile(t.idx, WeaponType.TRIPLE, mx, my, cos(t.aimAngle + sp) * spd, sin(t.aimAngle + sp) * spd))
                }
            }
            WeaponType.PLASMA -> {
                sound.playRocket()
                projectiles.add(Projectile(t.idx, WeaponType.PLASMA, mx, my, cos(t.aimAngle) * spd, sin(t.aimAngle) * spd, bouncesLeft = 3))
            }
            else -> {
                sound.playCannon()
                projectiles.add(Projectile(t.idx, w, mx, my, cos(t.aimAngle) * spd, sin(t.aimAngle) * spd))
                // Eject spinning brass shell casing!
                val backDir = if (cos(t.aimAngle) >= 0f) -1f else 1f
                particles.add(
                    Particle(
                        ParticleKind.CASING, t.x, t.y - 26f,
                        backDir * (2.5f + Random.nextFloat() * 2f),
                        -4.5f - Random.nextFloat() * 2f,
                        4f, 4f, 55, 55, Color.parseColor("#F59E0B"), 0f, backDir * 14f
                    )
                )
            }
        }
        notifyHud()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        synchronized(this) {
            val t = tanks.getOrNull(activeIdx) ?: return true
            if (phase != "aim" || !isLocalControlled(t) || !t.isAlive) return true
            val wx = (event.x - width / 2f) / camZoom + camX
            val wy = (event.y - height / 2f) / camZoom + camY

            if ((t.selectedWeapon == WeaponType.METEOR || t.selectedWeapon == WeaponType.TELEPORT) && event.action == MotionEvent.ACTION_DOWN) {
                fireCurrentTank(1f, wx)
                return true
            }
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                t.aimAngle = atan2(wy - (t.y - 26f), wx - t.x)
                aimPower = (hypot(wx - t.x, wy - (t.y - 26f)) / 480f).coerceIn(0.2f, 1f)
                sound.playAimTick()
                emitLanMoveThrottled(t)
            }
        }
        return true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        gameThread = Thread(this, "WortaTankLoop").also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        try { gameThread?.join(500) } catch (_: Throwable) {}
        gameThread = null
    }

    override fun run() {
        while (running) {
            val t0 = System.nanoTime()
            synchronized(this) { stepPhysics() }
            val canvas = try { holder.lockCanvas() } catch (_: Throwable) { null }
            if (canvas != null) {
                try {
                    synchronized(this) { render(canvas) }
                } finally {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Throwable) {}
                }
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            val sleepMs = (16L - elapsedMs).coerceAtLeast(2L)
            try { Thread.sleep(sleepMs) } catch (_: Throwable) {}
        }
    }

    private fun stepPhysics() {
        tick++
        if (shakeMag > 0.2f) shakeMag *= 0.86f else shakeMag = 0f
        if (flashAlpha > 0.01f) flashAlpha *= 0.82f else flashAlpha = 0f
        if (impactHoldTimer > 0) impactHoldTimer--

        val active = tanks.getOrNull(activeIdx)
        if (phase == "aim" && active != null && active.isAlive) {
            if (isLocalControlled(active)) {
                val dir = (if (moveRight) 1 else 0) - (if (moveLeft) 1 else 0)
                if (dir != 0 && active.fuel > 0f) {
                    val nx = (active.x + dir * 2.6f).coerceIn(50f, terrain.worldW - 50f)
                    val ny = terrain.findSurfaceY(nx, (active.y - 36f).coerceAtLeast(0f))
                    if (active.y - ny < 28f) {
                        active.x = nx; active.y = ny
                        active.vx = dir * 2.6f
                        active.slope = terrain.computeSlope(nx, ny)
                        active.wheelPhase += dir * 0.16f
                        active.fuel = (active.fuel - 0.55f).coerceAtLeast(0f)
                        emitLanMoveThrottled(active)
                    }
                } else {
                    active.vx = 0f
                }
            } else if (active.isAI && config.mode != GameMode.LAN) {
                if (aiPendingPlan == null) {
                    aiPendingPlan = AiController.choosePlan(active, tanks, isTeamsMatch(), terrain, wind)
                    aiThinkTimer = 36
                } else if (aiThinkTimer > 0) {
                    aiThinkTimer--
                    val plan = aiPendingPlan!!
                    active.aimAngle += (plan.aimAngle - active.aimAngle) * 0.14f
                } else {
                    val plan = aiPendingPlan!!
                    aiPendingPlan = null
                    active.selectedWeapon = plan.weapon
                    active.aimAngle = plan.aimAngle
                    performFire(active, plan.power, null, fromRemote = false)
                }
            } else {
                active.vx = 0f
            }
        }

        for (t in tanks) {
            if (t.recoil > 0.05f) t.recoil *= 0.84f else t.recoil = 0f
            if (t.hurtTimer > 0) t.hurtTimer--
            if (t.smokeTimer > 0) t.smokeTimer--
            if (t.emoteTimer > 0) t.emoteTimer--
            // Settle tank onto terrain if carved below
            val surf = terrain.findSurfaceY(t.x, (t.y - 24f).coerceAtLeast(0f))
            if (t.y < surf) t.y = (t.y + 4.5f).coerceAtMost(surf)
            t.slope = terrain.computeSlope(t.x, t.y)
        }

        // Update planted land mines (proximity trigger)
        val itM = landMines.iterator()
        while (itM.hasNext()) {
            val m = itM.next()
            val triggered = tanks.any { tk ->
                tk.isAlive &&
                    !(tk.idx == m.ownerIdx && activeIdx == m.ownerIdx) &&
                    hypot(tk.x - m.x, (tk.y - 10f) - m.y) < 28f
            }
            if (triggered) {
                itM.remove()
                explode(m.x, m.y, WeaponType.MINE.blastRadius, WeaponType.MINE.damage, WeaponType.MINE.accentColor, m.ownerIdx)
            }
        }

        // Update active black hole vortices
        val itBh = blackHoles.iterator()
        while (itBh.hasNext()) {
            val bh = itBh.next()
            bh.life--
            if (bh.life % 10 == 0) {
                terrain.carveCrater(bh.x, bh.y, 18f, WeaponType.BLACKHOLE.accentColor)
            }
            for (tk in tanks) {
                if (!tk.isAlive) continue
                val dx = bh.x - tk.x
                val dy = bh.y - (tk.y - 16f)
                val dist = hypot(dx, dy)
                if (dist in 12f..180f) {
                    val pull = ((1f - dist / 180f) * 3.2f).coerceAtLeast(0.6f)
                    tk.x = (tk.x + (dx / dist) * pull).coerceIn(50f, terrain.worldW - 50f)
                    tk.y = (tk.y + (dy / dist) * pull * 0.65f).coerceIn(40f, terrain.worldH - 2f)
                }
            }
            if (bh.life <= 0) {
                explode(bh.x, bh.y, WeaponType.BLACKHOLE.blastRadius, WeaponType.BLACKHOLE.damage, WeaponType.BLACKHOLE.accentColor, bh.ownerIdx)
                itBh.remove()
            }
        }

        // Update projectiles
        val itP = projectiles.iterator()
        val spawned = mutableListOf<Projectile>()
        while (itP.hasNext()) {
            val p = itP.next()
            if (p.delay > 0) { p.delay--; continue }

            // Stuck sticky bomb fuse countdown
            if (p.stickyFuse > 0) {
                p.stickyFuse--
                if (p.stickyFuse == 0) {
                    explode(p.x, p.y, p.weapon.blastRadius, p.weapon.damage, p.weapon.accentColor, p.ownerIdx)
                    itP.remove()
                }
                continue
            }

            p.age++
            p.vy += if (p.weapon == WeaponType.ROCKET) 0.22f else 0.32f
            p.vx += wind * 0.05f

            if (p.weapon == WeaponType.MIRV && !p.splitDone && p.vy > 0.5f && p.age > 16) {
                p.splitDone = true
                sound.playCannon()
                for (k in -1..1) {
                    spawned.add(Projectile(p.ownerIdx, WeaponType.MIRV, p.x, p.y, p.vx + k * 2.2f, p.vy - 1.5f, isSub = true))
                }
                itP.remove()
                continue
            }

            if (tick % 2 == 0) {
                particles.add(Particle(ParticleKind.SMOKE, p.x, p.y, 0f, -0.3f, if (p.weapon == WeaponType.ROCKET) 7f else 4f, 14f, 22, 22))
            }

            var exploded = false
            for (sub in 0 until 3) {
                p.x += p.vx / 3f; p.y += p.vy / 3f
                val hitTank = tanks.firstOrNull { it.isAlive && (p.age > 8 || it.idx != p.ownerIdx) && hypot(it.x - p.x, (it.y - 18f) - p.y) < 26f }
                if (hitTank != null || terrain.isSolid(p.x, p.y)) {
                    when {
                        p.weapon == WeaponType.DRILL && hitTank == null && p.drilledFrames < 24 -> {
                            p.drilledFrames++
                            terrain.carveCrater(p.x, p.y, 12f, p.weapon.accentColor)
                        }
                        p.weapon == WeaponType.PLASMA && hitTank == null && p.bouncesLeft > 0 -> {
                            p.bouncesLeft--
                            p.x -= p.vx / 3f
                            p.y -= p.vy / 3f
                            terrain.carveCrater(p.x, p.y, 10f, p.weapon.accentColor)
                            val leftSolid = terrain.isSolid(p.x - 6f, p.y)
                            val rightSolid = terrain.isSolid(p.x + 6f, p.y)
                            val upSolid = terrain.isSolid(p.x, p.y - 6f)
                            val downSolid = terrain.isSolid(p.x, p.y + 6f)
                            if (leftSolid != rightSolid && upSolid == downSolid) {
                                p.vx = -p.vx * 0.85f
                                p.vy *= 0.88f
                            } else {
                                p.vy = -abs(p.vy) * 0.78f
                                p.vx *= 0.88f
                            }
                            sound.playHitMarker(false)
                            particles.add(Particle(ParticleKind.SHOCKWAVE, p.x, p.y, 0f, 0f, 4f, 24f, 12, 12, p.weapon.accentColor))
                            break
                        }
                        p.weapon == WeaponType.STICKY && p.stickyFuse < 0 -> {
                            p.vx = 0f
                            p.vy = 0f
                            p.stickyFuse = 50
                            sound.playHitMarker(false)
                            break
                        }
                        p.weapon == WeaponType.BLACKHOLE -> {
                            blackHoles.add(BlackHoleVortex(p.ownerIdx, p.x, p.y, life = 75, maxLife = 75))
                            sound.playRocket()
                            impactHoldX = p.x; impactHoldY = p.y; impactHoldTimer = 90
                            exploded = true
                            break
                        }
                        p.weapon == WeaponType.VOLCANO && !p.isSub -> {
                            explode(p.x, p.y, 38f, 12, p.weapon.accentColor, p.ownerIdx)
                            for (k in 0 until 5) {
                                val svx = -4.5f + matchRng.nextFloat() * 9.0f
                                val svy = -(7f + matchRng.nextFloat() * 5f)
                                spawned.add(Projectile(p.ownerIdx, WeaponType.VOLCANO, p.x, p.y - 6f, svx, svy, isSub = true))
                            }
                            exploded = true
                            break
                        }
                        p.weapon == WeaponType.PULSE -> {
                            val r = p.weapon.blastRadius
                            explode(p.x, p.y, r, p.weapon.damage, p.weapon.accentColor, p.ownerIdx)
                            particles.add(Particle(ParticleKind.SHOCKWAVE, p.x, p.y, 0f, 0f, 10f, (r + 60f) * 1.4f, 26, 26, p.weapon.accentColor))
                            for (tk in tanks) {
                                if (!tk.isAlive) continue
                                val dx = tk.x - p.x
                                val dy = (tk.y - 16f) - p.y
                                val dist = hypot(dx, dy)
                                if (dist < r + 60f) {
                                    val pushRatio = (1f - dist / (r + 60f)).coerceIn(0.2f, 1f)
                                    val dirX = if (abs(dx) < 2f) (if (tk.idx % 2 == 0) 1f else -1f) else (dx / dist)
                                    tk.x = (tk.x + dirX * pushRatio * 68f).coerceIn(50f, terrain.worldW - 50f)
                                    tk.y = (tk.y - pushRatio * 24f).coerceAtLeast(40f)
                                }
                            }
                            exploded = true
                            break
                        }
                        p.weapon == WeaponType.MINE -> {
                            if (hitTank != null) {
                                explode(p.x, p.y, p.weapon.blastRadius, p.weapon.damage, p.weapon.accentColor, p.ownerIdx)
                            } else {
                                landMines.add(LandMine(p.ownerIdx, p.x, p.y))
                                sound.playHitMarker(false)
                            }
                            exploded = true
                            break
                        }
                        else -> {
                            explode(p.x, p.y, p.weapon.blastRadius, p.weapon.damage, p.weapon.accentColor, p.ownerIdx)
                            exploded = true
                            break
                        }
                    }
                }
            }
            if (exploded || p.x < -180f || p.x > terrain.worldW + 180f || p.y > terrain.worldH + 80f) {
                itP.remove()
            }
        }
        projectiles.addAll(spawned)
        if (phase == "firing" && projectiles.isEmpty() && blackHoles.isEmpty()) beginSettle(90)

        // Update beams & particles
        beams.removeAll { it.life--; it.life <= 0 }
        particles.removeAll { pt ->
            pt.life--
            if (pt.kind == ParticleKind.SHOCKWAVE || pt.kind == ParticleKind.FLASH) {
                pt.radius += (pt.maxRadius - pt.radius) * 0.24f
            } else {
                pt.x += pt.vx; pt.y += pt.vy; pt.rotation += pt.vRot
                if (pt.kind == ParticleKind.SPARK || pt.kind == ParticleKind.DEBRIS || pt.kind == ParticleKind.CASING) pt.vy += 0.24f
                if (pt.kind == ParticleKind.SMOKE) pt.radius += 0.3f
            }
            pt.life <= 0
        }

        if (phase == "settle") {
            settleTimer--
            if (settleTimer <= 0) advanceTurn()
        }

        updateCinematicCamera()
    }

    private fun explode(cx: Float, cy: Float, radius: Float, maxDmg: Int, accent: Int, ownerIdx: Int) {
        terrain.carveCrater(cx, cy, radius, accent)
        sound.playExplosion(radius / 52f)
        shakeMag = (shakeMag + radius * 0.18f).coerceAtMost(18f)
        flashAlpha = 0.26f
        lastImpactX = cx; lastImpactY = cy; hasImpact = true
        impactHoldX = cx; impactHoldY = cy; impactHoldTimer = 115

        particles.add(Particle(ParticleKind.FLASH, cx, cy, 0f, 0f, radius * 0.4f, radius * 1.5f, 10, 10, Color.WHITE))
        particles.add(Particle(ParticleKind.SHOCKWAVE, cx, cy, 0f, 0f, 6f, radius * 2.1f, 22, 22, Color.parseColor("#FDE68A")))
        for (i in 0 until 12) {
            val a = Random.nextFloat() * 6.28f; val s = 0.8f + Random.nextFloat() * 3.5f
            particles.add(Particle(ParticleKind.FIRE, cx, cy, cos(a) * s, sin(a) * s - 1f, 14f + Random.nextFloat() * 14f, 30f, 30, 30, accent))
        }
        for (i in 0 until 10) {
            particles.add(Particle(ParticleKind.SMOKE, cx + (Random.nextFloat() - 0.5f) * radius * 0.6f, cy, (Random.nextFloat() - 0.5f) * 1.5f, -1.2f - Random.nextFloat() * 1.5f, 14f, 32f, 58, 58))
        }
        for (i in 0 until 16) {
            val a = -PI.toFloat() + Random.nextFloat() * PI.toFloat(); val s = 3f + Random.nextFloat() * 7f
            particles.add(Particle(ParticleKind.SPARK, cx, cy, cos(a) * s, sin(a) * s - 1.5f, 2.5f, 3f, 40, 40, accent))
        }

        for (t in tanks) {
            if (!t.isAlive) continue
            val d = hypot(t.x - cx, (t.y - 18f) - cy)
            if (d < radius + 30f) {
                val factor = (1f - d / (radius + 38f)).coerceIn(0.25f, 1f)
                applyDamage(t, (maxDmg * factor).toInt(), ownerIdx)
            }
        }
    }

    private fun applyDamage(tank: TankEntity, raw: Int, sourceIdx: Int) {
        val shooter = tanks.getOrNull(sourceIdx)
        if (isTeamsMatch() && shooter != null && tank.idx != shooter.idx && tank.team == shooter.team) return
        val dmg = if (tank.shieldTurns > 0) maxOf(2, (raw * 0.6f).toInt()) else raw
        tank.hp = (tank.hp - dmg).coerceAtLeast(0)
        tank.hurtTimer = 22
        shotDamage[tank.idx] = (shotDamage[tank.idx] ?: 0) + dmg
        if (shooter != null && shooter.idx != tank.idx) {
            shooter.totalDamageDealt += dmg
            sound.playHitMarker(dmg >= 26)
        }
        particles.add(Particle(ParticleKind.FLOAT_TEXT, tank.x, tank.y - 42f, 0f, -1.1f, 0f, 0f, 56, 56, Color.parseColor("#FB7185"), text = "-$dmg"))
        if (tank.hp > 0 && dmg >= 18 && tank.hp < tank.maxHp * 0.30f) {
            tank.emoteType = EmoteType.SWEAT_PANIC; tank.emoteTimer = 110
        }
        if (tank.hp <= 0) turnKilledEnemy = true
    }

    private fun beginSettle(frames: Int) {
        phase = "settle"
        settleTimer = frames
        evaluateShotHighlights()
        notifyHud()
    }

    private fun evaluateShotHighlights() {
        val shooter = tanks.getOrNull(activeIdx) ?: return
        val hitIds = shotDamage.filterValues { it > 0 }.keys
        val enemyHits = hitIds.filter { id ->
            val tk = tanks.getOrNull(id)
            tk != null && tk.idx != shooter.idx && (!isTeamsMatch() || tk.team != shooter.team)
        }
        val selfHit = hitIds.contains(shooter.idx)
        val maxEnemyDmg = enemyHits.maxOfOrNull { shotDamage[it] ?: 0 } ?: 0

        when {
            enemyHits.size >= 3 -> {
                shooter.emoteType = EmoteType.EVIL_LAUGH; shooter.emoteTimer = 130
                sound.playMultiHit(3)
                listener.onToast("⚡ تريبل أسطوري! 3 أهداف بضربة واحدة! 🔥")
            }
            enemyHits.size == 2 -> {
                shooter.emoteType = EmoteType.EVIL_LAUGH; shooter.emoteTimer = 130
                sound.playMultiHit(2)
                listener.onToast("🔥🔥 ضربة مزدوجة (DOUBLE)! 🔥🔥")
            }
            turnKilledEnemy || (maxEnemyDmg >= 28 && Random.nextFloat() < 0.45f) -> {
                shooter.emoteType = EmoteType.EVIL_LAUGH; shooter.emoteTimer = 120
                sound.playWhoopsie()
                listener.onWhoopsie()
            }
            selfHit && enemyHits.isEmpty() -> {
                listener.onToast(selfHitJokes.random())
            }
            enemyHits.isEmpty() && !selfHit && hasImpact -> {
                val closest = tanks.filter { it.isAlive && it.idx != shooter.idx && (!isTeamsMatch() || it.team != shooter.team) }
                    .minByOrNull { hypot(it.x - lastImpactX, it.y - lastImpactY) }
                if (closest != null) {
                    closest.emoteType = EmoteType.MOCK_LAUGH; closest.emoteTimer = 130
                    val d = hypot(closest.x - lastImpactX, closest.y - lastImpactY)
                    impactHoldX = (lastImpactX + closest.x) * 0.5f
                    impactHoldY = (lastImpactY + closest.y) * 0.5f
                    impactHoldTimer = 120
                    if (d in 36f..120f) listener.onToast(nearMissJokes.random())
                    else if (d > 155f) { sound.playFunnyMiss(); listener.onToast(farMissJokes.random()) }
                }
            }
        }
    }

    private fun advanceTurn() {
        val aliveTeams = tanks.filter { it.isAlive }.map { it.team }.distinct()
        if (aliveTeams.size <= 1) {
            phase = "gameover"
            sound.playVictory()
            val winTeam = aliveTeams.firstOrNull() ?: -1
            val winTank = tanks.firstOrNull { it.isAlive }
            listener.onMatchOver(winTeam, winTank?.name ?: "تعادل", tanks.map { it.copy(ammo = it.ammo.toMutableMap()) }, isTeamsMatch())
            return
        }
        var next = (activeIdx + 1) % tanks.size
        var guard = 0
        while (!tanks[next].isAlive && guard++ < tanks.size) next = (next + 1) % tanks.size
        activeIdx = next
        val t = tanks[activeIdx]
        t.fuel = 100f
        if (t.shieldTurns > 0) t.shieldTurns--
        if ((t.ammo[t.selectedWeapon] ?: 0) <= 0) t.selectedWeapon = WeaponType.SHELL
        wind = (wind + (matchRng.nextFloat() - 0.5f) * 0.14f).coerceIn(-0.24f, 0.24f)
        phase = "aim"
        notifyHud()
    }

    private fun updateCinematicCamera() {
        val active = tanks.getOrNull(activeIdx)
        val lead = projectiles.firstOrNull { it.delay <= 0 }
        val activeBh = blackHoles.firstOrNull()
        when {
            lead != null -> {
                val nearestEnemy = tanks.filter { it.isAlive && it.idx != lead.ownerIdx && (!isTeamsMatch() || it.team != (tanks.getOrNull(lead.ownerIdx)?.team ?: -1)) }
                    .minByOrNull { hypot(it.x - lead.x, it.y - lead.y) }
                var tx = lead.x + lead.vx * 12f
                var ty = lead.y + lead.vy * 6f
                if (nearestEnemy != null) {
                    tx = tx * 0.72f + nearestEnemy.x * 0.28f
                    ty = ty * 0.76f + nearestEnemy.y * 0.24f
                }
                camTargetX = tx; camTargetY = ty
                camTargetZoom = 0.78f
            }
            activeBh != null -> {
                camTargetX = activeBh.x; camTargetY = activeBh.y
                camTargetZoom = 0.84f
            }
            impactHoldTimer > 0 -> {
                camTargetX = impactHoldX; camTargetY = impactHoldY
                camTargetZoom = 0.84f
            }
            active != null -> {
                camTargetX = active.x; camTargetY = active.y - 50f
                camTargetZoom = 0.92f
            }
        }
        camX += (camTargetX - camX) * 0.1f
        camY += (camTargetY - camY) * 0.1f
        camZoom += (camTargetZoom - camZoom) * 0.1f
        val marginX = (width * 0.35f).coerceAtMost(terrain.worldW * 0.45f)
        camX = camX.coerceIn(marginX, (terrain.worldW - marginX).coerceAtLeast(marginX))
        camY = camY.coerceIn(120f, terrain.worldH - 120f)
    }

    private fun render(canvas: Canvas) {
        val vw = width.toFloat(); val vh = height.toFloat()
        terrain.drawSkyBackdrop(canvas, vw, vh, camX, tick)

        canvas.save()
        val sx = if (shakeMag > 0.3f) (Random.nextFloat() - 0.5f) * shakeMag else 0f
        val sy = if (shakeMag > 0.3f) (Random.nextFloat() - 0.5f) * shakeMag else 0f
        canvas.translate(vw / 2f + sx, vh / 2f + sy)
        canvas.scale(camZoom, camZoom)
        canvas.translate(-camX, -camY)

        canvas.drawBitmap(terrain.terrainBitmap, 0f, 0f, null)

        // Aim trajectory preview
        val active = tanks.getOrNull(activeIdx)
        if (phase == "aim" && active != null && active.isAlive && isLocalControlled(active) &&
            active.selectedWeapon != WeaponType.METEOR &&
            active.selectedWeapon != WeaponType.SHIELD &&
            active.selectedWeapon != WeaponType.HEAL &&
            active.selectedWeapon != WeaponType.TELEPORT
        ) {
            val mx = active.x + cos(active.aimAngle) * 32f
            val my = active.y - 26f + sin(active.aimAngle) * 32f
            if (active.selectedWeapon == WeaponType.LASER) {
                canvas.drawLine(mx, my, mx + cos(active.aimAngle) * 420f, my + sin(active.aimAngle) * 420f, laserGuidePaint)
            } else {
                val spd = 6.5f + aimPower * 21.5f
                var px = mx; var py = my
                var vx = cos(active.aimAngle) * spd; var vy = sin(active.aimAngle) * spd
                for (i in 1..16) {
                    px += vx * 1.5f; py += vy * 1.5f; vy += 0.32f * 1.5f; vx += wind * 0.05f * 1.5f
                    canvas.drawCircle(px, py, (4.2f - i * 0.14f).coerceAtLeast(1.8f), guidePaint)
                    if (terrain.isSolid(px, py)) break
                }
            }
        }

        for (m in landMines) vfxRenderer.drawLandMine(canvas, m, tick)
        for (t in tanks) tankRenderer.drawTank(canvas, t, phase == "aim" && t.idx == activeIdx, tick)
        for (bh in blackHoles) vfxRenderer.drawBlackHole(canvas, bh, tick)
        for (b in beams) vfxRenderer.drawBeam(canvas, b)
        for (p in projectiles) vfxRenderer.drawProjectile(canvas, p, tick)
        for (pt in particles) vfxRenderer.drawParticle(canvas, pt)
        canvas.restore()

        if (flashAlpha > 0.01f) {
            canvas.drawColor(Color.argb((flashAlpha * 255).toInt(), 255, 240, 200))
        }
    }

    private fun isTeamsMatch(): Boolean = config.teamsMode || (config.mode == GameMode.PVAI && config.aiAllies > 0)

    private fun notifyHud() {
        val active = tanks.getOrNull(activeIdx) ?: return
        val action = phase == "firing" || phase == "settle"
        val activeSnap = active.copy(ammo = active.ammo.toMutableMap())
        val tanksSnap = tanks.map { it.copy(ammo = it.ammo.toMutableMap()) }
        listener.onHudSync(activeSnap, wind, tanksSnap, action)
    }
}
