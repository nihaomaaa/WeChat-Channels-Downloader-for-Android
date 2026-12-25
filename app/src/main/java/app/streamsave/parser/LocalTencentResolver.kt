package app.streamsave.parser

import app.streamsave.download.PrefixMaskStore
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest

/** Credentials belong to this app's Tencent web login; never log or export them. */
class TencentCredentials(val cookie: String, val userAgent: String, val revision: Long) {
    override fun toString() = "TencentCredentials(redacted)"
}
class TencentLoginRequired : java.io.IOException("请在 App 内登录腾讯元宝，然后返回重试；无需配置服务器或复制 Cookie")

/** Direct fixed-host Tencent requests. No private/public parser server. */
class LocalTencentResolver(
    client: OkHttpClient,
    private val credentials: suspend () -> TencentCredentials?,
    private val accepted: (Long) -> Unit = {},
    private val rejected: (Long) -> Unit = {},
    private val cache: ResolvedVideoCache = ResolvedVideoCache(),
    private val masks: PrefixMaskStore? = null,
) : VideoResolver {
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val mutex = Mutex()

    override suspend fun resolve(source: String): VideoInfo = withContext(Dispatchers.IO) {
        val link = ShareLink.extract(source) ?: throw ResolveException("没有找到有效的视频号分享链接")
        mutex.withLock {
            if (link.startsWith("https://channels.weixin.qq.com/")) {
                val video = ChannelsResolver(client, masks).resolve(link)
                if (!video.downloadable) throw ResolveException("此播放链接没有视频地址，请重新复制分享链接")
                return@withLock video
            }
            val session = credentials()
            val scope = session?.let {
                "v3-" + MessageDigest.getInstance("SHA-256").digest((it.revision.toString() + it.cookie).toByteArray())
                    .joinToString("") { value -> "%02x".format(value) }
            } ?: "anonymous-v3"
            cache.useScope(scope)
            cache.get(link)?.takeIf { cached ->
                masks == null || (
                    masks.exists(cached.prefixId) &&
                        cached.options.all { masks.exists(it.prefixId) } &&
                        (cached.audioOption == null || masks.exists(cached.audioOption.prefixId))
                    )
            }?.let { return@withLock it }

            val shortUri = link.toHttpUrl().pathSegments.last { it.isNotBlank() }
            val previewJson = post(
                FEED,
                JSONObject().put("baseReq", JSONObject().put("generalToken", "")).put("shortUri", shortUri),
            )
            val preview = ChannelsResolver.parseFeed(previewJson, link)
            if (preview.downloadable) {
                val enriched = TencentStreamSpecs.enrich(
                    video = preview,
                    client = client,
                    explicitCandidates = ChannelsResolver.extractFeedCandidates(previewJson),
                    masks = masks,
                )
                cache.put(enriched)
                return@withLock enriched
            }
            if (session == null || session.cookie.isBlank()) {
                return@withLock preview.copy(
                    notice = "已找到视频，但腾讯尚未提供下载地址。请先在 App 内登录腾讯元宝，无需复制 Cookie。",
                    needsLogin = true,
                )
            }

            val parsed = try {
                post(PARSE, JSONObject().put("type", "video_channel_url").put("url", link).put("scene", 1), session)
            } catch (e: TencentLoginRequired) {
                rejected(session.revision)
                throw e
            }
            if ((parsed.has("error") && !parsed.isNull("error")) || (parsed.has("code") && parsed.optInt("code") != 0)) {
                throw ResolveException("腾讯暂未接受此解析请求。可重新登录后重试；也可能是链接或腾讯接口发生变化，并非本应用的次数额度")
            }
            val parsedData = parsed.optJSONObject("data")
            val playable = parsedData?.optString("playable_url")?.toHttpUrlOrNull()
            if (playable == null || !playable.isHttps || playable.host != "channels.weixin.qq.com" ||
                playable.port != 443 || playable.username.isNotEmpty() || playable.password.isNotEmpty()
            ) {
                throw ResolveException("腾讯未返回可用的播放链接，请确认已在网页登录成功后重试")
            }
            val token = playable.queryParameter("token").orEmpty()
            val eid = playable.queryParameter("eid").orEmpty()
            if (token.isBlank() || eid.isBlank()) {
                throw ResolveException("腾讯播放链接格式已变化，需要更新内置解析器")
            }

            // Query Channels get_feed_info (strictly cookie-free!) and Yuanbao findergetobjecturl in parallel.
            val (feedOutcome, finderJson) = coroutineScope {
                val feedDeferred = async {
                    runCatching {
                        post(
                            FEED,
                            JSONObject().put("baseReq", JSONObject().put("generalToken", token)).put("exportId", eid),
                            referer = playable.toString(),
                        )
                    }
                }
                val finderDeferred = async {
                    runCatching {
                        post(FINDER_GET_OBJECT_URL, JSONObject().put("exportId", eid), session = session)
                    }.getOrNull()
                }
                feedDeferred.await() to finderDeferred.await()
            }

            val finderCandidates = extractFinderObjectCandidates(finderJson)
            val feedJson = feedOutcome.getOrNull()
            val rawFeed = feedJson?.let { runCatching { ChannelsResolver.parseFeed(it, link) }.getOrNull() }

            val baseVideo: VideoInfo
            val explicitCandidates: List<TencentStreamSpecs.RawCandidate>
            if (rawFeed != null && rawFeed.downloadable) {
                baseVideo = rawFeed
                explicitCandidates = ChannelsResolver.extractFeedCandidates(feedJson) + finderCandidates
            } else if (finderCandidates.isNotEmpty()) {
                val primaryFinder = finderCandidates.first()
                baseVideo = VideoInfo(
                    sourceUrl = link,
                    title = parsedData.optString("desc").ifBlank { preview.title.ifBlank { "视频号视频" } }.take(2000),
                    author = parsedData.optString("author").ifBlank { preview.author }.take(200),
                    coverUrl = parsedData.optString("cover_url").takeIf(ChannelsResolver::isTencentMedia)
                        ?: preview.coverUrl,
                    videoUrl = primaryFinder.url,
                )
                explicitCandidates = finderCandidates
            } else {
                feedOutcome.exceptionOrNull()?.let { throw it }
                if (rawFeed == null && feedJson != null) {
                    ChannelsResolver.parseFeed(feedJson, link)
                }
                throw ResolveException("腾讯返回了视频信息，但没有提供可下载的视频地址")
            }

            val result = TencentStreamSpecs.enrich(
                video = baseVideo,
                client = client,
                explicitCandidates = explicitCandidates,
                masks = masks,
            )
            accepted(session.revision)
            cache.put(result)
            result
        }
    }

    private fun extractFinderObjectCandidates(json: JSONObject?): List<TencentStreamSpecs.RawCandidate> {
        if (json == null) return emptyList()
        val data = json.optJSONObject("data") ?: json
        val out = ArrayList<TencentStreamSpecs.RawCandidate>()
        val topDecodeKey = data.optString("decodeKey").ifBlank { data.optString("decode_key") }

        fun addIfValid(id: String, url: String, detail: String, priority: Int, decodeKey: String) {
            if (url.isNotBlank() && ChannelsResolver.isTencentMedia(url)) {
                out.add(
                    TencentStreamSpecs.RawCandidate(
                        id = id,
                        url = url,
                        hintLabel = if (priority >= 90) "原画" else "",
                        hintDetail = detail,
                        priority = priority,
                        decodeKey = decodeKey,
                    ),
                )
            }
        }

        addIfValid("finder_object", data.optString("videoUrl"), "原始流", 96, topDecodeKey)
        data.optJSONObject("h265VideoInfo")?.let { h265 ->
            val key = h265.optString("decodeKey").ifBlank { h265.optString("decode_key") }.ifBlank { topDecodeKey }
            addIfValid("finder_h265", h265.optString("videoUrl"), "H.265", 86, key)
        }
        data.optJSONObject("h264VideoInfo")?.let { h264 ->
            val key = h264.optString("decodeKey").ifBlank { h264.optString("decode_key") }.ifBlank { topDecodeKey }
            addIfValid("finder_h264", h264.optString("videoUrl"), "H.264", 81, key)
        }
        return out
    }

    private suspend fun post(
        url: String,
        body: JSONObject,
        session: TencentCredentials? = null,
        referer: String = "https://channels.weixin.qq.com/finder-preview/pages/feed",
    ): JSONObject = coroutineScope {
        val isYuanbao = url in ALLOWED_YUANBAO_COOKIE_URLS
        val request = Request.Builder().url(url).header("Accept", "application/json")
            .header("User-Agent", session?.userAgent ?: ChannelsResolver.USER_AGENT)
            .header("Origin", if (isYuanbao) "https://yuanbao.tencent.com" else "https://channels.weixin.qq.com")
            .header("Referer", if (isYuanbao) "https://yuanbao.tencent.com/" else referer)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
        if (session != null) {
            check(isYuanbao)
            request.header("Cookie", session.cookie)
        }
        val call = client.newCall(request.build())
        val cancellation = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            call.execute().use { response ->
                if (isYuanbao && response.code in listOf(401, 403)) throw TencentLoginRequired()
                if (response.code == 429) throw ResolveException("腾讯暂时限制请求，请稍后重试。本应用没有每日次数限制")
                if (response.code in 300..399) throw ResolveException("腾讯接口发生重定向，已停止传递登录信息，请更新解析器")
                if (!response.isSuccessful) throw ResolveException("腾讯接口暂不可用（HTTP ${response.code}）")
                val input = response.body?.source() ?: throw ResolveException("腾讯接口返回空响应")
                input.request(2L * 1024 * 1024 + 1)
                if (input.buffer.size > 2L * 1024 * 1024) throw ResolveException("腾讯接口响应过大")
                try {
                    JSONObject(input.readUtf8())
                } catch (_: org.json.JSONException) {
                    throw ResolveException("腾讯接口未返回有效视频信息，请稍后重试")
                }
            }
        } catch (e: java.io.IOException) {
            currentCoroutineContext().ensureActive()
            throw e
        } finally {
            cancellation.cancel()
        }
    }

    companion object {
        const val PARSE = "https://yuanbao.tencent.com/api/weixin/get_parse_result"
        const val FINDER_GET_OBJECT_URL = "https://yuanbao.tencent.com/api/findergetobjecturl"
        const val GET_OPEN_FEED_INFO = "https://yuanbao.tencent.com/api/getopenfeedinfo"
        const val FEED = ChannelsResolver.FEED
        val ALLOWED_YUANBAO_COOKIE_URLS = setOf(PARSE, FINDER_GET_OBJECT_URL, GET_OPEN_FEED_INFO)
    }
}
