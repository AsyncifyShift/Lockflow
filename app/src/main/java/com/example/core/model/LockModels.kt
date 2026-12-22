package com.example.core.model

import com.squareup.moshi.JsonClass

enum class WallpaperSourceType {
    BUNDLED,
    URI
}

enum class WallpaperFilter {
    NATURAL,
    BW,
    DUOTONE,
    BLUR,
    DIM
}

enum class ClockStyleId(val displayName: String) {
    BOLD_SANS("Bold Sans"),
    ROUNDED("Rounded"),
    THIN("Thin"),
    SERIF_DISPLAY("Serif Display"),
    CONDENSED("Condensed"),
    OUTLINED("Outlined"),
    GRADIENT("Gradient"),
    BLOCKY_VERTICAL("Blocky Vertical"),
    EDITORIAL_ITALIC("Editorial Serif")
}

enum class ClockLayoutMode(val displayName: String) {
    SINGLE_LINE("Single line"),
    STACKED("Stacked"),
    VERTICAL("Vertical")
}

enum class ClockColorMode(val displayName: String) {
    SOLID("Solid"),
    GRADIENT("Gradient"),
    AUTO_WALLPAPER("Auto")
}

enum class ClockBlendMode(val displayName: String) {
    NORMAL("Normal"),
    OVERLAY("Overlay"),
    SOFT_LIGHT("Soft Light"),
    PLUS("Plus")
}

enum class ClockEffect(val displayName: String) {
    NONE("None"),
    SOFT_SHADOW("Shadow"),
    GLOW("Glow"),
    OUTLINE("Outline")
}

enum class WidgetType(val displayName: String) {
    WEATHER("Weather"),
    BATTERY("Battery"),
    NEXT_ALARM("Next Alarm"),
    CALENDAR("Calendar"),
    NOW_PLAYING("Now Playing"),
    CUSTOM_TEXT("Custom Text")
}

enum class NotificationPrivacy(val displayName: String) {
    SHOW_ALL("Show full content"),
    HIDE_CONTENT("Hide content until unlocked"),
    HIDE_ALL("Hide all notifications")
}

enum class ShortcutAction(val displayName: String) {
    FLASHLIGHT("Flashlight"),
    CAMERA("Camera"),
    DO_NOT_DISTURB("Focus / DND"),
    CALCULATOR("Calculator"),
    NONE("Hidden")
}

@JsonClass(generateAdapter = true)
data class WallpaperConfig(
    val sourceType: WallpaperSourceType = WallpaperSourceType.BUNDLED,
    val sourceValue: String = "alpine_peak",
    val scale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val filter: WallpaperFilter = WallpaperFilter.NATURAL,
    val duotoneTintHex: Long = 0xFF4F8CFF,
    val blurRadius: Float = 18f,
    val dimAlpha: Float = 0.28f
)

@JsonClass(generateAdapter = true)
data class ClockConfig(
    val style: ClockStyleId = ClockStyleId.BOLD_SANS,
    val layout: ClockLayoutMode = ClockLayoutMode.SINGLE_LINE,
    val weight: Int = 700,
    val sizeSp: Float = 94f,
    val widthScale: Float = 1.0f,
    val heightScale: Float = 1.0f,
    val lockAspectRatio: Boolean = true,
    val letterSpacing: Float = -2.0f,
    val lineHeightMultiplier: Float = 0.92f,
    val use24Hour: Boolean = false,
    val showSeconds: Boolean = false,
    val dateFormat: String = "EEE, MMM d",
    val showWeatherLine: Boolean = true,
    val colorMode: ClockColorMode = ClockColorMode.SOLID,
    val solidColorArgb: Long = 0xF0F5F9FF,
    val gradientStartArgb: Long = 0xFFFFFFFF,
    val gradientMidArgb: Long = 0xFFC5DCFF,
    val gradientEndArgb: Long = 0xFF8EC5FF,
    val useThreeStopGradient: Boolean = false,
    val gradientAngleDeg: Float = 90f,
    val recentColors: List<Long> = emptyList(),
    val opacity: Float = 0.92f,
    val blendMode: ClockBlendMode = ClockBlendMode.NORMAL,
    val effect: ClockEffect = ClockEffect.SOFT_SHADOW,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = -0.22f
)

