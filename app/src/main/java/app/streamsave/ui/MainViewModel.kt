package app.streamsave.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.streamsave.BuildConfig
import app.streamsave.StreamSaveApp
import app.streamsave.data.HistoryEntry
import app.streamsave.download.DownloadDirectory
import app.streamsave.parser.ChannelsResolver
import app.streamsave.parser.MediaKind
import app.streamsave.parser.ShareLink
import app.streamsave.parser.VideoInfo
import app.streamsave.parser.VideoOption
import app.streamsave.update.UpdateCheckResult
import app.streamsave.update.UpdateRelease
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException

data class HomeState(
    val text: String = "",
    val loading: Boolean = false,
    val video: VideoInfo? = null,
    val error: String = "",
    val busy: Boolean = false,
    val loginRequired: Boolean = false,
    val selectedKind: MediaKind = MediaKind.VIDEO,
    val selectedOptionId: String = "",
    val savingCover: Boolean = false,
) {
    val activeOption: VideoOption?
        get() {
            val v = video ?: return null
            return if (selectedKind == MediaKind.AUDIO) {
                v.effectiveAudioOption
            } else {
                v.effectiveVideoOptions.firstOrNull { it.id == selectedOptionId }
                    ?: v.effectiveVideoOptions.firstOrNull()
            }
        }
}

data class UpdateUiState(
    val checking: Boolean = false,
    val available: UpdateRelease? = null,
    val showDialog: Boolean = false,
    val statusHint: String = "",
)

class MainViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    val graph = (application as StreamSaveApp).graph
    private val mutable = MutableStateFlow(HomeState(text = saved["link"] ?: ""))
    val home = mutable.asStateFlow()
    val history = graph.history.entries
    val settings = graph.preferences.state
    val resolverState = graph.resolver.state
    private val onboardingVisible = MutableStateFlow(!graph.preferences.state.value.onboardingDone)
    val showOnboarding = onboardingVisible.asStateFlow()
    private val updateMutable = MutableStateFlow(UpdateUiState())
    val updateState = updateMutable.asStateFlow()

    private var availabilityCheck: Job? = null
    private var updateCheckJob: Job? = null
    private var autoCheckedThisSession = false
    val page = saved.getStateFlow("page", 0)
    private var parsing: Job? = null
    private var generation = 0
    private var lastClipboard = ""

    init {
        viewModelScope.launch {
            try { graph.scheduler.reconcile() }
            catch (_: Exception) { mutable.value = mutable.value.copy(error = "无法读取下载历史，请检查手机存储空间") }
        }
        if (mutable.value.text.isNotBlank()) parse()
    }

    fun checkWebsite(force: Boolean = false) {
        if (availabilityCheck?.isActive == true) return
        availabilityCheck = viewModelScope.launch { graph.resolver.checkWebsite(force) }
    }

    fun autoCheckForUpdateIfEnabled() {
        if (autoCheckedThisSession || !graph.preferences.state.value.autoCheckUpdate) return
        autoCheckedThisSession = true
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean = true) {
        if (updateCheckJob?.isActive == true) return
        updateCheckJob = viewModelScope.launch {
            updateMutable.value = updateMutable.value.copy(
                checking = true,
                statusHint = if (manual) "正在通过国内加速节点检查更新…" else updateMutable.value.statusHint,
            )
            when (val result = graph.updateChecker.check(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.Available -> {
                    updateMutable.value = UpdateUiState(
                        checking = false,
                        available = result.release,
                        showDialog = true,
                        statusHint = "发现新版本 ${result.release.versionTag}（来源：${result.release.sourceLabel}）",
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    updateMutable.value = updateMutable.value.copy(
                        checking = false,
                        available = null,
                        showDialog = false,
                        statusHint = if (manual) "当前已是最新版本（${result.currentVersion}）" else "",
                    )
                }
                is UpdateCheckResult.Failed -> {
                    updateMutable.value = updateMutable.value.copy(
                        checking = false,
                        statusHint = if (manual) result.reason else "",
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        updateMutable.value = updateMutable.value.copy(showDialog = false)
    }

    fun openUpdateDialog() {
        if (updateMutable.value.available != null) {
            updateMutable.value = updateMutable.value.copy(showDialog = true)
        } else {
            checkForUpdate(manual = true)
        }
    }

    fun selectResolver(provider: app.streamsave.parser.ResolverProvider) {
        if (provider == graph.preferences.state.value.resolver) return
        parsing?.cancel(); generation++
        graph.preferences.resolver(provider)
        graph.resolver.select(provider)
        mutable.value = mutable.value.copy(
            loading = false,
            video = null,
            error = "",
            loginRequired = false,
            selectedKind = MediaKind.VIDEO,
            selectedOptionId = "",
        )
        if (ShareLink.extract(mutable.value.text) != null) parse()
    }

    fun selectMediaKind(kind: MediaKind) {
        mutable.value = mutable.value.copy(selectedKind = kind)
    }

    fun selectVideoOption(optionId: String) {
        mutable.value = mutable.value.copy(selectedKind = MediaKind.VIDEO, selectedOptionId = optionId)
    }

    fun navigate(index: Int) { saved["page"] = index }
    fun openOnboarding() { onboardingVisible.value = true }
    fun dismissOnboarding() {
        graph.preferences.onboardingDone(true)
        onboardingVisible.value = false
    }

    fun setCustomDownloadDirectory(treeUri: Uri): String {
        val ctx = getApplication<Application>()
        val previous = graph.preferences.state.value.downloadTreeUri
        DownloadDirectory.takePersistablePermission(ctx, treeUri)
        if (previous.isNotBlank() && previous != treeUri.toString()) {
            DownloadDirectory.releasePersistablePermission(ctx, previous)
        }
        val label = DownloadDirectory.formatDisplayLabel(ctx, treeUri)
        graph.preferences.downloadDirectory(treeUri.toString(), label)
        return label
    }

    fun resetDownloadDirectory() {
        val ctx = getApplication<Application>()
        val previous = graph.preferences.state.value.downloadTreeUri
        if (previous.isNotBlank()) DownloadDirectory.releasePersistablePermission(ctx, previous)
        graph.preferences.resetDownloadDirectory()
    }

    fun loginReturned() {
        parsing?.cancel(); generation++
        mutable.value = mutable.value.copy(loading = false, loginRequired = false)
        if (ShareLink.extract(mutable.value.text) != null) { navigate(0); parse() }
    }

    fun edit(text: String) {
        parsing?.cancel()
        generation++
        val limited = text.take(16384)
        saved["link"] = limited
        mutable.value = HomeState(text = limited)
        if (ShareLink.extract(limited) != null) {
            parsing = viewModelScope.launch { delay(500); parse() }
        }
    }

    fun receive(text: String, clipboard: Boolean = false) {
        val link = ShareLink.extract(text)
        if (clipboard) {
            if (link == null || lastClipboard == link) return
            lastClipboard = link
            if (link == ShareLink.extract(mutable.value.text)) return
        }
        if (link == null) { mutable.value = mutable.value.copy(error = "分享内容中没有视频号链接"); return }
        if (link == ShareLink.extract(mutable.value.text) && (mutable.value.loading || mutable.value.video != null)) { navigate(0); return }
        navigate(0)
        parsing?.cancel()
        saved["link"] = link
        mutable.value = HomeState(text = link)
        parse()
    }

    fun parse() {
        if (mutable.value.loading) return
        val link = ShareLink.extract(mutable.value.text)
        if (link == null) { mutable.value = mutable.value.copy(error = "请粘贴 weixin.qq.com/sph/ 开头的视频号链接"); return }
        parsing?.cancel()
        val version = ++generation
        mutable.value = mutable.value.copy(
            loading = true,
            error = "",
            video = null,
            loginRequired = false,
            selectedKind = MediaKind.VIDEO,
            selectedOptionId = "",
        )
        parsing = viewModelScope.launch {
            try {
                val video = graph.resolver.resolve(link)
                if (version == generation) {
                    val defaultId = video.effectiveVideoOptions.firstOrNull()?.id.orEmpty()
                    mutable.value = mutable.value.copy(
                        loading = false,
                        video = video,
                        selectedKind = MediaKind.VIDEO,
                        selectedOptionId = defaultId,
                    )
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (version == generation) mutable.value = mutable.value.copy(
                    loading = false,
                    loginRequired = e is app.streamsave.parser.TencentLoginRequired,
                    error = when (e) {
                        is java.net.UnknownHostException -> "网络不可用，请检查网络后重试"
                        is java.net.SocketTimeoutException -> "解析超时，请稍后重试"
                        is java.io.IOException -> e.message ?: "网络请求失败"
                        else -> "解析失败（${e.javaClass.simpleName}），请稍后重试"
                    },
                )
            }
        }
    }

    fun download() {
        val state = mutable.value
        val video = state.video ?: return
        val option = state.activeOption ?: return
        if (!video.downloadable || state.busy) return
        val target = video.selectOption(option)
        mutable.value = state.copy(busy = true, error = "")
        viewModelScope.launch {
            try { graph.scheduler.enqueue(target) }
            catch (e: Exception) { mutable.value = mutable.value.copy(error = e.message ?: "无法启动下载") }
            finally { mutable.value = mutable.value.copy(busy = false) }
        }
    }

    fun saveCover(onResult: (String) -> Unit) {
        val state = mutable.value
        val video = state.video ?: return
        if (video.coverUrl.isBlank() || state.savingCover) return
        if (!ChannelsResolver.isTencentMedia(video.coverUrl)) {
            onResult("封面地址不受信任，无法保存")
            return
        }
        mutable.value = state.copy(savingCover = true)
        viewModelScope.launch {
            val msg = try {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url(video.coverUrl)
                        .header("User-Agent", ChannelsResolver.USER_AGENT)
                        .build()
                    graph.httpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("封面下载失败（HTTP ${res.code}）")
                        val body = res.body ?: throw IOException("封面数据为空")
                        val bytes = body.bytes()
                        if (bytes.isEmpty() || bytes.size > 20 * 1024 * 1024) throw IOException("封面图片大小异常")
                        val mime = res.header("Content-Type").orEmpty()
                        graph.library.saveCoverImage(video.title, bytes, mime)
                    }
                    "封面已保存到 ${graph.preferences.state.value.downloadShortLabel} 目录"
                }
            } catch (e: Exception) {
                e.message ?: "保存封面失败"
            } finally {
                mutable.value = mutable.value.copy(savingCover = false)
            }
            onResult(msg)
        }
    }

    fun retry(row: HistoryEntry) { viewModelScope.launch {
        try { graph.scheduler.resume(row.id) }
        catch (_: Exception) { mutable.value = mutable.value.copy(error = "无法恢复下载，请返回首页重新解析") }
    } }

    fun cancel(row: HistoryEntry) { viewModelScope.launch { graph.scheduler.cancel(row.id) } }

    suspend fun delete(row: HistoryEntry, file: Boolean) {
        if (row.active) return
        withContext(Dispatchers.IO) {
            if (file) graph.library.delete(row.uri)
            graph.engine.partial(row.id).delete()
            graph.history.delete(row.id)
        }
    }
}
