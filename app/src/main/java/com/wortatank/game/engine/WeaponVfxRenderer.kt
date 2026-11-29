package com.wortatank.game.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.wortatank.game.model.BlackHoleVortex
import com.wortatank.game.model.LandMine
import com.wortatank.game.model.LaserBeam
import com.wortatank.game.model.Particle
import com.wortatank.game.model.ParticleKind
import com.wortatank.game.model.Projectile
import com.wortatank.game.model.WeaponType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Native Android Canvas 2D Renderer for Realistic Weapons, Laser Beams, Hazards & Multi-Stage Explosions.
 */
class WeaponVfxRenderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 20f
        isFakeBoldText = true
    }
    private val arcRect = RectF()

    fun drawProjectile(canvas: Canvas, p: Projectile, tick: Int) {
        if (p.delay > 0) return
        val deg = Math.toDegrees(atan2(p.vy.toDouble(), p.vx.toDouble())).toFloat()
        canvas.save()
        canvas.translate(p.x, p.y)
        canvas.rotate(deg)

        when (p.weapon) {
            WeaponType.ROCKET -> {
                val fl = 0.8f + sin(tick * 0.8f + p.x) * 0.25f
                fill.color = Color.parseColor("#F97316")
                val flame = Path().apply { moveTo(-9f, -3f); lineTo(-28f * fl, 0f); lineTo(-9f, 3f); close() }
                canvas.drawPath(flame, fill)
                fill.color = Color.parseColor("#B91C1C")
                val finTop = Path().apply { moveTo(-10f, -3f); lineTo(-14f, -8.5f); lineTo(-6f, -3f); close() }
                val finBot = Path().apply { moveTo(-10f, 3f); lineTo(-14f, 8.5f); lineTo(-6f, 3f); close() }
                canvas.drawPath(finTop, fill); canvas.drawPath(finBot, fill)
                fill.color = Color.parseColor("#E2E8F0")
                val body = Path().apply { moveTo(-10f, -3.5f); lineTo(7f, -3.5f); lineTo(15f, 0f); lineTo(7f, 3.5f); lineTo(-10f, 3.5f); close() }
                canvas.drawPath(body, fill)
                fill.color = Color.parseColor("#EF4444")
                val nose = Path().apply { moveTo(7f, -3.4f); lineTo(15f, 0f); lineTo(7f, 3.4f); close() }
                canvas.drawPath(nose, fill)
            }
            WeaponType.METEOR -> {
                fill.shader = RadialGradient(-4f, 0f, 36f, Color.argb(220, 251, 146, 60), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(-4f, 0f, 36f, fill)
                fill.shader = null
                canvas.rotate(tick * 5f)
                fill.color = Color.parseColor("#292524")
                stroke.color = Color.parseColor("#FB923C"); stroke.strokeWidth = 2.4f
                canvas.drawCircle(0f, 0f, 15f, fill); canvas.drawCircle(0f, 0f, 15f, stroke)
                stroke.color = Color.parseColor("#FDE047"); stroke.strokeWidth = 2f
                canvas.drawLine(-8f, -5f, 2f, 0f, stroke); canvas.drawLine(2f, 0f, 8f, -4f, stroke)
            }
            WeaponType.DRILL -> {
                fill.color = Color.parseColor("#F97316")
                stroke.color = Color.parseColor("#090D14"); stroke.strokeWidth = 1.6f
                val d = Path().apply { moveTo(-10f, -5f); lineTo(3f, -5f); lineTo(16f, 0f); lineTo(3f, 5f); lineTo(-10f, 5f); close() }
                canvas.drawPath(d, fill); canvas.drawPath(d, stroke)
            }
            WeaponType.BLACKHOLE -> {
                // Swirling miniature dark singularity orb with glowing violet accretion arcs
                fill.shader = RadialGradient(0f, 0f, 22f, Color.argb(210, 168, 85, 247), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, 0f, 22f, fill)
                fill.shader = null
                canvas.rotate(tick * 10f)
                stroke.color = Color.parseColor("#D8B4FE")
                stroke.strokeWidth = 2.0f
                arcRect.set(-12f, -12f, 12f, 12f)
                canvas.drawArc(arcRect, 0f, 120f, false, stroke)
                canvas.drawArc(arcRect, 180f, 120f, false, stroke)
                fill.color = Color.parseColor("#090414")
                canvas.drawCircle(0f, 0f, 7.5f, fill)
                stroke.color = Color.parseColor("#A855F7")
                stroke.strokeWidth = 1.8f
                canvas.drawCircle(0f, 0f, 7.5f, stroke)
            }
            WeaponType.PLASMA -> {
                // Superheated cyan-white plasma sphere with crackling energy arcs
                val pulse = 1f + sin(tick * 0.7f + p.x) * 0.14f
                fill.shader = RadialGradient(0f, 0f, 22f * pulse, Color.argb(225, 6, 182, 212), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, 0f, 22f * pulse, fill)
                fill.shader = null
                canvas.rotate(tick * 8f)
                stroke.color = Color.parseColor("#67E8F9")
                stroke.strokeWidth = 1.8f
                arcRect.set(-11f, -11f, 11f, 11f)
                canvas.drawArc(arcRect, 20f, 95f, false, stroke)
                canvas.drawArc(arcRect, 200f, 95f, false, stroke)
                fill.color = Color.parseColor("#22D3EE")
                canvas.drawCircle(0f, 0f, 7.5f * pulse, fill)
                fill.color = Color.WHITE
                canvas.drawCircle(0f, 0f, 4.2f, fill)
            }
            WeaponType.VOLCANO -> {
                // Molten volcanic magma boulder with glowing lava veins
                fill.shader = RadialGradient(-3f, 0f, 22f, Color.argb(215, 239, 68, 68), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(-3f, 0f, 22f, fill)
                fill.shader = null
                canvas.rotate(tick * 6f)
                val rock = Path().apply {
                    moveTo(9f, 0f)
                    lineTo(5f, -7.5f)
                    lineTo(-4f, -8.5f)
                    lineTo(-9.5f, -2f)
                    lineTo(-6.5f, 7f)
                    lineTo(4f, 8f)
                    close()
                }
                fill.color = Color.parseColor("#3B130A")
                stroke.color = Color.parseColor("#F97316")
                stroke.strokeWidth = 2.0f
                canvas.drawPath(rock, fill)
                canvas.drawPath(rock, stroke)
                stroke.color = Color.parseColor("#FDE047")
                stroke.strokeWidth = 1.6f
                canvas.drawLine(-5f, -3f, 2f, 1f, stroke)
                canvas.drawLine(2f, 1f, 6f, -3f, stroke)
                canvas.drawLine(0f, 2f, -2f, 6f, stroke)
            }
            WeaponType.STICKY -> {
                // Tactical adhesive bomb canister with lime gel pads and blinking fuse LED
                val blinkFast = p.stickyFuse in 0..30
                val ledOn = if (blinkFast) (tick / 3) % 2 == 0 else (tick / 8) % 2 == 0
                fill.color = Color.parseColor("#84CC16")
                canvas.drawCircle(-5f, -5.5f, 3.2f, fill)
                canvas.drawCircle(5f, -5.5f, 3.2f, fill)
                canvas.drawCircle(-5f, 5.5f, 3.2f, fill)
                canvas.drawCircle(5f, 5.5f, 3.2f, fill)
                fill.color = Color.parseColor("#334155")
                stroke.color = Color.parseColor("#0F172A")
                stroke.strokeWidth = 1.6f
                canvas.drawCircle(0f, 0f, 7.5f, fill)
                canvas.drawCircle(0f, 0f, 7.5f, stroke)
                fill.color = if (ledOn) Color.parseColor("#EF4444") else Color.parseColor("#A3E635")
                canvas.drawCircle(0f, 0f, 3.0f, fill)
            }
            WeaponType.PULSE -> {
                // Sonic/EMP shock-ring warhead with trailing concentric waves
                fill.shader = RadialGradient(0f, 0f, 20f, Color.argb(190, 96, 165, 250), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, 0f, 20f, fill)
                fill.shader = null
                val wavePhase = (tick % 12) / 12f
                stroke.color = Color.argb(((1f - wavePhase) * 210).toInt(), 147, 197, 253)
                stroke.strokeWidth = 2.0f
                arcRect.set(-14f - wavePhase * 6f, -9f, 2f, 9f)
                canvas.drawArc(arcRect, 125f, 110f, false, stroke)
                stroke.color = Color.parseColor("#38BDF8")
                stroke.strokeWidth = 2.2f
                canvas.drawCircle(2f, 0f, 6.5f, stroke)
                fill.color = Color.parseColor("#E0F2FE")
                canvas.drawCircle(2f, 0f, 3.6f, fill)
            }
            WeaponType.MINE -> {
                // Airborne armored land-mine disc with warning rim and blinking LED
                canvas.rotate(tick * 7f)
                fill.color = Color.parseColor("#334155")
                stroke.color = Color.parseColor("#EAB308")
                stroke.strokeWidth = 2.0f
                canvas.drawCircle(0f, 0f, 8.5f, fill)
                canvas.drawCircle(0f, 0f, 8.5f, stroke)
                fill.color = Color.parseColor("#0F172A")
                canvas.drawCircle(0f, 0f, 4.8f, fill)
                val ledRed = (tick / 6) % 2 == 0
                fill.color = if (ledRed) Color.parseColor("#EF4444") else Color.parseColor("#22C55E")
                canvas.drawCircle(0f, 0f, 2.5f, fill)
            }
            else -> {
                // Realistic Tapered Brass-and-Steel AP Artillery Shell
                fill.shader = RadialGradient(-11f, 0f, 10f, Color.parseColor("#FDE047"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(-11f, 0f, 10f, fill)
                fill.shader = null
                fill.color = Color.parseColor("#94A3B8")
                stroke.color = Color.parseColor("#090D14"); stroke.strokeWidth = 1.6f
                val sh = Path().apply { moveTo(-9f, -4f); lineTo(3f, -4f); lineTo(13.5f, 0f); lineTo(3f, 4f); lineTo(-9f, 4f); close() }
                canvas.drawPath(sh, fill); canvas.drawPath(sh, stroke)
                fill.color = if (p.weapon == WeaponType.MIRV) Color.parseColor("#F43F5E") else Color.parseColor("#D97706")
                canvas.drawRect(-6.5f, -3.8f, -3.2f, 3.8f, fill)
            }
        }
        canvas.restore()
    }

    fun drawLandMine(canvas: Canvas, mine: LandMine, tick: Int) {
        val blinkRed = (tick / 12) % 2 == 0
        val ledColor = if (blinkRed) Color.parseColor("#EF4444") else Color.parseColor("#22C55E")
        val ledGlow = if (blinkRed) Color.argb(175, 239, 68, 68) else Color.argb(165, 34, 197, 94)

        canvas.save()
        canvas.translate(mine.x, mine.y)

        // Armored baseplate
        fill.shader = null
        fill.color = Color.parseColor("#1E293B")
        stroke.color = Color.parseColor("#090D14")
        stroke.strokeWidth = 1.6f
        val base = Path().apply {
            moveTo(-11f, 2f)
            lineTo(-8.5f, -4f)
            lineTo(8.5f, -4f)
            lineTo(11f, 2f)
            close()
        }
        canvas.drawPath(base, fill)
        canvas.drawPath(base, stroke)

        // Hazard accent brackets
        fill.color = Color.parseColor("#EAB308")
        canvas.drawRect(-7.5f, -2.5f, -4.5f, 0.5f, fill)
        canvas.drawRect(4.5f, -2.5f, 7.5f, 0.5f, fill)

        // Center armored pressure cap
        fill.color = Color.parseColor("#475569")
        arcRect.set(-5.5f, -7.5f, 5.5f, -0.5f)
        canvas.drawArc(arcRect, 180f, 180f, true, fill)
        canvas.drawArc(arcRect, 180f, 180f, true, stroke)

        // Blinking green/red armed LED with subtle halo
        fill.shader = RadialGradient(0f, -6.5f, 9f, ledGlow, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, -6.5f, 9f, fill)
        fill.shader = null
        fill.color = ledColor
        canvas.drawCircle(0f, -6.5f, 2.6f, fill)

        canvas.restore()
    }

    fun drawBlackHole(canvas: Canvas, bh: BlackHoleVortex, tick: Int) {
        val lifeRatio = (bh.life.toFloat() / bh.maxLife.coerceAtLeast(1)).coerceIn(0f, 1f)
        val scale = (0.35f + 0.65f * lifeRatio) * (1f + sin(tick * 0.25f) * 0.06f)
        val coreR = 16f * scale
        val outerR = 64f * scale

        canvas.save()
        canvas.translate(bh.x, bh.y)

        // Outer violet gravitational distortion aura
        fill.shader = RadialGradient(
            0f, 0f, outerR.coerceAtLeast(1f),
            intArrayOf(
                Color.argb((lifeRatio * 180).toInt(), 126, 34, 206),
                Color.argb((lifeRatio * 120).toInt(), 168, 85, 247),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.2f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, outerR, fill)
        fill.shader = null

        // Rotating violet accretion rings
        canvas.save()
        canvas.rotate(tick * 4.5f)
        for (i in 0 until 3) {
            val ringR = (24f + i * 11f) * scale
            stroke.color = when (i) {
                0 -> Color.argb((lifeRatio * 235).toInt(), 233, 213, 255)
                1 -> Color.argb((lifeRatio * 200).toInt(), 192, 132, 252)
                else -> Color.argb((lifeRatio * 150).toInt(), 147, 51, 234)
            }
            stroke.strokeWidth = (3.2f - i * 0.6f) * scale
            arcRect.set(-ringR, -ringR, ringR, ringR)
            val offset = i * 55f
            canvas.drawArc(arcRect, offset, 135f, false, stroke)
            canvas.drawArc(arcRect, offset + 180f, 135f, false, stroke)
        }
        canvas.restore()

        // Counter-rotating inner plasma wisps
        canvas.save()
        canvas.rotate(-tick * 7f)
        stroke.color = Color.argb((lifeRatio * 220).toInt(), 216, 180, 254)
        stroke.strokeWidth = 2.2f * scale
        val innerR = 20f * scale
        arcRect.set(-innerR, -innerR, innerR, innerR)
        canvas.drawArc(arcRect, 15f, 90f, false, stroke)
        canvas.drawArc(arcRect, 195f, 90f, false, stroke)

        // Orbiting gravity sparks pulled inward
        fill.color = Color.argb((lifeRatio * 240).toInt(), 243, 232, 255)
        for (s in 0 until 4) {
            val angle = (s * Math.PI / 2.0) + (tick * 0.08)
            val dist = (28f + (s % 2) * 10f) * scale
            canvas.drawCircle((cos(angle) * dist).toFloat(), (sin(angle) * dist).toFloat(), 2.2f * scale, fill)
        }
        canvas.restore()

        // Dark event horizon singularity core + bright photon rim
        fill.color = Color.parseColor("#04020A")
        canvas.drawCircle(0f, 0f, coreR, fill)
        stroke.color = Color.argb((lifeRatio * 255).toInt(), 192, 132, 252)
        stroke.strokeWidth = 2.6f * scale
        canvas.drawCircle(0f, 0f, coreR, stroke)

        canvas.restore()
    }

    fun drawBeam(canvas: Canvas, b: LaserBeam) {
        val ratio = (b.life.toFloat() / b.maxLife).coerceIn(0f, 1f)
        stroke.color = Color.argb((ratio * 150).toInt(), 56, 189, 248)
        stroke.strokeWidth = 26f * ratio
        canvas.drawLine(b.x1, b.y1, b.x2, b.y2, stroke)
        stroke.color = Color.argb((ratio * 255).toInt(), 255, 255, 255)
        stroke.strokeWidth = 9f * ratio
        canvas.drawLine(b.x1, b.y1, b.x2, b.y2, stroke)
    }

    fun drawParticle(canvas: Canvas, pt: Particle) {
        val ratio = (pt.life.toFloat() / pt.maxLife).coerceIn(0f, 1f)
        when (pt.kind) {
            ParticleKind.SMOKE -> {
                fill.shader = null
                fill.color = Color.argb((ratio * 130).toInt(), 51, 65, 85)
                canvas.drawCircle(pt.x, pt.y, pt.radius, fill)
            }
            ParticleKind.FIRE -> {
                fill.shader = RadialGradient(pt.x, pt.y, pt.radius.coerceAtLeast(1f), Color.parseColor("#FEF08A"), Color.argb(0, 220, 38, 38), Shader.TileMode.CLAMP)
                fill.alpha = (ratio * 240).toInt()
                canvas.drawCircle(pt.x, pt.y, pt.radius, fill)
                fill.shader = null; fill.alpha = 255
            }
            ParticleKind.SHOCKWAVE -> {
                stroke.color = pt.color
                stroke.alpha = (ratio * 220).toInt()
                stroke.strokeWidth = 4f * ratio
                canvas.drawCircle(pt.x, pt.y, pt.radius, stroke)
                stroke.alpha = 255
            }
            ParticleKind.FLASH -> {
                fill.shader = RadialGradient(pt.x, pt.y, pt.radius.coerceAtLeast(1f), Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                fill.alpha = (ratio * 220).toInt()
                canvas.drawCircle(pt.x, pt.y, pt.radius, fill)
                fill.shader = null; fill.alpha = 255
            }
            ParticleKind.CASING -> {
                canvas.save()
                canvas.translate(pt.x, pt.y)
                canvas.rotate(pt.rotation)
                fill.color = Color.parseColor("#F59E0B")
                canvas.drawRect(-4f, -1.6f, 4f, 1.6f, fill)
                canvas.restore()
            }
            ParticleKind.SPARK, ParticleKind.DEBRIS -> {
                fill.color = pt.color
                fill.alpha = (ratio * 255).toInt()
                canvas.drawCircle(pt.x, pt.y, pt.radius, fill)
                fill.alpha = 255
            }
            ParticleKind.FLOAT_TEXT -> {
                textPaint.alpha = (ratio * 255).toInt()
                textPaint.style = Paint.Style.STROKE; textPaint.strokeWidth = 4f; textPaint.color = Color.parseColor("#090D14")
                canvas.drawText(pt.text, pt.x, pt.y, textPaint)
                textPaint.style = Paint.Style.FILL; textPaint.color = pt.color
                canvas.drawText(pt.text, pt.x, pt.y, textPaint)
                textPaint.alpha = 255
            }
        }
    }
}