@JsonClass(generateAdapter = true)
data class DepthConfig(
    val enabled: Boolean = true,
    val parallaxEnabled: Boolean = true,
    val parallaxIntensity: Float = 0.6f,
    val maskCacheKey: String? = null,
    val hasSubject: Boolean = true
)

@JsonClass(generateAdapter = true)
data class WidgetItemConfig(
    val id: String,
    val type: WidgetType,
    val customText: String = "Stay focused"
)

@JsonClass(generateAdapter = true)
data class LockScreenPage(
    val id: String,
    val name: String,
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    val clock: ClockConfig = ClockConfig(),
    val depth: DepthConfig = DepthConfig(),
    val widgets: List<WidgetItemConfig> = defaultWidgets(),
    val leftShortcut: ShortcutAction = ShortcutAction.FLASHLIGHT,
    val rightShortcut: ShortcutAction = ShortcutAction.CAMERA,
    val preferAlbumArtMode: Boolean = false
)

enum class LockMode(val displayName: String, val summary: String) {
    FAST_COVER(
        "Fast Cover",
        "Default & secure. Keeps system PIN/biometrics; LockFlow covers the keyguard instantly."
    ),
    REPLACE(
        "Replace Mode",
        "Opt-in cosmetic lock. Set system lock to None/Swipe so LockFlow is the only screen."
    ),
    ADVANCED(
        "Advanced (Experimental)",
        "Optional Shizuku helper & separate rooted LSPosed module to suppress SystemUI keyguard."
    )
}

@JsonClass(generateAdapter = true)
data class LockFlowSettings(
    val enabled: Boolean = false,
    val safeMode: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val lockMode: LockMode = LockMode.FAST_COVER,
    val replaceModeConfirmed: Boolean = false,
    val replacePinHash: String? = null,
    val replacePinSalt: String? = null,
    val replaceBiometricEnabled: Boolean = false,
    val replaceFailedAttempts: Int = 0,
    val replaceLockoutUntilMs: Long = 0L,
    val showEmergencyShortcut: Boolean = true,
    val debugMetricsVisible: Boolean = false,
    val privacy: NotificationPrivacy = NotificationPrivacy.SHOW_ALL,
    val blurStrength: Float = 0.72f,
    val animationIntensity: Float = 0.85f,
    val reduceEffects: Boolean = false,
    val doubleTapToSleep: Boolean = false,
    val mutedPackages: List<String> = emptyList(),
    val activePageIndex: Int = 0
)

@JsonClass(generateAdapter = true)
data class LockFlowBackup(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val pages: List<LockScreenPage>,
    val settings: LockFlowSettings,
    val maskFileReferences: List<String> = emptyList()
)

fun defaultWidgets(): List<WidgetItemConfig> = listOf(
    WidgetItemConfig(id = "w_weather", type = WidgetType.WEATHER),
    WidgetItemConfig(id = "w_battery", type = WidgetType.BATTERY),
    WidgetItemConfig(id = "w_alarm", type = WidgetType.NEXT_ALARM)
)

