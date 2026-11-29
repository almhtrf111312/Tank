package com.wortatank.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.wortatank.game.audio.SoundEngine
import com.wortatank.game.engine.BattleListener
import com.wortatank.game.engine.BattleSurfaceView
import com.wortatank.game.model.AiLevel
import com.wortatank.game.model.GameMode
import com.wortatank.game.model.MatchConfig
import com.wortatank.game.model.TankEntity
import com.wortatank.game.model.TerrainTheme
import com.wortatank.game.model.WeaponType
import com.wortatank.game.net.DiscoveredRoom
import com.wortatank.game.net.LanManager
import com.wortatank.game.net.LanPacket
import org.json.JSONArray
import kotlin.math.abs

/**
 * 100% Native Android Activity (ZERO HTML / ZERO WebView):
 * - Sleek Start Screen with 2-6 Tanks, AI Allies, 5 Maps, 3 AI Tiers & Permanent SharedPreferences
 * - Ultra-Clean Uncluttered Battle HUD with Cinema Auto-Fade & Free Drag-and-Drop Positioning
 * - Hold-to-Charge 60fps Power Bar inside Fire Button + 3-Weapon Quick Shortcut Strip
 * - Polished Native LAN Room Lobby (Host IPv4/Room Code/Live Players/START Seed & Guest Auto-Discover + Manual IP)
 * - Split Team Victory Dialog
 */
class MainActivity : AppCompatActivity(), BattleListener {

    private lateinit var sound: SoundEngine
    private lateinit var lan: LanManager
    private lateinit var battleView: BattleSurfaceView

    private lateinit var rootFrame: FrameLayout
    private lateinit var setupOverlay: ScrollView
    private lateinit var hudContainer: FrameLayout
    private lateinit var topHudBar: LinearLayout
    private lateinit var moveCluster: LinearLayout
    private lateinit var fireCluster: LinearLayout
    private lateinit var toastPill: TextView
    private lateinit var whoopsieBanner: TextView
    private lateinit var turnWindText: TextView
    private lateinit var weaponBtn: Button

    // Quick Weapon Shortcut Strip (3 most recently used weapons)
    private lateinit var quickWeaponStrip: LinearLayout
    private val quickWeaponButtons = mutableListOf<Button>()
    private val recentWeapons = mutableListOf(WeaponType.SHELL, WeaponType.ROCKET, WeaponType.TRIPLE)
    private var lastActiveWeapon: WeaponType = WeaponType.SHELL
    private var lastActiveAmmo: Map<WeaponType, Int> = emptyMap()

    // Hold-to-Charge Power Bar inside Fire Button
    private lateinit var fireBtnContainer: FrameLayout
    private lateinit var fireFillView: View
    private lateinit var fireLabelText: TextView
    private val chargeHandler = Handler(Looper.getMainLooper())
    private var isCharging = false
    private var chargedPower = 0.18f
    private var chargeDir = 1f

    // HUD & Match State
    private var currentConfig = MatchConfig()
    private var hudEditing = false
    private var hudBaseAlpha = 0.88f
    private val prefs by lazy { getSharedPreferences("worta_native_prefs", Context.MODE_PRIVATE) }

    // Active LAN Session State
    private var lanLobbyDialog: AlertDialog? = null
    private var isLanSession = false
    private var isLanHost = false
    private var pendingLanSeed: Long? = null
    private var lanRosterNames: List<String> = emptyList()
    private var multicastLock: WifiManager.MulticastLock? = null

