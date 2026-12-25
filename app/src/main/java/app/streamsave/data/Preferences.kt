package app.streamsave.data

import android.content.Context
import app.streamsave.download.DownloadDirectory
import app.streamsave.parser.ResolverProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeColorStyle(val key: String, val label: String) {
    VIVID("vivid", "鲜明"),
    TINTED("tinted", "氛围"),
    SOFT("soft", "柔和"),
    MONOCHROME("monochrome", "单色");

    companion object {
        fun fromKey(key: String?): ThemeColorStyle =
            entries.firstOrNull { it.key == key } ?: TINTED
    }
}

enum class TabAnimationMode(val key: String, val label: String) {
    SLIDE("slide", "滑动"),
    FADE("fade", "淡入");

    companion object {
        fun fromKey(key: String?): TabAnimationMode =
            entries.firstOrNull { it.key == key } ?: FADE
    }
}

enum class LiquidGlassMode(val level: Int, val label: String) {
    NONE(0, "无"),
    STANDARD(1, "标准"),
    ULTRA(2, "极致");

    companion object {
        fun fromLevel(level: Int): LiquidGlassMode =
            entries.firstOrNull { it.level == level } ?: ULTRA
    }
}

object ThemeDefaults {
    /** Default primary accent color (iOS Blue, matches StreamSave brand & screenshots). */
    const val DEFAULT_PRIMARY_COLOR: Int = 0xFF007AFF.toInt()

    /** Exact 8 preset colors from prism_ui / FlClash in matching visual order. */
    val DEFAULT_PRIMARY_COLORS: List<Int> = listOf(
        0xFFF44847.toInt(), // Red
        0xFF007AFF.toInt(), // Blue (default)
        0xFFCB30E0.toInt(), // Purple
        0xFFFF2D55.toInt(), // Pink
        0xFFFF8D28.toInt(), // Orange
        0xFFFFCC00.toInt(), // Yellow
        0xFF34C759.toInt(), // Green
        0xFF8E8E93.toInt(), // Gray
    )

    val DEFAULT_COLOR_STYLE: ThemeColorStyle = ThemeColorStyle.TINTED
    const val MIN_TEXT_SCALE: Float = 0.80f
    const val MAX_TEXT_SCALE: Float = 1.40f
    const val TEXT_SCALE_STEP: Float = 0.05f
    const val TEXT_SCALE_DIVISIONS: Int = 12 // 13 stops: 80% .. 140%

    fun snapTextScale(raw: Float): Float {
        val clamped = raw.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        val steps = kotlin.math.round((clamped - MIN_TEXT_SCALE) / TEXT_SCALE_STEP).toInt()
            .coerceIn(0, TEXT_SCALE_DIVISIONS)
        return ((MIN_TEXT_SCALE + steps * TEXT_SCALE_STEP) * 100f).let { kotlin.math.round(it) / 100f }
    }
}

data class Settings(
    /** 0 = 自动（跟随系统）, 1 = 浅色, 2 = 深色 */
    val theme: Int = 0,
    /** Pure black AMOLED background in dark mode (false = 标准, true = 纯黑). */
    val pureBlack: Boolean = false,
    /** Selected primary color ARGB, or null to follow system Material You dynamic color. */
    val primaryColor: Int? = ThemeDefaults.DEFAULT_PRIMARY_COLOR,
    /** User-editable swatch list (presets + custom added colors). */
    val primaryColors: List<Int> = ThemeDefaults.DEFAULT_PRIMARY_COLORS,
    /** HCT palette derivation style: 鲜明 / 氛围 / 柔和 / 单色. */
    val colorStyle: ThemeColorStyle = ThemeDefaults.DEFAULT_COLOR_STYLE,
    /** true = 悬浮液态玻璃底栏, false = 固定贴底底栏. */
    val floatingBottomBar: Boolean = true,
    /** Bottom tab switching animation: 滑动 or 淡入. */
    val tabAnimation: TabAnimationMode = TabAnimationMode.FADE,
    /** Liquid glass optical intensity: 无 (0) / 标准 (1) / 极致 (2). */
    val glassMode: LiquidGlassMode = LiquidGlassMode.ULTRA,
    /** true = 填充彩色圆角徽章图标, false = 简洁无底色图标. */
    val filledListIcons: Boolean = true,
    /** Empty string = system default font; otherwise built-in or system font key/path. */
    val fontFamily: String = "",
    /** false = 跟随系统字体缩放, true = 使用自定义文本缩放比例. */
    val customTextScaleEnabled: Boolean = false,
    /** Custom text scale factor in [0.80, 1.40], stepped by 0.05. */
    val textScale: Float = 1.0f,
    val clipboard: Boolean = true,
    val resolver: ResolverProvider = ResolverProvider.WEBSITE,
    /** Empty = default Android Download directory; non-empty = persisted SAF tree URI. */
    val downloadTreeUri: String = "",
    val downloadDirLabel: String = DownloadDirectory.DEFAULT_LABEL,
    val onboardingDone: Boolean = false,
    val autoCheckUpdate: Boolean = true,
) {
    val hasCustomDownloadDir: Boolean get() = downloadTreeUri.isNotBlank()
    val downloadShortLabel: String get() = DownloadDirectory.shortLabel(downloadTreeUri, downloadDirLabel)
    val isDefaultThemeColorConfig: Boolean
        get() = primaryColor == ThemeDefaults.DEFAULT_PRIMARY_COLOR &&
            primaryColors == ThemeDefaults.DEFAULT_PRIMARY_COLORS &&
            colorStyle == ThemeDefaults.DEFAULT_COLOR_STYLE
    val themeModeLabel: String
        get() = when (theme.coerceIn(0, 2)) {
            1 -> "浅色"
            2 -> "深色"
            else -> "自动"
        }
}