fun defaultPages(): List<LockScreenPage> = listOf(
    LockScreenPage(
        id = "page_alpine",
        name = "Alpine Depth",
        wallpaper = WallpaperConfig(
            sourceType = WallpaperSourceType.BUNDLED,
            sourceValue = "alpine_peak",
            scale = 1.0f,
            filter = WallpaperFilter.NATURAL
        ),
        clock = ClockConfig(
            style = ClockStyleId.BOLD_SANS,
            layout = ClockLayoutMode.SINGLE_LINE,
            weight = 800,
            sizeSp = 104f,
            letterSpacing = -3.0f,
            colorMode = ClockColorMode.GRADIENT,
            gradientStartArgb = 0xFFFFFFFF,
            gradientEndArgb = 0xFFC5DCFF,
            opacity = 0.94f,
            effect = ClockEffect.SOFT_SHADOW,
            offsetYFraction = -0.14f
        ),
        depth = DepthConfig(enabled = true, parallaxEnabled = true, parallaxIntensity = 0.65f),
        widgets = listOf(
            WidgetItemConfig("p1_weather", WidgetType.WEATHER),
            WidgetItemConfig("p1_battery", WidgetType.BATTERY),
            WidgetItemConfig("p1_alarm", WidgetType.NEXT_ALARM)
        ),
        preferAlbumArtMode = false
    ),
    LockScreenPage(
        id = "page_dune",
        name = "Solitude Serif",
        wallpaper = WallpaperConfig(
            sourceType = WallpaperSourceType.BUNDLED,
            sourceValue = "dune_hiker",
            scale = 1.0f,
            filter = WallpaperFilter.NATURAL
        ),
        clock = ClockConfig(
            style = ClockStyleId.SERIF_DISPLAY,
            layout = ClockLayoutMode.SINGLE_LINE,
            weight = 700,
            sizeSp = 98f,
            letterSpacing = -1.5f,
            colorMode = ClockColorMode.AUTO_WALLPAPER,
            solidColorArgb = 0xFFFFE5B8,
            opacity = 0.95f,
            effect = ClockEffect.SOFT_SHADOW,
            offsetYFraction = -0.19f
        ),
        depth = DepthConfig(enabled = true, parallaxEnabled = true, parallaxIntensity = 0.55f),
        widgets = listOf(
            WidgetItemConfig("p2_weather", WidgetType.WEATHER),
            WidgetItemConfig("p2_calendar", WidgetType.CALENDAR),
            WidgetItemConfig("p2_text", WidgetType.CUSTOM_TEXT, customText = "Golden hour")
        ),
        preferAlbumArtMode = false
    ),
    LockScreenPage(
        id = "page_aurora",
        name = "Aurora Music",
        wallpaper = WallpaperConfig(
            sourceType = WallpaperSourceType.BUNDLED,
            sourceValue = "sea_stack",
            scale = 1.0f,
            filter = WallpaperFilter.DIM,
            dimAlpha = 0.22f
        ),
        clock = ClockConfig(
            style = ClockStyleId.EDITORIAL_ITALIC,
            layout = ClockLayoutMode.SINGLE_LINE,
            weight = 600,
            sizeSp = 96f,
            letterSpacing = -0.5f,
            colorMode = ClockColorMode.SOLID,
            solidColorArgb = 0xFFEAF7FA,
            opacity = 0.96f,
            effect = ClockEffect.GLOW,
            offsetYFraction = -0.25f
        ),
        depth = DepthConfig(enabled = false, parallaxEnabled = false, parallaxIntensity = 0.35f),
        widgets = listOf(
            WidgetItemConfig("p3_now", WidgetType.NOW_PLAYING),
            WidgetItemConfig("p3_battery", WidgetType.BATTERY)
        ),
        preferAlbumArtMode = true
    ),
    LockScreenPage(
        id = "page_mono",
        name = "Monolith Stack",
        wallpaper = WallpaperConfig(
            sourceType = WallpaperSourceType.BUNDLED,
            sourceValue = "sea_stack",
            scale = 1.12f,
            filter = WallpaperFilter.BW
        ),
        clock = ClockConfig(
            style = ClockStyleId.BLOCKY_VERTICAL,
            layout = ClockLayoutMode.STACKED,
            weight = 700,
            sizeSp = 112f,
            letterSpacing = -4.0f,
            lineHeightMultiplier = 0.80f,
            colorMode = ClockColorMode.SOLID,
            solidColorArgb = 0xFFFFFFFF,
            opacity = 0.92f,
            effect = ClockEffect.OUTLINE,
            offsetYFraction = -0.10f
        ),
        depth = DepthConfig(enabled = true, parallaxEnabled = true, parallaxIntensity = 0.7f),
        widgets = listOf(
            WidgetItemConfig("p4_battery", WidgetType.BATTERY),
            WidgetItemConfig("p4_alarm", WidgetType.NEXT_ALARM)
        ),
        preferAlbumArtMode = false
    )
)
