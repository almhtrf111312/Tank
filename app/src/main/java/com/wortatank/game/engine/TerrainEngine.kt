package com.wortatank.game.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.wortatank.game.model.TerrainTheme
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Native Android Destructible Terrain Engine (Bitmap + Pixel Collision Mask).
 */
class TerrainEngine(val worldW: Int = 1600, val worldH: Int = 900) {
    val terrainBitmap: Bitmap = Bitmap.createBitmap(worldW, worldH, Bitmap.Config.ARGB_8888)
    private val tCanvas = Canvas(terrainBitmap)
    private val solidMask = ByteArray(worldW * worldH)
    var currentTheme: TerrainTheme = TerrainTheme.AURORA
        private set

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val atopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    fun generate(theme: TerrainTheme, seed: Long = System.currentTimeMillis()) {
        currentTheme = theme
        val rng = Random(seed)
        terrainBitmap.eraseColor(Color.TRANSPARENT)
        solidMask.fill(0)

        val heights = FloatArray(worldW)
        val s1 = rng.nextFloat() * 6.28f
        val s2 = rng.nextFloat() * 6.28f
        val s3 = rng.nextFloat() * 6.28f

        for (x in 0 until worldW) {
            val nx = x.toFloat() / worldW
            var h = 585f -
                sin(nx * PI.toFloat() * 2.5f + s1) * 120f -
                cos(nx * PI.toFloat() * 5.1f + s2) * 48f -
                sin(nx * PI.toFloat() * 11f + s3) * 14f
            // Dramatic central mountain ridge
            h -= exp(-((nx - 0.5f) * 4.4f).pow(2)) * 145f
            val clamped = h.coerceIn(260f, worldH - 130f)
            heights[x] = clamped
            val hy = clamped.toInt()
            for (y in hy until worldH) {
                solidMask[y * worldW + x] = 1
            }
        }

        // Base terrain silhouette
        val path = Path().apply {
            moveTo(0f, worldH.toFloat())
            for (x in 0 until worldW step 2) lineTo(x.toFloat(), heights[x])
            lineTo(worldW.toFloat(), heights[worldW - 1])
            lineTo(worldW.toFloat(), worldH.toFloat())
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 240f, 0f, worldH.toFloat(),
                intArrayOf(theme.soilTop, theme.rockDeep, Color.parseColor("#050811")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        tCanvas.drawPath(path, fillPaint)

        // Strata bands & rock speckles strictly inside terrain (SRC_ATOP)
        tCanvas.save()
        for (band in 0 until 12) {
            val by = 280f + band * 48f
            atopPaint.style = Paint.Style.FILL
            atopPaint.color = if (band % 2 == 0) Color.argb(38, 255, 255, 255) else Color.argb(60, 0, 0, 0)
            val sp = Path()
            for (x in 0..worldW step 28) {
                val y = by + sin(x * 0.013f + band) * 14f
                if (x == 0) sp.moveTo(x.toFloat(), y) else sp.lineTo(x.toFloat(), y)
            }
            for (x in worldW downTo 0 step 28) {
                val y = by + 18f + sin(x * 0.013f + band) * 14f
                sp.lineTo(x.toFloat(), y)
            }
            sp.close()
            tCanvas.drawPath(sp, atopPaint)
        }

        // Glowing mineral/circuit veins
        atopPaint.style = Paint.Style.STROKE
        atopPaint.strokeWidth = 2.4f
        atopPaint.color = Color.argb(72, Color.red(theme.crustGlow), Color.green(theme.crustGlow), Color.blue(theme.crustGlow))
        for (v in 0 until 24) {
            var vx = 40f + rng.nextFloat() * (worldW - 80f)
            var vy = heights[vx.toInt()] + 28f + rng.nextFloat() * 200f
            val vp = Path().apply { moveTo(vx, vy) }
            for (s in 0 until 4) {
                vx += (rng.nextFloat() - 0.5f) * 85f
                vy += 18f + rng.nextFloat() * 35f
                vp.lineTo(vx, vy)
            }
            tCanvas.drawPath(vp, atopPaint)
        }
        tCanvas.restore()

        // Thick beveled top surface crust
        val crustPath = Path().apply {
            moveTo(0f, heights[0])
            for (x in 0 until worldW step 2) lineTo(x.toFloat(), heights[x])
            for (x in worldW - 1 downTo 0 step 2) {
                lineTo(x.toFloat(), heights[x] + 15f + sin(x * 0.06f) * 4f)
            }
            close()
        }
        val crustPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, 240f, 0f, 760f, theme.crustMain, theme.crustGlow, Shader.TileMode.CLAMP)
        }
        tCanvas.drawPath(crustPath, crustPaint)

        // Crisp glowing rimline
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            color = theme.crustMain
        }
        val rimPath = Path().apply {
            moveTo(0f, heights[0] + 1f)
            for (x in 2 until worldW step 2) lineTo(x.toFloat(), heights[x] + 1f)
        }
        tCanvas.drawPath(rimPath, rimPaint)

