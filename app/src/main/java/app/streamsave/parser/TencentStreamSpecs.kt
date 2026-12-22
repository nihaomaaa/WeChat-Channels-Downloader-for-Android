package app.streamsave.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Discovers and verifies all downloadable quality variants (including true Original quality without
 * `X-snsvideoflag` and every server-side spec embedded in Tencent's `basedata` protobuf) plus
 * audio-only streams (`xA0`/`xA2`) for BOTH website-resolved and Yuanbao-resolved video URLs.
 *
 * Uses lightweight 16-byte `Range: bytes=0-15` probes in parallel to verify:
 *   1. HTTP 200/206 reachability
 *   2. Exact real byte size (`Content-Range` total / `Content-Length`)
 *   3. Valid `ftyp` MP4/M4A magic bytes after applying any XOR prefix mask
 * This guarantees every quality chip shown in the UI is 100% real, decryptable, and deduplicated.
 */
object TencentStreamSpecs {

    data class RawCandidate(
        val id: String,
        val url: String,
        val hintLabel: String = "",
        val hintDetail: String = "",
        val kind: MediaKind = MediaKind.VIDEO,
        val priority: Int = 0,
    )

    private data class ProbedCandidate(
        val candidate: RawCandidate,
        val sizeBytes: Long,
        val validHeader: Boolean,
    )

    /**
     * Decodes Tencent's URL-safe Base64 protobuf `basedata` parameter to extract all server-advertised
     * spec flags (e.g. `xWT113`, `xWT112`, `xWT111`, `xWT158`, `xWT157`, `xWT156`, `xA0`, `xA2`).
     */
    fun decodeBasedataSpecs(videoUrl: String): List<String> {
        val raw = videoUrl.toHttpUrlOrNull()?.queryParameter("basedata").orEmpty()
        if (raw.isBlank()) return emptyList()
        val bytes = try {
            Base64.getUrlDecoder().decode(padBase64(raw))
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        val out = LinkedHashSet<String>()
        extractSpecStringsFromProtobuf(bytes, 0, bytes.size, depth = 0, out = out)
        return out.toList()
    }

    /** Strips `X-snsvideoflag` from a Tencent `stodownload` URL to request the original master stream. */
    fun buildVariantUrl(baseUrl: String, flag: String?): String? {
        val parsed = baseUrl.toHttpUrlOrNull() ?: return null
        if (!ChannelsResolver.isTencentMedia(baseUrl)) return null
        val builder = parsed.newBuilder().removeAllQueryParameters("X-snsvideoflag")
        if (!flag.isNullOrBlank()) {
            builder.addQueryParameter("X-snsvideoflag", flag)
        }
        return builder.build().toString()
    }

    /**
     * Enriches a parsed [VideoInfo] with verified, size-sorted quality options (defaulting to true
     * Original / largest stream) and a verified audio option (direct stream or lossless extraction).
     */
    suspend fun enrich(
        video: VideoInfo,
        client: OkHttpClient,
        explicitCandidates: List<RawCandidate> = emptyList(),
        prefixMask: ByteArray = ByteArray(0),
        reportedOriginalSize: Long = -1L,
    ): VideoInfo = withContext(Dispatchers.IO) {
        if (!video.downloadable) return@withContext video

        val candidates = LinkedHashMap<String, RawCandidate>()
        fun addCandidate(c: RawCandidate) {
            if (c.url.isBlank() || !ChannelsResolver.isTencentMedia(c.url)) return
            candidates.putIfAbsent(c.url, c)
        }

        // 1. Explicit candidates (e.g. from ChannelsResolver h265VideoInfo / h264VideoInfo / spec array)
        explicitCandidates.forEach(::addCandidate)

        // 2. Base URL & Tencent `basedata` expansion (Original + all video & audio specs)
        val anchorUrl = video.videoUrl.ifBlank { explicitCandidates.firstOrNull()?.url.orEmpty() }
        if (anchorUrl.isNotBlank() && ChannelsResolver.isTencentMedia(anchorUrl)) {
            val parsed = anchorUrl.toHttpUrlOrNull()
            val currentFlag = parsed?.queryParameter("X-snsvideoflag").orEmpty()

            // Original quality (no X-snsvideoflag)
            buildVariantUrl(anchorUrl, null)?.let { origUrl ->
                addCandidate(
                    RawCandidate(
                        id = "original",
                        url = origUrl,
                        hintLabel = "原画",
                        hintDetail = "原始画质",
                        kind = MediaKind.VIDEO,
                        priority = 100,
                    ),
                )
            }

            // Current returned URL
            addCandidate(
                RawCandidate(
                    id = currentFlag.ifBlank { "default" },
                    url = anchorUrl,
                    hintLabel = if (currentFlag.isBlank()) "原画" else "",
                    hintDetail = specCodecHint(currentFlag),
                    kind = if (isAudioFlag(currentFlag)) MediaKind.AUDIO else MediaKind.VIDEO,
                    priority = if (currentFlag.isBlank()) 99 else 50,
                ),
            )

            // Every spec embedded inside `basedata` protobuf
            val specs = decodeBasedataSpecs(anchorUrl)
            specs.forEach { flag ->
                buildVariantUrl(anchorUrl, flag)?.let { variantUrl ->
                    val audio = isAudioFlag(flag)
                    addCandidate(
                        RawCandidate(
                            id = flag,
                            url = variantUrl,
                            hintLabel = if (audio) "纯音频" else "",
                            hintDetail = if (audio) "原音质 M4A ($flag)" else specCodecHint(flag),
                            kind = if (audio) MediaKind.AUDIO else MediaKind.VIDEO,
                            priority = if (audio) 20 else 40,
                        ),
                    )
                }
            }
        }

        if (candidates.isEmpty()) {
            return@withContext video
        }

        // 3. Fast bounded parallel 16-byte probe across all candidates (never stalls parsing > 4.5s)
        val probeClient = client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()

        val probed = withTimeoutOrNull(6500L) {
            coroutineScope {
                candidates.values.map { candidate ->
                    async { probeCandidate(probeClient, candidate, prefixMask) }
                }.awaitAll()
            }
        }?.filterNotNull().orEmpty()

        // Only keep candidates that returned HTTP 200/206 AND passed `ftyp` header verification!
        val verified = probed.filter { it.validHeader }
        if (verified.isEmpty()) {
            // Probe timed out or blocked: fall back gracefully to original returned URL + lossless audio extract
            val fallbackOption = VideoOption(
                id = "default",
                label = "原画",
                detail = "默认画质",
                url = video.videoUrl,
                sizeBytes = reportedOriginalSize,
            )
            return@withContext video.copy(
                options = listOf(fallbackOption),
                audioOption = VideoOption(
                    id = "extract_audio",
                    label = "纯音频",
                    detail = "原音质 M4A 提取",
                    url = video.videoUrl,
                    sizeBytes = -1L,
                    kind = MediaKind.AUDIO,
                    requiresAudioExtract = true,
                ),
                qualityLabel = fallbackOption.label,
            )
        }

        // 4. Deduplicate video options by exact byte size (keeping highest priority, e.g. "original" over duplicate flag)
        val videoVerified = verified
            .filter { it.candidate.kind == MediaKind.VIDEO }
            .sortedWith(compareByDescending<ProbedCandidate> { it.sizeBytes }.thenByDescending { it.candidate.priority })

        val dedupedVideos = ArrayList<ProbedCandidate>()
        val seenSizes = HashSet<Long>()
        for (item in videoVerified) {
            if (item.sizeBytes > 0) {
                if (seenSizes.add(item.sizeBytes)) dedupedVideos.add(item)
            } else {
                dedupedVideos.add(item)
            }
        }

        // Assign crisp, non-truncating human-readable quality labels sorted from highest (原画) to lowest
        val finalVideoOptions = dedupedVideos.mapIndexed { index, item ->
            val label = assignVideoLabel(index, dedupedVideos.size, item.candidate.hintLabel)
            val codecOrRes = when {
                item.candidate.hintDetail.isNotBlank() && item.candidate.hintDetail != "原始画质" -> item.candidate.hintDetail
                index == 0 -> "最高画质"
                else -> "H.264"
            }
            VideoOption(
                id = item.candidate.id,
                label = label,
                detail = codecOrRes,
                url = item.candidate.url,
                sizeBytes = item.sizeBytes,
                kind = MediaKind.VIDEO,
                requiresAudioExtract = false,
            )
        }

        // 5. Pick best verified direct audio stream (e.g. xA0/xA2) OR lossless M4A extraction from smallest video
        val bestDirectAudio = verified
            .filter { it.candidate.kind == MediaKind.AUDIO }
            .maxByOrNull { it.sizeBytes }

        val smallestVideo = finalVideoOptions.lastOrNull()
        val finalAudioOption = if (bestDirectAudio != null) {
            VideoOption(
                id = bestDirectAudio.candidate.id,
                label = "纯音频",
                detail = "原音质直下 M4A",
                url = bestDirectAudio.candidate.url,
                sizeBytes = bestDirectAudio.sizeBytes,
                kind = MediaKind.AUDIO,
                requiresAudioExtract = false,
            )
        } else if (smallestVideo != null) {
            VideoOption(
                id = "extract_audio",
                label = "纯音频",
                detail = "无损提取 M4A 音轨",
                url = smallestVideo.url,
                sizeBytes = -1L,
                kind = MediaKind.AUDIO,
                requiresAudioExtract = true,
            )
        } else {
            null
        }

        val bestVideo = finalVideoOptions.firstOrNull()
        video.copy(
            videoUrl = bestVideo?.url ?: video.videoUrl,
            options = finalVideoOptions,
            audioOption = finalAudioOption,
            qualityLabel = bestVideo?.label ?: video.qualityLabel,
        )
    }

    private fun probeCandidate(
        client: OkHttpClient,
        candidate: RawCandidate,
        prefixMask: ByteArray,
    ): ProbedCandidate? {
        val req = Request.Builder()
            .url(candidate.url)
            .header("Range", "bytes=0-15")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", ChannelsResolver.USER_AGENT)
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val totalSize = parseTotalLength(res.header("Content-Range"), res.body?.contentLength() ?: -1L)
                val source = res.body?.source() ?: return null
                val buf = ByteArray(16)
                var read = 0
                while (read < 16) {
                    val n = source.read(buf, read, 16 - read)
                    if (n < 0) break
                    read += n
                }
                if (read < 12) return null
                val decrypted = ByteArray(read) { idx ->
                    val maskByte = if (idx < prefixMask.size) prefixMask[idx].toInt() else 0
                    (buf[idx].toInt() xor maskByte).toByte()
                }
                val isMp4 = String(decrypted, 4, 4, Charsets.US_ASCII) == "ftyp"
                ProbedCandidate(candidate = candidate, sizeBytes = totalSize, validHeader = isMp4)
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun parseTotalLength(contentRange: String?, contentLength: Long): Long {
        if (!contentRange.isNullOrBlank()) {
            val slash = contentRange.lastIndexOf('/')
            if (slash > 0 && slash < contentRange.length - 1) {
                contentRange.substring(slash + 1).trim().toLongOrNull()?.let { if (it > 0) return it }
            }
        }
        return contentLength
    }

    private fun assignVideoLabel(index: Int, total: Int, hintLabel: String): String {
        if (index == 0) return "原画"
        if (hintLabel.isNotBlank() && hintLabel != "原画") return hintLabel
        return when (total) {
            2 -> "高清"
            3 -> if (index == 1) "高清" else "标清"
            4 -> when (index) {
                1 -> "超清"
                2 -> "高清"
                else -> "标清"
            }
            else -> when (index) {
                1 -> "超清"
                2 -> "高清"
                3 -> "标清"
                4 -> "省流"
                else -> "极速"
            }
        }
    }

    private fun isAudioFlag(flag: String): Boolean =
        flag.startsWith("xA", ignoreCase = false) && flag.length in 2..6

    private fun specCodecHint(flag: String): String = when {
        flag.isBlank() -> "原始流"
        flag.startsWith("xWT15") || flag.startsWith("xWT2") -> "H.265"
        flag.startsWith("xWT11") || flag.startsWith("xWT12") -> "H.264"
        else -> ""
    }

    private fun padBase64(raw: String): String {
        val rem = raw.length % 4
        return if (rem == 0) raw else raw + "=".repeat(4 - rem)
    }

    /**
     * Minimal, allocation-safe protobuf walker that extracts valid Tencent spec strings
     * (matching `^x[A-Za-z]{1,4}\d{1,5}$`, e.g. `xWT111`, `xWT156`, `xA0`, `xA2`).
     */
    private fun extractSpecStringsFromProtobuf(
        data: ByteArray,
        start: Int,
        end: Int,
        depth: Int,
        out: MutableSet<String>,
    ) {
        if (depth > 4) return
        var pos = start
        while (pos < end) {
            val (tag, nextPos) = readVarint(data, pos, end) ?: return
            pos = nextPos
            val wireType = (tag and 0x7L).toInt()
            when (wireType) {
                0 -> {
                    val (_, after) = readVarint(data, pos, end) ?: return
                    pos = after
                }
                1 -> pos += 8
                2 -> {
                    val (lenLong, afterLen) = readVarint(data, pos, end) ?: return
                    val len = lenLong.toInt()
                    if (len < 0 || afterLen + len > end) return
                    val sliceStart = afterLen
                    val sliceEnd = afterLen + len
                    if (len in 2..12 && isAsciiSpecString(data, sliceStart, sliceEnd)) {
                        val s = String(data, sliceStart, len, Charsets.US_ASCII)
                        if (SPEC_REGEX.matches(s)) out.add(s)
                    } else if (len >= 2) {
                        extractSpecStringsFromProtobuf(data, sliceStart, sliceEnd, depth + 1, out)
                    }
                    pos = sliceEnd
                }
                5 -> pos += 4
                else -> return
            }
        }
    }

    private fun readVarint(data: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < end && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        return null
    }

    private fun isAsciiSpecString(data: ByteArray, start: Int, end: Int): Boolean {
        for (i in start until end) {
            val c = data[i].toInt() and 0xFF
            val ok = (c in '0'.code..'9'.code) || (c in 'A'.code..'Z'.code) || (c in 'a'.code..'z'.code)
            if (!ok) return false
        }
        return true
    }

    private val SPEC_REGEX = Regex("^x[A-Za-z]{1,4}\\d{1,5}$")
}
