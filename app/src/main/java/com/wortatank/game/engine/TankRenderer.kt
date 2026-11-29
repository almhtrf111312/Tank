package com.wortatank.game.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.wortatank.game.model.EmoteType
import com.wortatank.game.model.TankEmblem
import com.wortatank.game.model.TankEntity
import com.wortatank.game.model.TankShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Native Android Canvas 2D Procedural Tank & Comic Emote Renderer (ZERO PNGs!).
 * Draws all 6 unique tank shapes/colors, 6 animated poses, hex shield, matching name colors,
 * low-HP smoke/sparks, and 3 hand-drawn comic vector emotes.
 */
class TankRenderer {
    private val inkColor = Color.parseColor("#0D1117")
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f
        isFakeBoldText = true
    }

    private fun drawPoly(canvas: Canvas, pts: FloatArray, fill: Int?, stroke: Int = inkColor, lw: Float = 2.6f) {
        val p = Path().apply {
            moveTo(pts[0], pts[1])
            var i = 2
            while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
            close()
        }
        if (fill != null) {
            fillPaint.shader = null
            fillPaint.color = fill
            canvas.drawPath(p, fillPaint)
        }
        if (lw > 0f) {
            strokePaint.color = stroke
            strokePaint.strokeWidth = lw
            canvas.drawPath(p, strokePaint)
        }
    }

    fun drawTank(canvas: Canvas, t: TankEntity, isActive: Boolean, tick: Int) {
        val st = t.style
        val destroyed = !t.isAlive
        val moving = !destroyed && abs(t.vx) > 0.2f
        val face = if (cos(t.aimAngle) >= 0f) 1f else -1f
        val localAim = if (face > 0f) (t.aimAngle - t.slope) else (PI.toFloat() - t.aimAngle + t.slope)
        val scale = 0.56f
        val rec = (t.recoil * 1.1f).coerceAtMost(12f)
        val flashAmt = if (rec > 4.5f) ((rec - 4.5f) / 5.5f).coerceIn(0f, 1f) else 0f

        canvas.save()
        canvas.translate(t.x, t.y + 4f)
        canvas.rotate(Math.toDegrees(t.slope.toDouble()).toFloat())
        canvas.scale(scale * face, scale)

        // Ground shadow
        fillPaint.shader = null
        fillPaint.color = Color.argb(90, 0, 0, 0)
        canvas.drawOval(if (destroyed) -66f else -56f, -5f, if (destroyed) 66f else 56f, 7f, fillPaint)

        if (destroyed) {
            // Burning flipped wreckage buried in rocky rubble
            for (i in 0 until 5) {
                val p = ((tick * 0.02f + i * 0.2f) % 1f)
                fillPaint.color = Color.argb((sin(p * PI).toFloat() * 150).toInt(), 51, 65, 85)
                canvas.drawCircle(10f + p * 12f, -42f - p * 52f, 9f + p * 14f, fillPaint)
            }
            for (f in 0 until 4) {
                val flick = sin(tick * 0.28f + f * 1.6f) * 5f
                val fx = 2f + f * 7f
                val fh = 22f + (f % 2) * 10f + flick
                drawPoly(canvas, floatArrayOf(fx - 6f, -32f, fx, -32f - fh, fx + 6f, -32f), if (f % 2 == 0) Color.parseColor("#F97316") else Color.parseColor("#FACC15"), inkColor, 0f)
            }
            canvas.save()
            canvas.clipRect(-140f, -160f, 140f, 0f)
            canvas.translate(4f, -64f)
            canvas.rotate(180f + 21f)
            drawBarrel(canvas, t, -0.22f, 6f, 0f)
            drawTurret(canvas, t, true, tick)
            drawHull(canvas, t, true)
            drawTreads(canvas, t, 0.4f)
            canvas.restore()
            drawPoly(canvas, floatArrayOf(-60f, 0f, -46f, -14f, -28f, 0f), Color.parseColor("#6B5746"), inkColor, 2.2f)
            drawPoly(canvas, floatArrayOf(-34f, 0f, -16f, -17f, 2f, 0f), Color.parseColor("#574638"), inkColor, 2.2f)
            drawPoly(canvas, floatArrayOf(8f, 0f, 28f, -18f, 48f, 0f), Color.parseColor("#6B5746"), inkColor, 2.2f)
            drawPoly(canvas, floatArrayOf(42f, 0f, 56f, -11f, 68f, 0f), Color.parseColor("#574638"), inkColor, 2.2f)
        } else {
            // Low-HP Battle Damage Smoke & Sparks (< 38% HP)
            if (t.hp < t.maxHp * 0.38f) {
                for (i in 0 until 4) {
                    val p = ((tick * 0.025f + i * 0.25f) % 1f)
                    fillPaint.color = Color.argb((sin(p * PI).toFloat() * 140).toInt(), 30, 41, 59)
                    canvas.drawCircle(-14f + sin(p * 5f + i) * 8f, -72f - p * 46f, 6f + p * 12f, fillPaint)
                }
            }
            val bob = if (moving) sin(tick * 0.38f) * 1.4f else sin(tick * 0.08f) * 0.3f
            drawTreads(canvas, t, t.wheelPhase)
            canvas.save()
            canvas.translate(0f, bob)
            canvas.rotate(-rec * 0.45f)
            drawBarrel(canvas, t, localAim, rec, flashAmt)
            drawTurret(canvas, t, false, tick)
            drawHull(canvas, t, false)
            canvas.restore()

            // Post-shot smoking barrel
            if (t.smokeTimer > 0) {
                val smAmt = (t.smokeTimer / 75f).coerceAtMost(1f)
                val mx = 16f + cos(localAim) * (54f - rec)
                val my = -63f + sin(localAim) * (54f - rec)
                for (i in 0 until 4) {
                    val p = ((tick * 0.028f + i * 0.25f) % 1f)
                    fillPaint.color = Color.argb((sin(p * PI).toFloat() * 130 * smAmt).toInt(), 71, 85, 105)
                    canvas.drawCircle(mx + p * 8f, my - 4f - p * 38f, 5f + p * 10f, fillPaint)
                }
            }

            // Hexagonal Energy Shield Dome
            if (t.shieldTurns > 0) {
                drawShieldDome(canvas, st.glowColor, tick)
            }
        }
        canvas.restore()

        // Floating Tank Name strictly matched to tank color!
        if (!destroyed) {
            textPaint.style = Paint.Style.STROKE
            textPaint.strokeWidth = 3.5f
            textPaint.color = Color.parseColor("#070B14")
            canvas.drawText(t.name, t.x, t.y - 54f, textPaint)
            textPaint.style = Paint.Style.FILL
            textPaint.color = st.nameColor
            canvas.drawText(t.name, t.x, t.y - 54f, textPaint)

            // Active turn indicator chevron
            if (isActive) {
                val ay = t.y - 40f + sin(tick * 0.1f) * 2.5f
                drawPoly(canvas, floatArrayOf(t.x - 5.5f, ay - 6f, t.x + 5.5f, ay - 6f, t.x, ay + 1.5f), st.nameColor, inkColor, 1.5f)
            }

            // Hand-drawn Comic Vector Emote above tank!
            if (t.emoteTimer > 0 && t.emoteType != EmoteType.NONE) {
                drawComicEmote(canvas, t.x, t.y - 88f, t.emoteType, t.emoteTimer, tick)
            }
        }
    }

    private fun drawTreads(canvas: Canvas, t: TankEntity, phase: Float) {
        val rect = RectF(-52f, -31f, 52f, -1f)
        fillPaint.shader = LinearGradient(0f, -31f, 0f, -1f, Color.parseColor("#475569"), Color.parseColor("#0F172A"), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, 14f, 14f, fillPaint)
        fillPaint.shader = null
        strokePaint.color = inkColor; strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(rect, 14f, 14f, strokePaint)

        val inner = RectF(-45f, -26.5f, 45f, -5.5f)
        fillPaint.color = Color.parseColor("#090D14")
        canvas.drawRoundRect(inner, 10.5f, 10.5f, fillPaint)

        val wheels = if (t.style.shape == TankShape.SIEGE) floatArrayOf(-34f, -17f, 0f, 17f, 34f) else floatArrayOf(-32f, -10.5f, 11f, 32.5f)
        val wr = if (t.style.shape == TankShape.SIEGE) 8.6f else 10f
        for (wx in wheels) {
            canvas.save()
            canvas.translate(wx, -16f)
            canvas.rotate(Math.toDegrees((phase * 1.45f).toDouble()).toFloat())
            fillPaint.color = Color.parseColor("#334155")
            canvas.drawCircle(0f, 0f, wr, fillPaint)
            strokePaint.color = inkColor; strokePaint.strokeWidth = 2f
            canvas.drawCircle(0f, 0f, wr, strokePaint)
            fillPaint.color = Color.parseColor("#1E293B")
            canvas.drawCircle(0f, 0f, wr * 0.58f, fillPaint)
            fillPaint.color = Color.parseColor("#CBD5E1")
            for (b in 0 until 4) {
                val a = (b * PI / 2.0).toFloat()
                canvas.drawCircle(cos(a) * wr * 0.35f, sin(a) * wr * 0.35f, 1.3f, fillPaint)
            }
            canvas.restore()
        }
    }

    private fun drawHull(canvas: Canvas, t: TankEntity, cracked: Boolean) {
        val st = t.style
        val hullCol = if (t.hurtTimer > 0 && !cracked) Color.parseColor("#FED7AA") else st.baseColor
        if (st.shape == TankShape.BRUISER) {
            drawPoly(canvas, floatArrayOf(42f, -40f, 58f, -36f, 65f, -21f, 54f, -18f, 40f, -24f), Color.parseColor("#94A3B8"))
        } else {
            drawPoly(canvas, floatArrayOf(30f, -42f, 50f, -39f, 60f, -29f, 57f, -23f, 35f, -24f), Color.parseColor("#64748B"))
        }
        val topY = if (st.shape == TankShape.SIEGE) -47f else -45f
        drawPoly(canvas, floatArrayOf(-58f, -24f, -55f, -34f, -40f, topY, 24f, topY, 44f, -40f, 54f, -30f, 50f, -23f, 36f, -24f, 25f, -31f, -36f, -31f, -46f, -23f), hullCol, inkColor, 2.8f)
        drawPoly(canvas, floatArrayOf(-34f, -37.5f, 22f, -37.5f, 28f, -31.5f, -38f, -31.5f), st.darkColor, inkColor, 2f)
        if (!cracked) {
            for (i in 0 until 4) {
                val vx = -26f + i * 9f
                drawPoly(canvas, floatArrayOf(vx, -36f, vx + 4.5f, -36f, vx + 2.2f, -32.2f, vx - 2.2f, -32.2f), st.glowColor, inkColor, 0f)
            }
        }
    }

    private fun drawBarrel(canvas: Canvas, t: TankEntity, angle: Float, rec: Float, flashAmt: Float) {
        val st = t.style
        canvas.save()
        canvas.translate(16f, -63f)
        canvas.rotate(Math.toDegrees(angle.toDouble()).toFloat())
        canvas.translate(-rec, 0f)
        val bLen = if (st.shape == TankShape.INTERCEPTOR) 42f else 38f
        drawPoly(canvas, floatArrayOf(-4f, -9.5f, 12f, -8.5f, 12f, 8.5f, -4f, 9.5f), Color.parseColor("#475569"))
        drawPoly(canvas, floatArrayOf(10f, -6.5f, bLen, -5.8f, bLen, 5.8f, 10f, 6.5f), Color.parseColor("#94A3B8"))
        drawPoly(canvas, floatArrayOf(bLen - 2f, -8.5f, bLen + 15f, -8.5f, bLen + 18f, -6.5f, bLen + 18f, 6.5f, bLen + 15f, 8.5f, bLen - 2f, 8.5f), st.baseColor)
        if (flashAmt > 0.05f) {
            canvas.save()
            canvas.translate(bLen + 19f, 0f)
            canvas.scale(0.8f + flashAmt * 0.45f, 0.8f + flashAmt * 0.45f)
            drawPoly(canvas, floatArrayOf(0f, -8f, 14f, -26f, 16f, -12f, 35f, -21f, 26f, -6f, 48f, 0f, 26f, 6f, 35f, 21f, 16f, 12f, 14f, 26f, 0f, 8f), Color.parseColor("#F97316"), Color.parseColor("#FACC15"), 1.5f)
            drawPoly(canvas, floatArrayOf(0f, -4f, 10f, -12f, 26f, 0f, 10f, 12f, 0f, 4f), Color.parseColor("#FEF9C3"), inkColor, 0f)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun drawTurret(canvas: Canvas, t: TankEntity, cracked: Boolean, tick: Int) {
        val st = t.style
        // Whip antenna
        strokePaint.color = inkColor; strokePaint.strokeWidth = 4f
        canvas.drawLine(-35f, -70f, -44f, -99f, strokePaint)
        fillPaint.color = if (cracked) Color.GRAY else st.glowColor
        canvas.drawCircle(-44.5f, -101f, 4.5f, fillPaint)

        val tCol = if (t.hurtTimer > 0 && !cracked) Color.parseColor("#FED7AA") else st.baseColor
        when (st.shape) {
            TankShape.INTERCEPTOR -> drawPoly(canvas, floatArrayOf(-33f, -52f, -30f, -65f, -14f, -76f, 14f, -75f, 27f, -64f, 24f, -53f, 12f, -49f, -24f, -49f), tCol, inkColor, 2.8f)
            TankShape.SIEGE -> drawPoly(canvas, floatArrayOf(-35f, -51f, -35f, -73f, -24f, -81f, 16f, -81f, 26f, -72f, 25f, -52f, 14f, -49f, -26f, -49f), tCol, inkColor, 2.8f)
            TankShape.ROYAL -> {
                drawPoly(canvas, floatArrayOf(-32f, -52f, -34f, -67f, -18f, -80f, 12f, -80f, 25f, -69f, 24f, -55f, 12f, -49f, -24f, -49f), tCol, inkColor, 2.8f)
                drawPoly(canvas, floatArrayOf(-15f, -79f, -11f, -90f, -3f, -85f, 2f, -92f, 8f, -85f, 15f, -89f, 17f, -79f), Color.parseColor("#FDE047"), inkColor, 2.2f)
            }
            TankShape.STEALTH -> drawPoly(canvas, floatArrayOf(-36f, -52f, -28f, -68f, -8f, -79f, 22f, -73f, 28f, -61f, 20f, -50f, -26f, -49f), tCol, inkColor, 2.8f)
            TankShape.BRUISER -> drawPoly(canvas, floatArrayOf(-34f, -51f, -36f, -68f, -22f, -79f, 14f, -79f, 25f, -66f, 23f, -53f, 12f, -49f, -24f, -49f), tCol, inkColor, 2.8f)
            TankShape.VANGUARD -> {
                drawPoly(canvas, floatArrayOf(-32f, -52f, -34f, -67f, -20f, -78f, 11f, -78f, 24f, -69f, 24f, -55f, 12f, -49f, -24f, -49f), tCol, inkColor, 2.8f)
                drawPoly(canvas, floatArrayOf(-18f, -77f, -11f, -87f, 15f, -88f, 18f, -81f, 12f, -77f), st.baseColor, inkColor, 2.4f)
            }
        }
        drawPoly(canvas, floatArrayOf(10f, -64.5f, 19.5f, -64.2f, 19.5f, -59.5f, 10f, -59.8f), if (cracked) Color.DKGRAY else st.glowColor, inkColor, 1.4f)
        // Side Emblem
        when (st.emblem) {
            TankEmblem.STAR -> {
                val star = FloatArray(20)
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 10.5f else 4.4f
                    val a = (-PI / 2.0 + i * PI / 5.0).toFloat()
                    star[i * 2] = -13f + cos(a) * r
                    star[i * 2 + 1] = -62.5f + sin(a) * r
                }
                drawPoly(canvas, star, Color.WHITE, inkColor, 1.8f)
            }
            TankEmblem.DIAMOND -> drawPoly(canvas, floatArrayOf(-13f, -73f, -4f, -62.5f, -13f, -52f, -22f, -62.5f), Color.WHITE, inkColor, 1.8f)
            TankEmblem.BOLT -> drawPoly(canvas, floatArrayOf(-11f, -72f, -19f, -61f, -13f, -61f, -15f, -52f, -6f, -63f, -12f, -63f), Color.parseColor("#FEF08A"), inkColor, 1.8f)
            TankEmblem.BARS -> {
                drawPoly(canvas, floatArrayOf(-21f, -68f, -5f, -68f, -7f, -63f, -21f, -63f), Color.WHITE, inkColor, 1.6f)
                drawPoly(canvas, floatArrayOf(-21f, -60f, -7f, -60f, -5f, -55f, -21f, -55f), Color.WHITE, inkColor, 1.6f)
            }
            TankEmblem.CHEVRON -> {
                for (ox in floatArrayOf(-19f, -10.5f)) {
                    drawPoly(canvas, floatArrayOf(ox - 4f, -71f, ox, -71f, ox + 6.5f, -62.5f, ox, -54f, ox - 4f, -54f, ox + 2f, -62.5f), Color.WHITE, inkColor, 1.8f)
                }
            }
        }
    }

    private fun drawShieldDome(canvas: Canvas, glowColor: Int, tick: Int) {
        val r = Color.red(glowColor); val g = Color.green(glowColor); val b = Color.blue(glowColor)
        val rect = RectF(-90f, -105f, 96f, 102f)
        fillPaint.shader = RadialGradient(3f, -38f, 102f, Color.argb(18, r, g, b), Color.argb(125, r, g, b), Shader.TileMode.CLAMP)
        canvas.drawArc(rect, 180f, 180f, true, fillPaint)
        fillPaint.shader = null
        strokePaint.color = Color.argb(215, 255, 255, 255); strokePaint.strokeWidth = 2.6f
        canvas.drawArc(rect, 180f, 180f, true, strokePaint)
    }

    private fun drawComicEmote(canvas: Canvas, x: Float, y: Float, type: EmoteType, timer: Int, tick: Int) {
        val bounce = sin(tick * 0.45f) * 2.2f
        val alpha = ((timer.coerceAtMost(18) / 18f) * 255f).toInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(x, y + bounce)
        fillPaint.alpha = alpha; strokePaint.alpha = alpha

        // White comic speech bubble
        fillPaint.color = Color.WHITE
        canvas.drawCircle(0f, 0f, 23f, fillPaint)
        strokePaint.color = inkColor; strokePaint.strokeWidth = 2.5f
        canvas.drawCircle(0f, 0f, 23f, strokePaint)
        drawPoly(canvas, floatArrayOf(-5f, 20f, 0f, 29f, 5f, 20f), Color.WHITE, inkColor, 2f)

        when (type) {
            EmoteType.EVIL_LAUGH -> {
                fillPaint.color = Color.parseColor("#DC2626")
                canvas.drawCircle(0f, 0f, 18f, fillPaint)
                strokePaint.color = inkColor; strokePaint.strokeWidth = 2.4f
                canvas.drawLine(-11f, -8f, -3f, -3.5f, strokePaint)
                canvas.drawLine(11f, -8f, 3f, -3.5f, strokePaint)
                drawPoly(canvas, floatArrayOf(-10f, -4.5f, -4f, -2f, -9f, -0.5f), Color.parseColor("#FEF08A"), inkColor, 1.2f)
                drawPoly(canvas, floatArrayOf(10f, -4.5f, 4f, -2f, 9f, -0.5f), Color.parseColor("#FEF08A"), inkColor, 1.2f)
                // Jagged evil teeth grin
                drawPoly(canvas, floatArrayOf(-12f, 4f, 12f, 4f, 8f, 13f, -8f, 13f), Color.parseColor("#180406"), inkColor, 1.6f)
                drawPoly(canvas, floatArrayOf(-10f, 4.5f, -7f, 10f, -4f, 5f, -1f, 10.5f, 2f, 5f, 5f, 10.5f, 8f, 5f, 10f, 4.5f), Color.WHITE, inkColor, 0f)
            }
            EmoteType.MOCK_LAUGH -> {
                fillPaint.color = Color.parseColor("#FACC15")
                canvas.drawCircle(0f, 0f, 18f, fillPaint)
                strokePaint.color = inkColor; strokePaint.strokeWidth = 2.5f
                canvas.drawLine(-10f, -3f, -7f, -7f, strokePaint); canvas.drawLine(-7f, -7f, -4f, -3f, strokePaint)
                canvas.drawLine(4f, -3f, 7f, -7f, strokePaint); canvas.drawLine(7f, -7f, 10f, -3f, strokePaint)
                // Flying blue tears
                val tear = abs(sin(tick * 0.35f)) * 3.5f
                fillPaint.color = Color.parseColor("#38BDF8")
                canvas.drawOval(-18f - tear, -3f, -11f - tear, 1f, fillPaint)
                canvas.drawOval(11f + tear, -3f, 18f + tear, 1f, fillPaint)
                drawPoly(canvas, floatArrayOf(-10f, 3f, 10f, 3f, 7f, 13f, -7f, 13f), Color.parseColor("#7F1D1D"), inkColor, 1.6f)
                fillPaint.color = Color.WHITE; canvas.drawRect(-8f, 3.5f, 8f, 6.5f, fillPaint)
            }
            EmoteType.SWEAT_PANIC -> {
                fillPaint.color = Color.parseColor("#93C5FD")
                canvas.drawCircle(0f, 0f, 18f, fillPaint)
                fillPaint.color = Color.WHITE
                canvas.drawCircle(-6f, -3f, 4.2f, fillPaint); canvas.drawCircle(6f, -3f, 4.2f, fillPaint)
                fillPaint.color = inkColor
                canvas.drawCircle(-6f, -3f, 1.6f, fillPaint); canvas.drawCircle(6f, -3f, 1.6f, fillPaint)
                // Sliding blue sweat drop
                fillPaint.color = Color.parseColor("#38BDF8")
                canvas.drawCircle(12f, -8f + (tick % 12) * 0.5f, 3.2f, fillPaint)
                strokePaint.color = inkColor; strokePaint.strokeWidth = 2.2f
                canvas.drawLine(-7f, 8f, 7f, 8f, strokePaint)
            }
            EmoteType.NONE -> {}
        }
        fillPaint.alpha = 255; strokePaint.alpha = 255
        canvas.restore()
    }
}