    private val chargeRunnable = object : Runnable {
        override fun run() {
            if (!isCharging) return
            chargedPower += chargeDir * 0.014f
            if (chargedPower >= 1.0f) {
                chargedPower = 1.0f
                chargeDir = -1f
            } else if (chargedPower <= 0.18f) {
                chargedPower = 0.18f
                chargeDir = 1f
            }
            battleView.aimPower = chargedPower
            updateFireChargeVisual(chargedPower, active = true)
            chargeHandler.postDelayed(this, 16L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = SoundEngine()
        lan = LanManager()
        loadSavedConfig()
        loadRecentWeapons()
        hudBaseAlpha = prefs.getFloat("hud_alpha", 0.88f).coerceIn(0.52f, 1.0f)

        rootFrame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#070B14")) }
        battleView = BattleSurfaceView(this, sound, this)
        rootFrame.addView(
            battleView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        buildBattleHud()
        buildSetupScreen()
        setContentView(rootFrame)
    }

    private fun pillBg(fillHex: String, strokeHex: String = "#5538BDF8", radiusDp: Float = 16f): GradientDrawable {
        val d = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = radiusDp * d
            setStroke((1.5f * d).toInt(), Color.parseColor(strokeHex))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBattleHud() {
        val d = resources.displayMetrics.density
        hudContainer = FrameLayout(this).apply { visibility = View.GONE }

        // Slim Top HUD Bar
        topHudBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
        }

        val menuBtn = Button(this).apply {
            text = "☰ القائمة"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = pillBg("#CC0B1426")
            setOnClickListener { showInGameMenu() }
        }
        turnWindText = TextView(this).apply {
            text = "الدور: القائد  •  الرياح: هادئة"
            textSize = 12f
            setTextColor(Color.parseColor("#E0F2FE"))
            background = pillBg("#CC0B1426")
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
        }
        val muteBtn = Button(this).apply {
            text = "🔊"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = pillBg("#CC0B1426")
            setOnClickListener {
                sound.muted = !sound.muted
                text = if (sound.muted) "🔇" else "🔊"
            }
        }
        topHudBar.addView(menuBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (34 * d).toInt()))
        topHudBar.addView(
            turnWindText,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (8 * d).toInt()
                marginEnd = (8 * d).toInt()
            }
        )
        topHudBar.addView(muteBtn, LinearLayout.LayoutParams((42 * d).toInt(), (34 * d).toInt()))
        hudContainer.addView(
            topHudBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )

        // Bottom-Start Movement Cluster (Clean borderless floating buttons + drag-and-drop support)
        moveCluster = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            alpha = hudBaseAlpha
        }
        val btnLeft = Button(this).apply {
            text = "◀"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = pillBg("#B00F1E33", "#6638BDF8", 12f)
            setOnTouchListener { _, e ->
                if (!hudEditing) {
                    battleView.moveLeft = (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE)
                }
                !hudEditing
            }
        }
        val btnRight = Button(this).apply {
            text = "▶"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = pillBg("#B00F1E33", "#6638BDF8", 12f)
            setOnTouchListener { _, e ->
                if (!hudEditing) {
                    battleView.moveRight = (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE)
                }
                !hudEditing
            }
        }
        moveCluster.addView(
            btnLeft,
            LinearLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt()).apply { marginEnd = (6 * d).toInt() }
        )
        moveCluster.addView(btnRight, LinearLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt()))
        hudContainer.addView(
            moveCluster,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                setMargins((12 * d).toInt(), 0, 0, (12 * d).toInt())
            }
        )

        // Bottom-End Quick Weapon Strip + Weapon Button + Hold-to-Charge Fire Button Cluster
        fireCluster = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            alpha = hudBaseAlpha
        }

        // 1) Quick Weapon Shortcut Strip (3 compact buttons right above weaponBtn)
        quickWeaponStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        quickWeaponButtons.clear()
        for (i in 0 until 3) {
            val qBtn = Button(this).apply {
                textSize = 11.5f
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, 0)
                minWidth = 0
                minimumWidth = 0
                minHeight = 0
                minimumHeight = 0
                background = pillBg("#CC0E1C30", "#6638BDF8", 10f)
                setOnClickListener {
                    if (!hudEditing) {
                        val w = recentWeapons.getOrNull(i) ?: return@setOnClickListener
                        battleView.selectWeapon(w)
                    }
                }
            }
            quickWeaponButtons.add(qBtn)
            quickWeaponStrip.addView(
                qBtn,
                LinearLayout.LayoutParams((44 * d).toInt(), (32 * d).toInt()).apply {
                    if (i < 2) marginEnd = (4 * d).toInt()
                }
            )
        }
        refreshQuickWeaponStrip()

        // 2) Full Weapon Picker Button
        weaponBtn = Button(this).apply {
            text = "💣 قذيفة مدفعية"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = pillBg("#CC0E1C30", "#6638BDF8", 12f)
            setOnClickListener { if (!hudEditing) showWeaponPicker() }
        }

        // 3) Hold-to-Charge Power Bar inside the Fire Button
        fireBtnContainer = FrameLayout(this).apply {
            background = pillBg("#E6B91C1C", "#99FEF08A", 14f)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }
        fireFillView = View(this).apply {
            setBackgroundColor(Color.parseColor("#F59E0B"))
        }
        fireLabelText = TextView(this).apply {
            text = "🔥 إطلاق"
            textSize = 15f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setShadowLayer(3f, 0f, 1.5f, Color.parseColor("#AA000000"))
        }
        fireBtnContainer.addView(
            fireFillView,
            FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.TOP)
        )
        fireBtnContainer.addView(
            fireLabelText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        fireBtnContainer.setOnTouchListener { _, e ->
            if (hudEditing) return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startChargeLoop()
                    true
                }
                MotionEvent.ACTION_MOVE -> true
                MotionEvent.ACTION_UP -> {
                    if (isCharging) {
                        val powerToFire = chargedPower.coerceIn(0.18f, 1.0f)
                        stopChargeLoop(resetUi = true)
                        battleView.fireCurrentTank(powerToFire)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    stopChargeLoop(resetUi = true)
                    true
                }
                else -> false
            }
        }

        fireCluster.addView(
            quickWeaponStrip,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (5 * d).toInt() }
        )
        fireCluster.addView(
            weaponBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (38 * d).toInt()
            ).apply { bottomMargin = (6 * d).toInt() }
        )
        fireCluster.addView(
            fireBtnContainer,
            LinearLayout.LayoutParams((136 * d).toInt(), (50 * d).toInt())
        )
        hudContainer.addView(
            fireCluster,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                setMargins(0, 0, (12 * d).toInt(), (12 * d).toInt())
            }
        )

        makeDraggableWhenEditing(moveCluster, "move")
        makeDraggableWhenEditing(fireCluster, "fire")

        // Toast & Whoopsie Pop-in
        toastPill = TextView(this).apply {
            visibility = View.GONE
            textSize = 13f
            setTextColor(Color.parseColor("#FEF08A"))
            background = pillBg("#E60F172A", "#99FACC15", 20f)
            setPadding((14 * d).toInt(), (7 * d).toInt(), (14 * d).toInt(), (7 * d).toInt())
        }
        hudContainer.addView(
            toastPill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = (46 * d).toInt()
            }
        )

        whoopsieBanner = TextView(this).apply {
            visibility = View.GONE
            text = "😎🔥 هوبي!! ضربة ساحقة!"
            textSize = 16f
            setTextColor(Color.WHITE)
            background = pillBg("#F0EA580C", "#FFFEF08A", 16f)
            setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
        }
        hudContainer.addView(
            whoopsieBanner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                setMargins(0, 0, (16 * d).toInt(), (148 * d).toInt())
            }
        )

        rootFrame.addView(
            hudContainer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun startChargeLoop() {
        chargeHandler.removeCallbacks(chargeRunnable)
        isCharging = true
        chargedPower = 0.18f
        chargeDir = 1f
        battleView.aimPower = chargedPower
        updateFireChargeVisual(chargedPower, active = true)
        chargeHandler.postDelayed(chargeRunnable, 16L)
    }

    private fun stopChargeLoop(resetUi: Boolean) {
        isCharging = false
        chargeHandler.removeCallbacks(chargeRunnable)
        if (resetUi) {
            updateFireChargeVisual(0.18f, active = false)
        }
    }

    private fun updateFireChargeVisual(power: Float, active: Boolean) {
        val lp = fireFillView.layoutParams
        if (!active) {
            lp.width = 0
            fireFillView.layoutParams = lp
            fireLabelText.text = "🔥 إطلاق"
            return
        }
        val fraction = ((power - 0.18f) / 0.82f).coerceIn(0f, 1f)
        val totalW = fireBtnContainer.width
        val targetW = if (totalW > 0) {
            (totalW * (0.12f + fraction * 0.88f)).toInt().coerceIn(0, totalW)
        } else {
            0
        }
        lp.width = targetW
        fireFillView.layoutParams = lp

        val fillColor = when {
            fraction < 0.45f -> Color.parseColor("#F59E0B")
            fraction < 0.80f -> Color.parseColor("#EA580C")
            else -> Color.parseColor("#FACC15")
        }
        fireFillView.setBackgroundColor(fillColor)
        fireLabelText.text = "🔥 ${(power * 100f).toInt()}%"
    }

    private fun recordRecentWeapon(weapon: WeaponType) {
        recentWeapons.remove(weapon)
        recentWeapons.add(0, weapon)
        while (recentWeapons.size > 3) {
            recentWeapons.removeAt(recentWeapons.lastIndex)
        }
        prefs.edit().putString("recent_weapons", recentWeapons.joinToString(",") { it.id }).apply()
        refreshQuickWeaponStrip()
    }

    private fun loadRecentWeapons() {
        val saved = prefs.getString("recent_weapons", null) ?: return
        val parsed = saved.split(",")
            .mapNotNull { id -> WeaponType.entries.firstOrNull { it.id == id } }
            .distinct()
            .take(3)
        if (parsed.isNotEmpty()) {
            recentWeapons.clear()
            recentWeapons.addAll(parsed)
            for (fallback in listOf(WeaponType.SHELL, WeaponType.ROCKET, WeaponType.TRIPLE)) {
                if (recentWeapons.size >= 3) break
                if (!recentWeapons.contains(fallback)) recentWeapons.add(fallback)
            }
        }
    }

    private fun refreshQuickWeaponStrip() {
        if (quickWeaponButtons.size < 3) return
        for (i in 0 until 3) {
            val btn = quickWeaponButtons[i]
            val w = recentWeapons.getOrNull(i) ?: continue
            val ammo = lastActiveAmmo[w] ?: w.defaultAmmo
            val selected = (w == lastActiveWeapon)
            btn.text = if (ammo >= 900) w.icon else "${w.icon}$ammo"
            btn.background = if (selected) {
                pillBg("#E61E3A5F", "#FF38BDF8", 10f)
            } else {
                pillBg("#CC0E1C30", "#6638BDF8", 10f)
            }
            btn.alpha = if (ammo > 0) 1.0f else 0.38f
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggableWhenEditing(view: View, key: String) {
        var dX = 0f
        var dY = 0f
        val savedX = prefs.getFloat("hud_${key}_x", -1f)
        val savedY = prefs.getFloat("hud_${key}_y", -1f)
        if (savedX >= 0f && savedY >= 0f) {
            view.post {
                view.x = savedX
                view.y = savedY
            }
        }
        view.setOnTouchListener { v, e ->
            if (!hudEditing) return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dX = v.x - e.rawX
                    dY = v.y - e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    v.x = (e.rawX + dX).coerceIn(8f, (rootFrame.width - v.width - 8).toFloat().coerceAtLeast(8f))
                    v.y = (e.rawY + dY).coerceIn(48f, (rootFrame.height - v.height - 8).toFloat().coerceAtLeast(48f))
                }
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putFloat("hud_${key}_x", v.x).putFloat("hud_${key}_y", v.y).apply()
                }
            }
            true
        }
    }

    private fun buildSetupScreen() {
        val d = resources.displayMetrics.density
        setupOverlay = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#EB070B14")) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg("#F50E1A2C", "#6638BDF8", 22f)
            setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
        }

        val title = TextView(this).apply {
            text = "⚔️ Worta Tank — Native Android"
            textSize = 20f
            setTextColor(Color.parseColor("#7DD3FC"))
            gravity = Gravity.CENTER
        }
        card.addView(title)

        val nameInput = EditText(this).apply {
            hint = "اسم اللاعب"
            setText(currentConfig.playerName)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        card.addView(nameInput)

        val modeSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, GameMode.entries.map { it.labelAr })
            setSelection(currentConfig.mode.ordinal)
        }
        val themeSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, TerrainTheme.entries.map { it.nameAr })
            setSelection(currentConfig.theme.ordinal)
        }
        val countSpin = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("2 دبابات", "3 دبابات", "4 دبابات", "5 دبابات", "6 دبابات")
            )
            setSelection((currentConfig.tankCount - 2).coerceIn(0, 4))
        }
        val alliesSpin = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("0 كمبيوتر معك (الكل ضدك)", "1 كمبيوتر معك في فريقك", "2 كمبيوتر معك في فريقك")
            )
            setSelection(currentConfig.aiAllies.coerceIn(0, 2))
        }
        val aiSpin = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                AiLevel.entries.map { "صعوبة: ${it.labelAr}" }
            )
            setSelection(currentConfig.aiLevel.ordinal)
        }

        for (v in listOf(modeSpin, themeSpin, countSpin, alliesSpin, aiSpin)) {
            card.addView(
                v,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (42 * d).toInt()).apply {
                    topMargin = (6 * d).toInt()
                }
            )
        }

        val startBtn = Button(this).apply {
            text = "⚡ ابدأ المعركة الآن"
            textSize = 15f
            setTextColor(Color.parseColor("#04131C"))
            background = pillBg("#FF22C55E", "#88FFFFFF", 14f)
            setOnClickListener {
                val selectedMode = GameMode.entries[modeSpin.selectedItemPosition]
                currentConfig = MatchConfig(
                    mode = selectedMode,
                    theme = TerrainTheme.entries[themeSpin.selectedItemPosition],
                    aiLevel = AiLevel.entries[aiSpin.selectedItemPosition],
                    tankCount = countSpin.selectedItemPosition + 2,
                    aiAllies = alliesSpin.selectedItemPosition,
                    teamsMode = alliesSpin.selectedItemPosition > 0,
                    playerName = nameInput.text.toString().ifBlank { "القائد" }
                )
                saveConfig()
                if (selectedMode == GameMode.LAN) {
                    showLanDialog()
                } else {
                    isLanSession = false
                    isLanHost = false
                    pendingLanSeed = null
                    lanRosterNames = emptyList()
                    launchBattle()
                }
            }
        }
        card.addView(
            startBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (46 * d).toInt()).apply {
                topMargin = (12 * d).toInt()
            }
        )

        val wrap = FrameLayout(this)
        wrap.addView(
            card,
            FrameLayout.LayoutParams((440 * d).toInt(), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                setMargins((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
            }
        )
        setupOverlay.addView(wrap)
        rootFrame.addView(
            setupOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun launchBattle(lanSeed: Long? = null, hostRole: Boolean = false, roster: List<String> = emptyList()) {
        pendingLanSeed = lanSeed
        isLanSession = (currentConfig.mode == GameMode.LAN && lanSeed != null)
        isLanHost = hostRole
        lanRosterNames = roster
        val localIdx = if (hostRole) {
            0
        } else {
            val myName = currentConfig.playerName.ifBlank { "لاعب" }
            roster.indexOf(myName).takeIf { it >= 0 } ?: 1
        }
        releaseMulticastLock()
        lanLobbyDialog?.dismiss()
        lanLobbyDialog = null
        setupOverlay.visibility = View.GONE
        hudContainer.visibility = View.VISIBLE
        battleView.startMatch(
            currentConfig,
            seed = lanSeed ?: System.currentTimeMillis(),
            localTankIdx = if (currentConfig.mode == GameMode.LAN) localIdx else -1,
            rosterNames = roster
        )
    }

    // ==================== POLISHED NATIVE LAN ROOM LOBBY ====================

    private fun showLanDialog() {
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (14 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
            setBackgroundColor(Color.parseColor("#0B1426"))
        }

        val subtitle = TextView(this).apply {
            text = "العب مباشرة بين هاتفين على نفس شبكة Wi-Fi أو نقطة اتصال (Hotspot)."
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        container.addView(subtitle)

        val hostBtn = Button(this).apply {
            text = "📡 إنشاء غرفة (مضيف)"
            textSize = 14f
            setTextColor(Color.parseColor("#04131C"))
            background = pillBg("#FF22C55E", "#88FFFFFF", 12f)
        }
        val guestBtn = Button(this).apply {
            text = "🔍 الانضمام لغرفة (ضيف)"
            textSize = 14f
            setTextColor(Color.WHITE)
            background = pillBg("#FF0284C7", "#88BAE6FD", 12f)
        }
        val tipCard = TextView(this).apply {
            text = "💡 تلميح سريع: لأقوى اتصال بدون راوتر، فعّل Hotspot على هاتف المضيف ووصّل الهاتف الثاني به."
            textSize = 11.5f
            setTextColor(Color.parseColor("#FEF08A"))
            background = pillBg("#CC1E293B", "#66FACC15", 12f)
            setPadding((12 * d).toInt(), (9 * d).toInt(), (12 * d).toInt(), (9 * d).toInt())
        }

        container.addView(
            hostBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (44 * d).toInt()).apply {
                topMargin = (12 * d).toInt()
            }
        )
        container.addView(
            guestBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (44 * d).toInt()).apply {
                topMargin = (8 * d).toInt()
            }
        )
        container.addView(
            tipCard,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * d).toInt()
            }
        )

        val chooser = AlertDialog.Builder(this)
            .setTitle("🌐 غرف الشبكة المحلية (LAN)")
            .setView(container)
            .setNegativeButton("إلغاء", null)
            .create()

        hostBtn.setOnClickListener {
            chooser.dismiss()
            showLanHostLobby()
        }
        guestBtn.setOnClickListener {
            chooser.dismiss()
            showLanGuestLobby()
        }
        chooser.show()
    }

    private fun showLanHostLobby() {
        val d = resources.displayMetrics.density
        val roomCode = (1000..9999).random().toString()
        val roomName = "غرفة ${currentConfig.playerName}"
        val ip = lan.getLocalIpv4Address()
        val localIp = if (ip.isBlank() || ip == "127.0.0.1") {
            "غير متاح (تأكد من Wi-Fi/Hotspot)"
        } else {
            ip
        }

        // Map client IP -> display name (host always occupies index 0)
        val hostDisplayName = currentConfig.playerName.ifBlank { "القائد" }
        val connectedGuests = linkedMapOf<String, String>()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
            setBackgroundColor(Color.parseColor("#0B1426"))
        }

        // Connection Info Card (Exact Local IPv4 + 4-digit Room Code)
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg("#F00F1E33", "#8838BDF8", 14f)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        }
        val ipText = TextView(this).apply {
            text = "📍 عنوان IP المحلي: $localIp"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        }
        val codeText = TextView(this).apply {
            text = "🔑 رقم الغرفة: $roomCode   •   المنفذ: ${LanManager.TCP_PORT}"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE047"))
        }
        val metaText = TextView(this).apply {
            text = "🗺️ الخريطة: ${currentConfig.theme.nameAr}   •   السعة: ${currentConfig.tankCount} لاعبين"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        infoCard.addView(ipText)
        infoCard.addView(
            codeText,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4 * d).toInt()
            }
        )
        infoCard.addView(
            metaText,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (4 * d).toInt()
            }
        )
        root.addView(infoCard)

        // Live Connected Players Header & List
        val playersHeader = TextView(this).apply {
            text = "👥 اللاعبون المتصلون (1/${currentConfig.tankCount})"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        root.addView(
            playersHeader,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * d).toInt()
            }
        )

        val playersListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg("#CC0F172A", "#4438BDF8", 12f)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        }
        val playersScroll = ScrollView(this).apply { addView(playersListLayout) }
        root.addView(
            playersScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (112 * d).toInt()).apply {
                topMargin = (6 * d).toInt()
            }
        )

        val statusPill = TextView(this).apply {
            text = "⏳ بانتظار انضمام لاعب آخر على الشبكة…"
            textSize = 12f
            setTextColor(Color.parseColor("#93C5FD"))
            gravity = Gravity.CENTER
        }
        root.addView(
            statusPill,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8 * d).toInt()
            }
        )

        fun buildPlayersJsonArray(): JSONArray {
            val arr = JSONArray()
            arr.put(hostDisplayName)
            connectedGuests.values.forEach { arr.put(it) }
            return arr
        }

        fun renderConnectedPlayers(broadcastLobby: Boolean) {
            playersListLayout.removeAllViews()
            val total = 1 + connectedGuests.size
            playersHeader.text = "👥 اللاعبون المتصلون ($total/${currentConfig.tankCount})"

            val hostRow = TextView(this).apply {
                text = "👑 $hostDisplayName (المضيف)"
                textSize = 13f
                setTextColor(Color.parseColor("#FDE047"))
                setPadding((4 * d).toInt(), (3 * d).toInt(), (4 * d).toInt(), (3 * d).toInt())
            }
            playersListLayout.addView(hostRow)

            for ((ip, guestName) in connectedGuests) {
                val row = TextView(this).apply {
                    text = "🟢 $guestName  ($ip)"
                    textSize = 13f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setPadding((4 * d).toInt(), (3 * d).toInt(), (4 * d).toInt(), (3 * d).toInt())
                }
                playersListLayout.addView(row)
            }

            if (connectedGuests.isNotEmpty()) {
                statusPill.text = "🟢 الغرفة جاهزة! اضغط «بدء المعركة» للمزامنة والانطلاق"
                statusPill.setTextColor(Color.parseColor("#4ADE80"))
            } else {
                statusPill.text = "⏳ بانتظار انضمام لاعب آخر على الشبكة…"
                statusPill.setTextColor(Color.parseColor("#93C5FD"))
            }

            if (broadcastLobby) {
                lan.sendPacket(
                    LanPacket.lobby(
                        players = buildPlayersJsonArray(),
                        roomName = roomName,
                        code = roomCode,
                        maxPlayers = currentConfig.tankCount
                    )
                )
            }
        }
        renderConnectedPlayers(broadcastLobby = false)

        val startBattleBtn = Button(this).apply {
            text = "⚡ بدء المعركة"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#04131C"))
            background = pillBg("#FF22C55E", "#88FFFFFF", 14f)
            setOnClickListener {
                val names = listOf(hostDisplayName) + connectedGuests.values
                if (names.size != currentConfig.tankCount) {
                    onToast("⚠️ انتظر اكتمال عدد اللاعبين قبل بدء المعركة")
                    return@setOnClickListener
                }
                if (names.map { it.trim().lowercase() }.toSet().size != names.size) {
                    onToast("⚠️ يجب أن يكون اسم كل لاعب مختلفاً")
                    return@setOnClickListener
                }
                val sharedSeed = System.currentTimeMillis() xor (100_000L..999_999L).random()
                val playersArr = buildPlayersJsonArray()
                lan.sendPacket(
                    LanPacket.start(
                        seed = sharedSeed,
                        themeKey = currentConfig.theme.key,
                        tankCount = currentConfig.tankCount,
                        baseHp = currentConfig.baseHp,
                        players = playersArr,
                        teamsMode = currentConfig.teamsMode
                    )
                )
                val roster = buildList {
                    add(hostDisplayName)
                    addAll(connectedGuests.values)
                }
                onToast("🚀 تم إرسال بذرة التضاريس المشتركة وبدء المعركة!")
                launchBattle(lanSeed = sharedSeed, hostRole = true, roster = roster)
            }
        }
        root.addView(
            startBattleBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (46 * d).toInt()).apply {
                topMargin = (10 * d).toInt()
            }
        )

        lan.startHost(
            roomName = roomName,
            roomCode = roomCode,
            maxPlayers = currentConfig.tankCount,
            onClientConnected = { clientIp ->
                runOnUiThread {
                    if (!connectedGuests.containsKey(clientIp)) {
                        connectedGuests[clientIp] = "لاعب ${connectedGuests.size + 2}"
                        renderConnectedPlayers(broadcastLobby = true)
                    }
                    onToast("🟢 انضم لاعب من $clientIp")
                }
            },
            onMessage = { /* Typed packets handled via onPacket */ },
            onPacket = { packet, clientIp ->
                when (packet.type) {
                    LanPacket.TYPE_HELLO -> {
                        val name = packet.playerName.ifBlank { "لاعب" }
                        runOnUiThread {
                            connectedGuests[clientIp] = name
                            renderConnectedPlayers(broadcastLobby = true)
                        }
                    }
                    else -> handleInGameLanPacket(packet)
                }
            },
            onClientDisconnected = { clientIp ->
                runOnUiThread {
                    val removed = connectedGuests.remove(clientIp)
                    if (removed != null) {
                        renderConnectedPlayers(broadcastLobby = true)
                        onToast("🔴 غادر $removed ($clientIp)")
                    }
                }
            }
        )

        lanLobbyDialog?.dismiss()
        lanLobbyDialog = AlertDialog.Builder(this)
            .setTitle("📡 لوبي المضيف — $roomName")
            .setView(root)
            .setNegativeButton("إغلاق الغرفة") { _, _ -> lan.stop() }
            .setCancelable(false)
            .create()
        lanLobbyDialog?.show()
    }

    private fun showLanGuestLobby() {
        val d = resources.displayMetrics.density
        var isConnectedToHost = false

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
            setBackgroundColor(Color.parseColor("#0B1426"))
        }

        // Auto-discovered LAN rooms header + refresh button
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val roomsTitle = TextView(this).apply {
            text = "📡 الغرف المكتشفة تلقائياً"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val refreshBtn = Button(this).apply {
            text = "🔄 تحديث"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            background = pillBg("#CC1E293B", "#6638BDF8", 10f)
        }
        headerRow.addView(roomsTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(refreshBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (34 * d).toInt()))
        root.addView(headerRow)

        val roomsListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg("#CC0F172A", "#4438BDF8", 12f)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        }
        val roomsScroll = ScrollView(this).apply { addView(roomsListLayout) }
        root.addView(
            roomsScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (124 * d).toInt()).apply {
                topMargin = (6 * d).toInt()
            }
        )

        val guestStatus = TextView(this).apply {
            text = "🔍 جارٍ البحث عن غرف على الشبكة المحلية…"
            textSize = 12f
            setTextColor(Color.parseColor("#93C5FD"))
        }
        root.addView(
            guestStatus,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6 * d).toInt()
            }
        )

        // Manual IP Fallback Section
        val manualLabel = TextView(this).apply {
            text = "⌨️ اتصال يدوي عبر عنوان IP المضيف:"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
        }
        root.addView(
            manualLabel,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (10 * d).toInt()
            }
        )

        val manualRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val manualIpInput = EditText(this).apply {
            hint = "مثال: 192.168.43.1"
            setText(prefs.getString("last_lan_ip", "") ?: "")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setSingleLine(true)
            background = pillBg("#CC0F172A", "#6638BDF8", 10f)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        }
        val manualJoinBtn = Button(this).apply {
            text = "🔗 اتصال"
            textSize = 12.5f
            setTextColor(Color.parseColor("#04131C"))
            background = pillBg("#FF22C55E", "#88FFFFFF", 10f)
        }
        manualRow.addView(
            manualIpInput,
            LinearLayout.LayoutParams(0, (42 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() }
        )
        manualRow.addView(manualJoinBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (42 * d).toInt()))
        root.addView(
            manualRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6 * d).toInt()
            }
        )

        // Clear Hotspot Tip Banner
        val hotspotTip = TextView(this).apply {
            text = "💡 نصيحة Hotspot: إذا حجب الراوتر الاكتشاف التلقائي، فعّل نقطة الاتصال (Hotspot) من هاتف المضيف واتصل بها، ثم أدخل عنوان IP الظاهر لديه."
            textSize = 11.5f
            setTextColor(Color.parseColor("#FEF08A"))
            background = pillBg("#CC1E293B", "#66FACC15", 12f)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        }
        root.addView(
            hotspotTip,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (10 * d).toInt()
            }
        )

        fun joinHostAt(hostIp: String, port: Int, label: String) {
            if (isConnectedToHost) return
            val cleanIp = hostIp.trim()
            if (cleanIp.isBlank()) {
                onToast("⚠️ أدخل عنوان IP صحيحاً أولاً")
                return
            }
            prefs.edit().putString("last_lan_ip", cleanIp).apply()
            guestStatus.text = "⏳ جارٍ الاتصال بـ $label ($cleanIp)…"
            guestStatus.setTextColor(Color.parseColor("#FDE047"))
            lan.joinRoom(
                hostIp = cleanIp,
                port = port,
                onConnected = {
                    isConnectedToHost = true
                    lan.sendPacket(LanPacket.hello(currentConfig.playerName.ifBlank { "لاعب" }))
                    runOnUiThread {
                        guestStatus.text = "🟢 متصل بـ $label! بانتظار المضيف للضغط على «بدء المعركة»…"
                        guestStatus.setTextColor(Color.parseColor("#4ADE80"))
                        manualJoinBtn.isEnabled = false
                        refreshBtn.isEnabled = false
                        onToast("🟢 تم الانضمام إلى $label")
                    }
                },
                onMessage = { /* Typed packets handled via onPacket */ },
                onError = { err ->
                    runOnUiThread {
                        guestStatus.text = "❌ فشل الاتصال: $err"
                        guestStatus.setTextColor(Color.parseColor("#FB7185"))
                        onToast("❌ $err")
                    }
                },
                onPacket = { packet ->
                    when (packet.type) {
                        LanPacket.TYPE_LOBBY -> {
                            val playersArr = packet.players
                            val names = (0 until playersArr.length()).mapNotNull { i ->
                                playersArr.optString(i, "").takeIf { it.isNotBlank() }
                            }
                            runOnUiThread {
                                guestStatus.text = "🟢 داخل ${packet.roomName.ifBlank { label }} (${names.size}/${packet.maxPlayers}) — اللاعبون: ${names.joinToString("، ")}"
                                guestStatus.setTextColor(Color.parseColor("#4ADE80"))
                            }
                        }
                        LanPacket.TYPE_START -> {
                            val seed = packet.seed
                            val matchedTheme = TerrainTheme.entries.firstOrNull { it.key == packet.themeKey }
                                ?: currentConfig.theme
                            val playersArr = packet.players
                            val roster = (0 until playersArr.length()).mapNotNull { i ->
                                playersArr.optString(i, "").takeIf { it.isNotBlank() }
                            }
                            runOnUiThread {
                                currentConfig = currentConfig.copy(
                                    mode = GameMode.LAN,
                                    theme = matchedTheme,
                                    tankCount = packet.tankCount.coerceIn(2, 6),
                                    baseHp = packet.baseHp.coerceAtLeast(50),
                                    teamsMode = packet.teamsMode
                                )
                                onToast("⚡ المضيف بدأ المعركة — جارٍ مزامنة التضاريس!")
                                launchBattle(lanSeed = seed, hostRole = false, roster = roster)
                            }
                        }
                        else -> handleInGameLanPacket(packet)
                    }
                },
                onDisconnected = { reason ->
                    runOnUiThread {
                        isConnectedToHost = false
                        manualJoinBtn.isEnabled = true
                        refreshBtn.isEnabled = true
                        guestStatus.text = "🔴 انقطع الاتصال بالغرفة ($reason)"
                        guestStatus.setTextColor(Color.parseColor("#FB7185"))
                        onToast("🔴 انقطع الاتصال بالغرفة")
                    }
                }
            )
        }

        fun scanRooms() {
            roomsListLayout.removeAllViews()
            guestStatus.text = "🔍 جارٍ البحث عن غرف على الشبكة…"
            guestStatus.setTextColor(Color.parseColor("#93C5FD"))
            acquireMulticastLock()
            lan.discoverRooms { rooms ->
                releaseMulticastLock()
                runOnUiThread {
                    roomsListLayout.removeAllViews()
                    if (rooms.isEmpty()) {
                        val emptyView = TextView(this).apply {
                            text = "لم تظهر غرف تلقائياً بعد — اضغط «تحديث» أو اكتب IP المضيف يدوياً بالأسفل."
                            textSize = 12f
                            setTextColor(Color.parseColor("#94A3B8"))
                            setPadding((6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt())
                        }
                        roomsListLayout.addView(emptyView)
                        if (!isConnectedToHost) {
                            guestStatus.text = "ℹ️ لم يتم العثور على غرف تلقائياً — جرّب الإدخال اليدوي أو Hotspot"
                        }
                    } else {
                        if (!isConnectedToHost) {
                            guestStatus.text = "✅ تم العثور على ${rooms.size} غرفة — اضغط «انضمام» للدخول"
                            guestStatus.setTextColor(Color.parseColor("#4ADE80"))
                        }
                        for (room: DiscoveredRoom in rooms) {
                            val row = LinearLayout(this).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                background = pillBg("#E616263F", "#6638BDF8", 10f)
                                setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
                            }
                            val info = TextView(this).apply {
                                text = "${room.roomName}  •  كود ${room.code}\nIP: ${room.hostIp}  (${room.playersCount}/${room.maxPlayers})"
                                textSize = 12f
                                setTextColor(Color.WHITE)
                            }
                            val joinOneTapBtn = Button(this).apply {
                                text = "انضمام ▶"
                                textSize = 12f
                                setTextColor(Color.parseColor("#04131C"))
                                background = pillBg("#FF22C55E", "#88FFFFFF", 10f)
                                setOnClickListener { joinHostAt(room.hostIp, room.port, room.roomName) }
                            }
                            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                            row.addView(
                                joinOneTapBtn,
                                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (36 * d).toInt()).apply {
                                    marginStart = (8 * d).toInt()
                                }
                            )
                            roomsListLayout.addView(
                                row,
                                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                    bottomMargin = (6 * d).toInt()
                                }
                            )
                        }
                    }
                }
            }
        }

        refreshBtn.setOnClickListener { scanRooms() }
        manualJoinBtn.setOnClickListener {
            joinHostAt(manualIpInput.text.toString(), LanManager.TCP_PORT, "غرفة المضيف")
        }

        lanLobbyDialog?.dismiss()
        lanLobbyDialog = AlertDialog.Builder(this)
            .setTitle("🔍 الانضمام لغرفة LAN")
            .setView(root)
            .setNegativeButton("إلغاء") { _, _ ->
                releaseMulticastLock()
                if (!isLanSession) lan.stop()
            }
            .setOnDismissListener { releaseMulticastLock() }
            .create()
        lanLobbyDialog?.show()
        scanRooms()
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) return
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            multicastLock = wifi.createMulticastLock("WortaTankLanDiscovery").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            val lock = multicastLock
            if (lock != null && lock.isHeld) {
                lock.release()
            }
        } catch (_: Throwable) {
        } finally {
            multicastLock = null
        }
    }

    private fun handleInGameLanPacket(packet: LanPacket) {
        when (packet.type) {
            LanPacket.TYPE_MOVE -> {
                battleView.applyRemoteMove(
                    packet.idx,
                    packet.x,
                    packet.y,
                    packet.slope,
                    packet.aimAngle
                )
            }
            LanPacket.TYPE_FIRE -> {
                battleView.applyRemoteFire(
                    packet.idx,
                    packet.aimAngle,
                    packet.power,
                    packet.weaponId,
                    packet.targetX
                )
            }
        }
    }

    // ==================== WEAPON PICKER & IN-GAME MENU ====================

    private fun showWeaponPicker() {
        val items = WeaponType.entries.map { w ->
            val ammo = lastActiveAmmo[w] ?: w.defaultAmmo
            val ammoTag = if (ammo >= 900) "∞" else "$ammo"
            "${w.icon} ${w.nameAr} ($ammoTag)"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🔥 ترسانة الأسلحة")
            .setItems(items) { _, which ->
                val chosen = WeaponType.entries[which]
                battleView.selectWeapon(chosen)
                recordRecentWeapon(chosen)
            }
            .show()
    }

    private fun showInGameMenu() {
        val items = arrayOf(
            if (hudEditing) "💾 حفظ مواقع الأزرار" else "✋ تحريك مواقع الأزرار باليد",
            "🎚️ تعديل شفافية الأزرار",
            "⚙️ العودة لشاشة الإعدادات"
        )
        AlertDialog.Builder(this)
            .setTitle("خيارات المعركة")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        hudEditing = !hudEditing
                        if (hudEditing) stopChargeLoop(resetUi = true)
                        onToast(
                            if (hudEditing) {
                                "✋ اسحب أزرار الحركة أو الإطلاق لمكانها الجديد ثم اضغط حفظ"
                            } else {
                                "✅ تم حفظ مواقع الأزرار!"
                            }
                        )
                    }
                    1 -> showOpacityDialog()
                    2 -> {
                        stopChargeLoop(resetUi = true)
                        lan.stop()
                        releaseMulticastLock()
                        isLanSession = false
                        isLanHost = false
                        pendingLanSeed = null
                        lanRosterNames = emptyList()
                        hudContainer.visibility = View.GONE
                        setupOverlay.visibility = View.VISIBLE
                    }
                }
            }
            .show()
    }

    private fun showOpacityDialog() {
        val sb = SeekBar(this).apply {
            max = 48
            progress = ((hudBaseAlpha - 0.52f) * 100f).toInt().coerceIn(0, 48)
        }
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                hudBaseAlpha = (0.52f + p / 100f).coerceIn(0.52f, 1.0f)
                moveCluster.alpha = hudBaseAlpha
                fireCluster.alpha = hudBaseAlpha
                prefs.edit().putFloat("hud_alpha", hudBaseAlpha).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        AlertDialog.Builder(this)
            .setTitle("شفافية الأزرار البسيطة")
            .setView(sb)
            .setPositiveButton("تم", null)
            .show()
    }

    // ==================== BATTLE LISTENER CALLBACKS ====================

    override fun onHudSync(activeTank: TankEntity, wind: Float, tanks: List<TankEntity>, isActionPhase: Boolean) {
        runOnUiThread {
            val windTxt = when {
                wind > 0.02f -> "➜ ${(wind * 100).toInt()}"
                wind < -0.02f -> "⬅ ${(abs(wind) * 100).toInt()}"
                else -> "هادئة"
            }
            turnWindText.text = "دور: ${activeTank.name}  •  الدم: ${activeTank.hp}%  •  الرياح: $windTxt"
            weaponBtn.text = "${activeTank.selectedWeapon.icon} ${activeTank.selectedWeapon.nameAr}"

            lastActiveWeapon = activeTank.selectedWeapon
            lastActiveAmmo = activeTank.ammo.toMap()
            refreshQuickWeaponStrip()

            // Cinema Auto-Fade while shots are flying!
            if (!hudEditing) {
                val targetAlpha = if (isActionPhase) 0.18f else hudBaseAlpha
                moveCluster.animate().alpha(targetAlpha).setDuration(180).start()
                fireCluster.animate().alpha(targetAlpha).setDuration(180).start()
            }
            if (isActionPhase && isCharging) {
                stopChargeLoop(resetUi = true)
            }
        }
    }

    override fun onToast(message: String) {
        runOnUiThread {
            toastPill.text = message
            toastPill.visibility = View.VISIBLE
            toastPill.removeCallbacks(hideToastRunnable)
            toastPill.postDelayed(hideToastRunnable, 2600)
        }
    }

    private val hideToastRunnable = Runnable { toastPill.visibility = View.GONE }

    override fun onWhoopsie() {
        runOnUiThread {
            whoopsieBanner.visibility = View.VISIBLE
            whoopsieBanner.postDelayed({ whoopsieBanner.visibility = View.GONE }, 1450)
        }
    }

    override fun onMatchOver(winnerTeam: Int, winnerName: String, tanks: List<TankEntity>, teamsMode: Boolean) {
        runOnUiThread {
            stopChargeLoop(resetUi = true)
            val rightTeam = tanks.filter { if (teamsMode) it.team == 0 else it.idx % 2 == 0 }
            val leftTeam = tanks.filter { if (teamsMode) it.team != 0 else it.idx % 2 == 1 }
            val sb = StringBuilder()
            sb.append("🏆 الفائز: ")
                .append(if (teamsMode && winnerTeam >= 0) "الفريق ${winnerTeam + 1}" else winnerName)
                .append("\n\n")
            sb.append("▶ الفريق الأول (اليمين):\n")
            rightTeam.forEach {
                sb.append(" • ${it.name}: ${if (it.isAlive) "❤️ ${it.hp}%" else "💀 مدمّر"} (ضرر ${it.totalDamageDealt})\n")
            }
            sb.append("\n◀ الفريق الثاني (اليسار):\n")
            leftTeam.forEach {
                sb.append(" • ${it.name}: ${if (it.isAlive) "❤️ ${it.hp}%" else "💀 مدمّر"} (ضرر ${it.totalDamageDealt})\n")
            }

            AlertDialog.Builder(this)
                .setTitle("🏆 نهاية المعركة")
                .setMessage(sb.toString())
                .setPositiveButton("🔄 جولة جديدة") { _, _ ->
                    if (isLanSession && isLanHost) {
                        val newSeed = System.currentTimeMillis() xor (100_000L..999_999L).random()
                        val playersArr = JSONArray().apply { lanRosterNames.forEach { put(it) } }
                        lan.sendPacket(
                            LanPacket.start(
                                seed = newSeed,
                                themeKey = currentConfig.theme.key,
                                tankCount = currentConfig.tankCount,
                                baseHp = currentConfig.baseHp,
                                players = playersArr,
                                teamsMode = currentConfig.teamsMode
                            )
                        )
                        launchBattle(lanSeed = newSeed, hostRole = true, roster = lanRosterNames)
                    } else if (isLanSession) {
                        onToast("⏳ بانتظار المضيف لبدء جولة جديدة…")
                    } else {
                        launchBattle()
                    }
                }
                .setNegativeButton("⚙️ الإعدادات") { _, _ ->
                    lan.stop()
                    releaseMulticastLock()
                    isLanSession = false
                    isLanHost = false
                    pendingLanSeed = null
                    lanRosterNames = emptyList()
                    hudContainer.visibility = View.GONE
                    setupOverlay.visibility = View.VISIBLE
                }
                .setCancelable(false)
                .show()
        }
    }

    override fun onLanLocalMove(idx: Int, x: Float, y: Float, slope: Float, aimAngle: Float) {
        if (isLanSession && lan.isConnected) {
            lan.sendPacket(LanPacket.move(idx, x, y, slope, aimAngle))
        }
    }

    override fun onLanLocalFire(idx: Int, aimAngle: Float, power: Float, weaponId: String, targetX: Float) {
        if (isLanSession && lan.isConnected) {
            lan.sendPacket(LanPacket.fire(idx, aimAngle, power, weaponId, targetX))
        }
    }

    // ==================== PERSISTENCE & LIFECYCLE ====================

    private fun saveConfig() {
        prefs.edit()
            .putInt("mode", currentConfig.mode.ordinal)
            .putInt("theme", currentConfig.theme.ordinal)
            .putInt("aiLevel", currentConfig.aiLevel.ordinal)
            .putInt("tankCount", currentConfig.tankCount)
            .putInt("aiAllies", currentConfig.aiAllies)
            .putString("playerName", currentConfig.playerName)
            .apply()
    }

    private fun loadSavedConfig() {
        currentConfig = MatchConfig(
            mode = GameMode.entries.getOrElse(prefs.getInt("mode", 0)) { GameMode.PVAI },
            theme = TerrainTheme.entries.getOrElse(prefs.getInt("theme", 0)) { TerrainTheme.AURORA },
            aiLevel = AiLevel.entries.getOrElse(prefs.getInt("aiLevel", 1)) { AiLevel.MEDIUM },
            tankCount = prefs.getInt("tankCount", 4).coerceIn(2, 6),
            aiAllies = prefs.getInt("aiAllies", 1).coerceIn(0, 2),
            teamsMode = prefs.getInt("aiAllies", 1) > 0,
            playerName = prefs.getString("playerName", "القائد") ?: "القائد"
        )
    }

    override fun onPause() {
        super.onPause()
        stopChargeLoop(resetUi = true)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopChargeLoop(resetUi = false)
        releaseMulticastLock()
        lanLobbyDialog?.dismiss()
        lanLobbyDialog = null
        lan.shutdown()
        sound.shutdown()
    }
}