class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    init {
        // Version 1.1 does not consume user credentials. Discard the old encrypted value on upgrade.
        if (prefs.contains("cookie")) prefs.edit().remove("cookie").apply()
    }
    private val mutable = MutableStateFlow(read())
    val state = mutable.asStateFlow()

    private fun readPrimaryColors(): List<Int> {
        val raw = prefs.getString("primary_colors", null)
        if (raw.isNullOrBlank()) return ThemeDefaults.DEFAULT_PRIMARY_COLORS
        val parsed = raw.split(',')
            .mapNotNull { token ->
                val cleaned = token.trim()
                if (cleaned.isEmpty()) null else cleaned.toLongOrNull(16)?.toInt()
            }
            .distinct()
        return if (parsed.isEmpty()) ThemeDefaults.DEFAULT_PRIMARY_COLORS else parsed
    }

    private fun read(): Settings {
        val treeUri = prefs.getString("download_tree_uri", "").orEmpty()
        val label = if (treeUri.isBlank()) {
            DownloadDirectory.DEFAULT_LABEL
        } else {
            prefs.getString("download_dir_label", "").orEmpty().ifBlank { "自定义目录" }
        }
        val followSystemColor = prefs.getBoolean("primary_color_dynamic", false)
        val primaryColor = if (followSystemColor) {
            null
        } else {
            prefs.getInt("primary_color", ThemeDefaults.DEFAULT_PRIMARY_COLOR)
        }
        // Migrate legacy V2.1 `glass_quality` (0=Standard, 1=Ultra) into 3-level `liquid_glass_mode` (0=None, 1=Standard, 2=Ultra)
        val glassLevel = if (prefs.contains("liquid_glass_mode")) {
            prefs.getInt("liquid_glass_mode", LiquidGlassMode.ULTRA.level)
        } else {
            val legacy = prefs.getInt("glass_quality", 1)
            if (legacy == 0) LiquidGlassMode.STANDARD.level else LiquidGlassMode.ULTRA.level
        }
        return Settings(
            theme = prefs.getInt("theme", 0).coerceIn(0, 2),
            pureBlack = prefs.getBoolean("pure_black", false),
            primaryColor = primaryColor,
            primaryColors = readPrimaryColors(),
            colorStyle = ThemeColorStyle.fromKey(prefs.getString("color_style", null)),
            floatingBottomBar = prefs.getBoolean("floating_bottom_bar", true),
            tabAnimation = TabAnimationMode.fromKey(prefs.getString("tab_animation", null)),
            glassMode = LiquidGlassMode.fromLevel(glassLevel),
            filledListIcons = prefs.getBoolean("filled_list_icons", true),
            fontFamily = prefs.getString("font_family", "").orEmpty(),
            customTextScaleEnabled = prefs.getBoolean("custom_text_scale_enabled", false),
            textScale = ThemeDefaults.snapTextScale(prefs.getFloat("text_scale", 1.0f)),
            clipboard = prefs.getBoolean("clipboard", true),
            resolver = ResolverProvider.entries.firstOrNull { it.name == prefs.getString("resolver", null) }
                ?: ResolverProvider.WEBSITE,
            downloadTreeUri = treeUri,
            downloadDirLabel = label,
            onboardingDone = prefs.getBoolean("onboarding_done", false),
            autoCheckUpdate = prefs.getBoolean("auto_check_update", true),
        )
    }

    fun resolver(value: ResolverProvider) {
        prefs.edit().putString("resolver", value.name).apply()
        mutable.value = read()
    }

    fun theme(value: Int) {
        prefs.edit().putInt("theme", value.coerceIn(0, 2)).apply()
        mutable.value = read()
    }

    fun pureBlack(value: Boolean) {
        prefs.edit().putBoolean("pure_black", value).apply()
        mutable.value = read()
    }

    fun primaryColor(value: Int?) {
        prefs.edit().apply {
            if (value == null) {
                putBoolean("primary_color_dynamic", true)
            } else {
                putBoolean("primary_color_dynamic", false)
                putInt("primary_color", value)
            }
        }.apply()
        mutable.value = read()
    }

    private fun savePrimaryColors(colors: List<Int>) {
        val serialized = colors.distinct().joinToString(",") { Integer.toHexString(it) }
        prefs.edit().putString("primary_colors", serialized).apply()
    }

    fun addCustomPrimaryColor(argb: Int) {
        val opaque = argb or (0xFF shl 24)
        val current = readPrimaryColors().toMutableList()
        if (opaque !in current) current.add(opaque)
        savePrimaryColors(current)
        primaryColor(opaque)
    }

    fun editPrimaryColor(index: Int, newArgb: Int) {
        val opaque = newArgb or (0xFF shl 24)
        val current = readPrimaryColors().toMutableList()
        if (index !in current.indices) return
        val old = current[index]
        val existingIdx = current.indexOf(opaque)
        if (existingIdx >= 0 && existingIdx != index) {
            current.removeAt(index)
        } else {
            current[index] = opaque
        }
        savePrimaryColors(current)
        if (mutable.value.primaryColor == old) {
            primaryColor(opaque)
        } else {
            mutable.value = read()
        }
    }

    fun deletePrimaryColor(index: Int) {
        val current = readPrimaryColors().toMutableList()
        if (index !in current.indices) return
        val removed = current.removeAt(index)
        savePrimaryColors(current)
        if (mutable.value.primaryColor == removed) {
            val fallback = if (ThemeDefaults.DEFAULT_PRIMARY_COLOR in current) {
                ThemeDefaults.DEFAULT_PRIMARY_COLOR
            } else {
                null
            }
            primaryColor(fallback)
        } else {
            mutable.value = read()
        }
    }

    fun colorStyle(value: ThemeColorStyle) {
        prefs.edit().putString("color_style", value.key).apply()
        mutable.value = read()
    }

    fun resetThemeColors() {
        prefs.edit()
            .remove("primary_colors")
            .putBoolean("primary_color_dynamic", false)
            .putInt("primary_color", ThemeDefaults.DEFAULT_PRIMARY_COLOR)
            .putString("color_style", ThemeDefaults.DEFAULT_COLOR_STYLE.key)
            .apply()
        mutable.value = read()
    }

    fun floatingBottomBar(value: Boolean) {
        prefs.edit().putBoolean("floating_bottom_bar", value).apply()
        mutable.value = read()
    }

    fun tabAnimation(value: TabAnimationMode) {
        prefs.edit().putString("tab_animation", value.key).apply()
        mutable.value = read()
    }

    fun glassMode(value: LiquidGlassMode) {
        prefs.edit()
            .putInt("liquid_glass_mode", value.level)
            .putInt("glass_quality", if (value == LiquidGlassMode.ULTRA) 1 else 0)
            .apply()
        mutable.value = read()
    }

    fun filledListIcons(value: Boolean) {
        prefs.edit().putBoolean("filled_list_icons", value).apply()
        mutable.value = read()
    }

    fun fontFamily(value: String) {
        prefs.edit().putString("font_family", value).apply()
        mutable.value = read()
    }

    fun customTextScaleEnabled(value: Boolean) {
        prefs.edit().putBoolean("custom_text_scale_enabled", value).apply()
        mutable.value = read()
    }

    fun textScale(value: Float) {
        prefs.edit().putFloat("text_scale", ThemeDefaults.snapTextScale(value)).apply()
        mutable.value = read()
    }

    fun resetTextScale() {
        prefs.edit().putFloat("text_scale", 1.0f).apply()
        mutable.value = read()
    }

    fun clipboard(value: Boolean) {
        prefs.edit().putBoolean("clipboard", value).apply()
        mutable.value = read()
    }

    fun downloadDirectory(treeUri: String, label: String) {
        prefs.edit()
            .putString("download_tree_uri", treeUri)
            .putString("download_dir_label", label.ifBlank { DownloadDirectory.DEFAULT_LABEL })
            .apply()
        mutable.value = read()
    }

    fun resetDownloadDirectory() {
        prefs.edit()
            .remove("download_tree_uri")
            .remove("download_dir_label")
            .apply()
        mutable.value = read()
    }

    fun onboardingDone(value: Boolean) {
        prefs.edit().putBoolean("onboarding_done", value).apply()
        mutable.value = read()
    }

    fun autoCheckUpdate(value: Boolean) {
        prefs.edit().putBoolean("auto_check_update", value).apply()
        mutable.value = read()
    }
}
