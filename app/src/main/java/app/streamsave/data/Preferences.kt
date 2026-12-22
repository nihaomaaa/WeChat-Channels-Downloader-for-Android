package app.streamsave.data

import android.content.Context
import app.streamsave.download.DownloadDirectory
import app.streamsave.parser.ResolverProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val theme: Int = 0,
    val clipboard: Boolean = true,
    val resolver: ResolverProvider = ResolverProvider.WEBSITE,
    /** 1 = Ultra (full 7-tap dispersion + neighbor mirror reflection + dual frost), 0 = Standard */
    val glassQuality: Int = 1,
    /** Empty = default Android Download directory; non-empty = persisted SAF tree URI. */
    val downloadTreeUri: String = "",
    val downloadDirLabel: String = DownloadDirectory.DEFAULT_LABEL,
    val onboardingDone: Boolean = false,
    val autoCheckUpdate: Boolean = true,
) {
    val hasCustomDownloadDir: Boolean get() = downloadTreeUri.isNotBlank()
    val downloadShortLabel: String get() = DownloadDirectory.shortLabel(downloadTreeUri, downloadDirLabel)
}

class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    init {
        // Version 1.1 does not consume user credentials. Discard the old encrypted value on upgrade.
        if (prefs.contains("cookie")) prefs.edit().remove("cookie").apply()
    }
    private val mutable = MutableStateFlow(read())
    val state = mutable.asStateFlow()
    private fun read(): Settings {
        val treeUri = prefs.getString("download_tree_uri", "").orEmpty()
        val label = if (treeUri.isBlank()) {
            DownloadDirectory.DEFAULT_LABEL
        } else {
            prefs.getString("download_dir_label", "").orEmpty().ifBlank { "自定义目录" }
        }
        return Settings(
            theme = prefs.getInt("theme", 0),
            clipboard = prefs.getBoolean("clipboard", true),
            resolver = ResolverProvider.entries.firstOrNull { it.name == prefs.getString("resolver", null) }
                ?: ResolverProvider.WEBSITE,
            glassQuality = prefs.getInt("glass_quality", 1).coerceIn(0, 1),
            downloadTreeUri = treeUri,
            downloadDirLabel = label,
            onboardingDone = prefs.getBoolean("onboarding_done", false),
            autoCheckUpdate = prefs.getBoolean("auto_check_update", true),
        )
    }
    fun resolver(value: ResolverProvider) { prefs.edit().putString("resolver", value.name).apply(); mutable.value = read() }
    fun theme(value: Int) { prefs.edit().putInt("theme", value.coerceIn(0, 2)).apply(); mutable.value = read() }
    fun clipboard(value: Boolean) { prefs.edit().putBoolean("clipboard", value).apply(); mutable.value = read() }
    fun glassQuality(value: Int) { prefs.edit().putInt("glass_quality", value.coerceIn(0, 1)).apply(); mutable.value = read() }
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
