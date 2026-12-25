package app.streamsave

import android.app.Application
import android.content.Context
import app.streamsave.data.HistoryStore
import app.streamsave.data.Preferences
import app.streamsave.download.*
import app.streamsave.parser.ResolvedVideoCache
import app.streamsave.data.TencentSession
import app.streamsave.parser.LocalTencentResolver
import app.streamsave.update.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class StreamSaveApp : Application() {
    val graph by lazy { AppGraph(this) }
}
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val preferences = Preferences(context)
    val history = HistoryStore(context)
    val httpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false).build()
    val tencentSession = TencentSession(context)
    private val prefixMasks = PrefixMaskStore(java.io.File(context.filesDir, "media-prefixes"))
    val localResolver = LocalTencentResolver(httpClient.newBuilder().callTimeout(25, TimeUnit.SECONDS).build(),
        tencentSession::credentials, tencentSession::accepted, tencentSession::rejected,
        ResolvedVideoCache(java.io.File(context.filesDir, "local-resolved-videos.json")),
        prefixMasks)
    private val websiteResolver: app.streamsave.parser.VideoResolver = app.streamsave.parser.MiuiSiteResolver(
        app.streamsave.parser.MiuiSiteClient(context.applicationContext)::request,
        prefixMasks,
        ResolvedVideoCache(java.io.File(context.filesDir, "site-resolved-videos.json")),
        LocalTencentResolver(httpClient, { null }, masks = prefixMasks),
        httpClient)
    val resolver = app.streamsave.parser.ResolverRouter(preferences.state.value.resolver, websiteResolver, localResolver,
        app.streamsave.parser.WebsiteProbe(httpClient)::check)
    val library = MediaLibrary(context) { preferences.state.value.downloadTreeUri }
    val notifications = DownloadNotifications(context) { preferences.state.value.downloadShortLabel }
    val engine = DownloadEngine(context, history, resolver, HttpTransfer(httpClient), library)
    val scheduler = TransferScheduler(context, history, notifications)
    val updateChecker = UpdateChecker(httpClient)
}
