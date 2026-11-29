package com.wortatank.game.engine

import com.wortatank.game.model.AiLevel
import com.wortatank.game.model.TankEntity
import com.wortatank.game.model.WeaponType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

data class AiShotPlan(
    val aimAngle: Float,
    val power: Float,
    val weapon: WeaponType
)

/**
 * 3-Tier Tactical Ballistic AI Solver (Easy / Medium / Hard) with Team Ally awareness.
 */
object AiController {
    private const val GRAVITY = 0.32f

    fun choosePlan(
        ai: TankEntity,
        tanks: List<TankEntity>,
        teamsMode: Boolean,
        terrain: TerrainEngine,
        wind: Float
    ): AiShotPlan {
        val enemies = tanks.filter { it.isAlive && it.idx != ai.idx && (!teamsMode || it.team != ai.team) }
        val target = enemies.minByOrNull { hypot(it.x - ai.x, it.y - ai.y) }
            ?: return AiShotPlan(-0.6f, 0.5f, WeaponType.SHELL)

        // Smart utility check (heal / shield)
        if (ai.hp < ai.maxHp * 0.45f && (ai.ammo[WeaponType.SHIELD] ?: 0) > 0 && ai.shieldTurns == 0) {
            return AiShotPlan(ai.aimAngle, 0.5f, WeaponType.SHIELD)
        }
        if (ai.hp < ai.maxHp * 0.60f && (ai.ammo[WeaponType.HEAL] ?: 0) > 0) {
            return AiShotPlan(ai.aimAngle, 0.5f, WeaponType.HEAL)
        }

        val side = if (target.x >= ai.x) 1f else -1f
        val hard = ai.aiLevel == AiLevel.HARD
        val med = ai.aiLevel == AiLevel.MEDIUM

        var bestScore = Float.NEGATIVE_INFINITY
        var bestAngle = -0.65f
        var bestPower = 0.72f

        fun evaluate(localAngle: Float, power: Float) {
            if (power < 0.15f || power > 1f) return
            val aim = if (side > 0f) localAngle else PI.toFloat() - localAngle
            val speed = 6.5f + power * 21.5f
            var x = ai.x + cos(aim) * 28f
            var y = ai.y - 26f + sin(aim) * 28f
            var vx = cos(aim) * speed
            var vy = sin(aim) * speed
            var hit = false
            for (step in 0 until 240) {
                x += vx; y += vy
                vy += GRAVITY; vx += wind * 0.05f
                if (hypot(target.x - x, (target.y - 16f) - y) < 28f) { hit = true; break }
                if (terrain.isSolid(x, y)) break
                if (x < -120f || x > terrain.worldW + 120f || y > terrain.worldH + 60f) break
            }
            val miss = hypot(target.x - x, (target.y - 16f) - y)
            val own = hypot(ai.x - x, ai.y - y)
            val score = (if (hit) 160f else 0f) - miss - maxOf(0f, 65f - own) * 3.5f
            if (score > bestScore) {
                bestScore = score; bestAngle = localAngle; bestPower = power
            }
        }

        val angStep = if (hard) 0.06f else if (med) 0.09f else 0.13f
        val pSteps = if (hard) 12 else if (med) 9 else 7
        var a = -1.45f
        while (a <= 0.25f) {
            for (s in 0..pSteps) evaluate(a, (0.18f + s * (0.82f / pSteps)).coerceAtMost(1f))
            a += angStep
        }
        if (med || hard) {
            val ca = bestAngle; val cp = bestPower; val d = if (hard) 0.018f else 0.026f
            for (da in -2..2) for (dp in -2..2) evaluate(ca + da * d, cp + dp * d)
        }
        if (hard) {
            val ca = bestAngle; val cp = bestPower
            for (da in -2..2) for (dp in -2..2) evaluate(ca + da * 0.005f, cp + dp * 0.005f)
        }

        val angJitter = if (hard) 0.004f else if (med) 0.026f else 0.065f
        val pwrJitter = if (hard) 0.004f else if (med) 0.022f else 0.052f
        val finalLocal = bestAngle + (Random.nextFloat() - 0.5f) * angJitter
        val finalPower = (bestPower + (Random.nextFloat() - 0.5f) * pwrJitter).coerceIn(0.18f, 1f)
        val finalAim = if (side > 0f) finalLocal else PI.toFloat() - finalLocal

        // Pick fun tactical weapon occasionally
        val weapon = when {
            hard && bestScore < -50f && (ai.ammo[WeaponType.METEOR] ?: 0) > 0 -> WeaponType.METEOR
            (ai.ammo[WeaponType.ROCKET] ?: 0) > 0 && Random.nextFloat() < (if (hard) 0.35f else 0.2f) -> WeaponType.ROCKET
            (ai.ammo[WeaponType.MIRV] ?: 0) > 0 && Random.nextFloat() < 0.25f -> WeaponType.MIRV
            else -> WeaponType.SHELL
        }
        return AiShotPlan(finalAim, finalPower, weapon)
    }
}
