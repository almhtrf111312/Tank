package com.wortatank.game.model

import android.graphics.Color

enum class GameMode(val labelAr: String) {
    PVAI("ضد الكمبيوتر"),
    PVP("على جهاز واحد"),
    LAN("غرف الشبكة (LAN)")
}

enum class AiLevel(val labelAr: String) {
    EASY("عادي"),
    MEDIUM("متوسط"),
    HARD("صعب")
}

enum class TankShape {
    VANGUARD, INTERCEPTOR, SIEGE, ROYAL, STEALTH, BRUISER
}

enum class TankEmblem {
    CHEVRON, STAR, BARS, DIAMOND, BOLT
}

enum class EmoteType {
    NONE, EVIL_LAUGH, MOCK_LAUGH, SWEAT_PANIC
}

data class TankStyle(
    val id: String,
    val labelAr: String,
    val nameColor: Int,
    val baseColor: Int,
    val lightColor: Int,
    val darkColor: Int,
    val deepColor: Int,
    val glowColor: Int,
    val shape: TankShape,
    val emblem: TankEmblem
)

object TankStyles {
    val ALL: List<TankStyle> = listOf(
        TankStyle(
            "red", "الحمراء", Color.parseColor("#FF5C6C"),
            Color.parseColor("#C91422"), Color.parseColor("#FF4252"),
            Color.parseColor("#5E0812"), Color.parseColor("#35040A"),
            Color.parseColor("#FF5238"), TankShape.VANGUARD, TankEmblem.CHEVRON
        ),
        TankStyle(
            "blue", "الزرقاء", Color.parseColor("#38BDF8"),
            Color.parseColor("#1652C7"), Color.parseColor("#4895FF"),
            Color.parseColor("#0B2566"), Color.parseColor("#06133A"),
            Color.parseColor("#38D9FF"), TankShape.INTERCEPTOR, TankEmblem.STAR
        ),
        TankStyle(
            "green", "الخضراء", Color.parseColor("#4ADE80"),
            Color.parseColor("#168A3E"), Color.parseColor("#3EE076"),
            Color.parseColor("#0A421E"), Color.parseColor("#052410"),
            Color.parseColor("#4ADE80"), TankShape.SIEGE, TankEmblem.BARS
        ),
        TankStyle(
            "gold", "الذهبية", Color.parseColor("#FACC15"),
            Color.parseColor("#C78814"), Color.parseColor("#FFCF48"),
            Color.parseColor("#633F06"), Color.parseColor("#382202"),
            Color.parseColor("#FDE047"), TankShape.ROYAL, TankEmblem.STAR
        ),
        TankStyle(
            "purple", "البنفسجية", Color.parseColor("#C084FC"),
            Color.parseColor("#7C2AE8"), Color.parseColor("#B77CFF"),
            Color.parseColor("#3C1078"), Color.parseColor("#200745"),
            Color.parseColor("#D8B4FE"), TankShape.STEALTH, TankEmblem.DIAMOND
        ),
        TankStyle(
            "orange", "البرتقالية", Color.parseColor("#FB923C"),
            Color.parseColor("#D95314"), Color.parseColor("#FF8A47"),
            Color.parseColor("#6B2406"), Color.parseColor("#3B1202"),
            Color.parseColor("#FB923C"), TankShape.BRUISER, TankEmblem.BOLT
        )
    )
}

enum class TerrainTheme(
    val key: String,
    val nameAr: String,
    val skyTop: Int,
    val skyMid: Int,
    val skyBot: Int,
    val soilTop: Int,
    val rockDeep: Int,
    val crustMain: Int,
    val crustGlow: Int,
    val hasPillars: Boolean = false,
    val hasCaves: Boolean = false
) {
    AURORA(
        "aurora", "قمم الشفق",
        Color.parseColor("#03081A"), Color.parseColor("#0C1D3D"), Color.parseColor("#134E5E"),
        Color.parseColor("#334155"), Color.parseColor("#090F1C"),
        Color.parseColor("#E2F1FF"), Color.parseColor("#38BDF8")
    ),
    CANYON(
        "canyon", "وادي الغروب",
        Color.parseColor("#1B1138"), Color.parseColor("#6B1D45"), Color.parseColor("#C2410C"),
        Color.parseColor("#9A3412"), Color.parseColor("#2B0D06"),
        Color.parseColor("#FDBA74"), Color.parseColor("#FDE047")
    ),
    CYBER(
        "cyber", "ساحة النيون",
        Color.parseColor("#070317"), Color.parseColor("#1A093B"), Color.parseColor("#701A75"),
        Color.parseColor("#24144F"), Color.parseColor("#070314"),
        Color.parseColor("#E879F9"), Color.parseColor("#38BDF8")
    ),
    SKY(
        "sky", "عقبات السماء",
        Color.parseColor("#081B38"), Color.parseColor("#144272"), Color.parseColor("#2C74B3"),
        Color.parseColor("#475569"), Color.parseColor("#111827"),
        Color.parseColor("#F1F5F9"), Color.parseColor("#BAE6FD"),
        hasPillars = true
    ),
    CAVES(
        "caves", "جحور الصخر",
        Color.parseColor("#12080A"), Color.parseColor("#2E1012"), Color.parseColor("#9A3412"),
        Color.parseColor("#572419"), Color.parseColor("#1A0806"),
        Color.parseColor("#F59E0B"), Color.parseColor("#FDE047"),
        hasCaves = true
    )
}