        // Lowered Sky Obstacles (عقبات السماء)
        if (theme.hasPillars) {
            val pillarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.5f; color = Color.parseColor("#0F172A")
            }
            for (n in 0 until 3) {
                val px = 280 + n * 470 + rng.nextInt(80)
                val base = heights[px.coerceIn(0, worldW - 1)].toInt()
                val towerH = 135 + rng.nextInt(55)
                val top = (base - towerH).coerceIn(310, base - 90)
                pillarPaint.color = Color.parseColor("#334155")
                tCanvas.drawRect(px.toFloat(), top.toFloat(), (px + 30).toFloat(), (base + 20).toFloat(), pillarPaint)
                tCanvas.drawRect(px.toFloat(), top.toFloat(), (px + 30).toFloat(), (base + 20).toFloat(), strokeP)

                pillarPaint.color = Color.parseColor("#94A3B8")
                val deck = RectF((px - 65).toFloat(), top.toFloat(), (px + 95).toFloat(), (top + 26).toFloat())
                tCanvas.drawRoundRect(deck, 8f, 8f, pillarPaint)
                tCanvas.drawRoundRect(deck, 8f, 8f, strokeP)

                for (y in top until (base + 20).coerceAtMost(worldH)) {
                    for (x in px until (px + 30).coerceAtMost(worldW)) solidMask[y * worldW + x] = 1
                }
                for (y in top until (top + 26).coerceAtMost(worldH)) {
                    for (x in (px - 65).coerceAtLeast(0) until (px + 95).coerceAtMost(worldW)) solidMask[y * worldW + x] = 1
                }
            }
        }

        // Lava-lit Subterranean Caverns (جحور الصخر)
        if (theme.hasCaves) {
            for (n in 0 until 4) {
                val cx = (210 + n * 360 + rng.nextInt(70)).toFloat()
                val cy = maxOf(heights[cx.toInt().coerceIn(0, worldW - 1)] + 60f, 650f)
                val rx = 68f
                val ry = 44f
                tCanvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, clearPaint)
                atopPaint.style = Paint.Style.STROKE
                atopPaint.strokeWidth = 6f
                atopPaint.color = Color.argb(175, 249, 115, 22)
                tCanvas.drawOval(cx - rx - 2f, cy - ry - 2f, cx + rx + 2f, cy + ry + 2f, atopPaint)
                for (yy in (cy - ry).toInt().coerceAtLeast(0)..(cy + ry).toInt().coerceAtMost(worldH - 1)) {
                    for (xx in (cx - rx).toInt().coerceAtLeast(0)..(cx + rx).toInt().coerceAtMost(worldW - 1)) {
                        val nx = (xx - cx) / rx
                        val ny = (yy - cy) / ry
                        if (nx * nx + ny * ny <= 1f) solidMask[yy * worldW + xx] = 0
                    }
                }
            }
        }
    }

    fun isSolid(x: Float, y: Float): Boolean {
        val ix = x.toInt()
        val iy = y.toInt()
        if (ix < 0 || ix >= worldW || iy < 0) return false
        if (iy >= worldH) return true
        return solidMask[iy * worldW + ix].toInt() == 1
    }

    fun findSurfaceY(x: Float, startY: Float = 80f): Float {
        val ix = x.toInt().coerceIn(2, worldW - 3)
        val sy = startY.toInt().coerceIn(0, worldH - 1)
        for (y in sy until worldH) {
            if (solidMask[y * worldW + ix].toInt() == 1) return y.toFloat()
        }
        return (worldH - 2).toFloat()
    }

    fun computeSlope(x: Float, y: Float): Float {
        val yL = findSurfaceY(x - 16f, (y - 48f).coerceAtLeast(0f))
        val yR = findSurfaceY(x + 16f, (y - 48f).coerceAtLeast(0f))
        return atan2(yR - yL, 32f).coerceIn(-0.55f, 0.55f)
    }

    fun carveCrater(cx: Float, cy: Float, radius: Float, glowColor: Int) {
        // Scorched charred ring inside existing rock
        val scorch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            shader = RadialGradient(
                cx, cy, radius + 16f,
                intArrayOf(Color.argb(235, 10, 5, 3), Color.argb(150, 38, 16, 8), Color.TRANSPARENT),
                floatArrayOf(0.75f, 0.88f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        tCanvas.drawCircle(cx, cy, radius + 16f, scorch)

        atopPaint.style = Paint.Style.STROKE
        atopPaint.strokeWidth = 4f
        atopPaint.color = glowColor
        tCanvas.drawCircle(cx, cy, radius + 1.5f, atopPaint)

        // Carve circular crater
        tCanvas.drawCircle(cx, cy, radius, clearPaint)

        val r2 = radius * radius
        val x0 = (cx - radius).toInt().coerceAtLeast(0)
        val x1 = (cx + radius).toInt().coerceAtMost(worldW - 1)
        val y0 = (cy - radius).toInt().coerceAtLeast(0)
        val y1 = (cy + radius).toInt().coerceAtMost(worldH - 1)
        for (y in y0..y1) {
            val dy = y - cy
            for (x in x0..x1) {
                val dx = x - cx
                if (dx * dx + dy * dy <= r2) solidMask[y * worldW + x] = 0
            }
        }
    }

    fun drawSkyBackdrop(canvas: Canvas, vw: Float, vh: Float, camX: Float, tick: Int) {
        val th = currentTheme
        val skyPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, vh,
                intArrayOf(th.skyTop, th.skyMid, th.skyBot),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, vw, vh, skyPaint)

        // Aurora ribbons or Sun/Cyber Skyline
        val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (th == TerrainTheme.AURORA) {
            for (band in 0 until 2) {
                fxPaint.color = if (band == 0) Color.argb(46, 52, 211, 153) else Color.argb(40, 56, 189, 248)
                val p = Path().apply {
                    moveTo(0f, vh * 0.45f)
                    for (x in 0..vw.toInt() step 28) {
                        val y = vh * (0.2f + band * 0.07f) + sin(x * 0.008f + tick * 0.018f + band * 2f) * vh * 0.05f
                        lineTo(x.toFloat(), y)
                    }
                    lineTo(vw, vh * 0.48f)
                    close()
                }
                canvas.drawPath(p, fxPaint)
            }
        } else if (th == TerrainTheme.CANYON || th == TerrainTheme.CAVES) {
            val sx = vw * 0.75f
            val sy = vh * 0.28f
            val sr = minOf(vw, vh) * 0.1f
            fxPaint.shader = RadialGradient(sx, sy, sr * 3f, Color.argb(140, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(sx, sy, sr * 3f, fxPaint)
            fxPaint.shader = null
            fxPaint.color = Color.parseColor("#FDE68A")
            canvas.drawCircle(sx, sy, sr, fxPaint)
        } else if (th == TerrainTheme.CYBER) {
            fxPaint.color = Color.argb(180, 15, 8, 36)
            val cols = 14
            val bw = vw / cols
            for (i in 0 until cols) {
                val bh = 70f + ((i * 53) % 130)
                canvas.drawRect(i * bw, vh * 0.72f - bh, i * bw + bw * 0.8f, vh, fxPaint)
            }
        }

        // 3 Parallax distant mountain silhouettes
        val mtColors = when (th) {
            TerrainTheme.CANYON, TerrainTheme.CAVES -> intArrayOf(Color.parseColor("#43172C"), Color.parseColor("#6C2420"), Color.parseColor("#92361A"))
            TerrainTheme.CYBER -> intArrayOf(Color.parseColor("#170833"), Color.parseColor("#270C4D"), Color.parseColor("#3A1269"))
            else -> intArrayOf(Color.parseColor("#0B2239"), Color.parseColor("#12344F"), Color.parseColor("#1C4A66"))
        }
        val mtPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        mtColors.forEachIndexed { layer, col ->
            mtPaint.color = col
            val base = vh * (0.58f + layer * 0.12f)
            val mp = Path().apply {
                moveTo(0f, vh)
                for (x in 0..vw.toInt() step 24) {
                    val w = x + camX * (0.04f + layer * 0.05f)
                    val ridge = sin(w * 0.008f + layer * 2.5f) * (36f - layer * 6f) + cos(w * 0.019f) * 14f
                    lineTo(x.toFloat(), base - ridge)
                }
                lineTo(vw, vh)
                close()
            }
            canvas.drawPath(mp, mtPaint)
        }
    }
}