enum class WeaponType(
    val id: String,
    val nameAr: String,
    val icon: String,
    val defaultAmmo: Int,
    val damage: Int,
    val blastRadius: Float,
    val accentColor: Int
) {
    SHELL("shell", "قذيفة مدفعية", "💣", 999, 35, 54f, Color.parseColor("#FBBF24")),
    ROCKET("rocket", "وابل صواريخ", "🚀", 2, 16, 40f, Color.parseColor("#F97316")),
    METEOR("meteor", "ضربة النيزك", "☄️", 1, 45, 92f, Color.parseColor("#EF4444")),
    MIRV("mirv", "قذيفة انشطارية", "🎆", 3, 15, 42f, Color.parseColor("#F43F5E")),
    DRILL("drill", "خارقة الأرض", "🔩", 2, 34, 62f, Color.parseColor("#FB923C")),
    LASER("laser", "نبضة ليزر", "⚡", 1, 34, 24f, Color.parseColor("#38BDF8")),
    TRIPLE("triple", "رشقة ثلاثية", "✦", 3, 14, 34f, Color.parseColor("#FFD491")),
    BLACKHOLE("blackhole", "ثقب أسود", "🌀", 1, 28, 86f, Color.parseColor("#A855F7")),
    PLASMA("plasma", "كرة بلازما", "🔮", 2, 26, 48f, Color.parseColor("#06B6D4")),
    VOLCANO("volcano", "ثوران بركاني", "🌋", 2, 18, 44f, Color.parseColor("#DC2626")),
    STICKY("sticky", "قنبلة لاصقة", "🧨", 3, 32, 52f, Color.parseColor("#84CC16")),
    PULSE("pulse", "نبضة صدمة", "🌊", 2, 24, 78f, Color.parseColor("#60A5FA")),
    MINE("mine", "لغم أرضي", "⚠️", 3, 30, 48f, Color.parseColor("#EAB308")),
    TELEPORT("teleport", "انتقال آني", "✨", 1, 0, 0f, Color.parseColor("#C084FC")),
    SHIELD("shield", "درع طاقة", "🛡️", 1, 0, 0f, Color.parseColor("#22C55E")),
    HEAL("heal", "زيادة الدم", "✚", 1, 0, 0f, Color.parseColor("#4ADE80"))
}

data class MatchConfig(
    val mode: GameMode = GameMode.PVAI,
    val theme: TerrainTheme = TerrainTheme.AURORA,
    val aiLevel: AiLevel = AiLevel.MEDIUM,
    val tankCount: Int = 4,
    val aiAllies: Int = 1,
    val teamsMode: Boolean = true,
    val baseHp: Int = 100,
    val playerName: String = "القائد"
)

data class TankEntity(
    val idx: Int,
    var name: String,
    val style: TankStyle,
    val team: Int,
    val isAI: Boolean,
    val aiLevel: AiLevel,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var slope: Float = 0f,
    var aimAngle: Float = -0.6f,
    var hp: Int = 100,
    val maxHp: Int = 100,
    var fuel: Float = 100f,
    var shieldTurns: Int = 0,
    var recoil: Float = 0f,
    var wheelPhase: Float = 0f,
    var hurtTimer: Int = 0,
    var smokeTimer: Int = 0,
    var emoteType: EmoteType = EmoteType.NONE,
    var emoteTimer: Int = 0,
    var totalDamageDealt: Int = 0,
    var selectedWeapon: WeaponType = WeaponType.SHELL,
    val ammo: MutableMap<WeaponType, Int> = WeaponType.entries.associateWith { it.defaultAmmo }.toMutableMap()
) {
    val isAlive: Boolean get() = hp > 0
}

data class Projectile(
    val ownerIdx: Int,
    val weapon: WeaponType,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var age: Int = 0,
    var delay: Int = 0,
    var drilledFrames: Int = 0,
    var splitDone: Boolean = false,
    val isSub: Boolean = false,
    var bouncesLeft: Int = 0,
    var stickyFuse: Int = -1
)

data class LandMine(
    val ownerIdx: Int,
    val x: Float,
    val y: Float
)

data class BlackHoleVortex(
    val ownerIdx: Int,
    val x: Float,
    val y: Float,
    var life: Int = 75,
    val maxLife: Int = 75
)

enum class ParticleKind { FIRE, SMOKE, SPARK, DEBRIS, SHOCKWAVE, FLASH, CASING, FLOAT_TEXT }

data class Particle(
    val kind: ParticleKind,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var radius: Float = 6f,
    var maxRadius: Float = 40f,
    var life: Int = 30,
    val maxLife: Int = 30,
    val color: Int = Color.YELLOW,
    var rotation: Float = 0f,
    var vRot: Float = 0f,
    val text: String = ""
)

data class LaserBeam(
    val x1: Float, val y1: Float, val x2: Float, val y2: Float,
    var life: Int = 22, val maxLife: Int = 22, val color: Int = Color.CYAN
)
