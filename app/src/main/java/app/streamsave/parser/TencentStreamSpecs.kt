package app.streamsave.parser

import app.streamsave.download.PrefixMaskStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Discovers and verifies all downloadable quality variants (including true Original quality via
 * `X-snsvideoflag` removal + `basedata` field 1 `3 -> 2` patching, plus every server-side spec
 * embedded in `basedata`) and audio options for both website-resolved and Yuanbao-resolved URLs.
 *
 * Uses lightweight 64-byte `Range: bytes=0-63` probes in parallel to verify:
 *   1. HTTP 200/206 reachability
 *   2. Exact real byte size (`Content-Range` total / `Content-Length`)
 *   3. Valid `ftyp` MP4/M4A magic bytes after applying any XOR or ISAAC64 prefix mask
 */
object TencentStreamSpecs {

    data class RawCandidate(
        val id: String,
        val url: String,
        val hintLabel: String = "",
        val hintDetail: String = "",
        val kind: MediaKind = MediaKind.VIDEO,
        val priority: Int = 0,
        val prefixId: String = "",
        val prefixMask: ByteArray = ByteArray(0),
        val decodeKey: String = "",
    )

    private data class ProbedCandidate(
        val candidate: RawCandidate,
        val sizeBytes: Long,
        val validHeader: Boolean,
        val resolvedPrefixId: String,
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

    /**
     * Rewrites top-level protobuf field 1 (varint) in `basedata` (e.g. `3 -> 2` to bypass forced
     * compressed spec fallback) and optionally removes field 2 (embedded active spec) and
     * `X-snsvideoflag`, while preserving all signature/expiry/other protobuf fields verbatim.
     */
    fun patchBasedata(
        videoUrl: String,
        targetField1: Long = 2L,
        clearField2: Boolean = false,
        stripFlag: Boolean = true,
    ): String? {
        val parsed = videoUrl.toHttpUrlOrNull() ?: return null
        if (!ChannelsResolver.isTencentMedia(videoUrl)) return null
        val rawBasedata = parsed.queryParameter("basedata").orEmpty()
        if (rawBasedata.isBlank()) return null
        val bytes = try {
            Base64.getUrlDecoder().decode(padBase64(rawBasedata))
        } catch (_: IllegalArgumentException) {
            return null
        }
        val patched = patchProtobufTopLevel(bytes, targetField1, clearField2) ?: return null
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(patched)
        val builder = parsed.newBuilder()
        if (stripFlag) {
            builder.removeAllQueryParameters("X-snsvideoflag")
        }
        builder.removeAllQueryParameters("basedata")
        builder.addQueryParameter("basedata", encoded)
        return builder.build().toString()
    }

    /** Strips `X-snsvideoflag` from a Tencent `stodownload` URL (or replaces it with [flag]). */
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
        masks: PrefixMaskStore? = null,
    ): VideoInfo = withContext(Dispatchers.IO) {
        if (!video.downloadable) return@withContext video

        val candidates = LinkedHashMap<String, RawCandidate>()
        fun addCandidate(c: RawCandidate) {
            if (c.url.isBlank() || !ChannelsResolver.isTencentMedia(c.url)) return
            val existing = candidates[c.url]
            candidates[c.url] = if (existing == null) {
                c
            } else if (c.priority > existing.priority) {
                c.copy(
                    hintLabel = c.hintLabel.ifBlank { existing.hintLabel },
                    hintDetail = c.hintDetail.ifBlank { existing.hintDetail },
                    prefixId = c.prefixId.ifBlank { existing.prefixId },
                    prefixMask = if (c.prefixMask.isNotEmpty()) c.prefixMask else existing.prefixMask,
                    decodeKey = c.decodeKey.ifBlank { existing.decodeKey },
                )
            } else {
                existing.copy(
                    hintLabel = existing.hintLabel.ifBlank { c.hintLabel },
                    hintDetail = existing.hintDetail.ifBlank { c.hintDetail },
                    prefixId = existing.prefixId.ifBlank { c.prefixId },
                    prefixMask = if (existing.prefixMask.isNotEmpty()) existing.prefixMask else c.prefixMask,
                    decodeKey = existing.decodeKey.ifBlank { c.decodeKey },
                )
            }
        }

        // 1. Collect and merge all distinct anchor URLs (primary videoUrl + explicit feed/finder candidates)
        val anchorMap = LinkedHashMap<String, RawCandidate>()
        fun addAnchor(c: RawCandidate) {
            if (c.url.isBlank() || !ChannelsResolver.isTencentMedia(c.url)) return
            val existing = anchorMap[c.url]
            anchorMap[c.url] = if (existing == null) {
                c
            } else {
                existing.copy(
                    hintLabel = existing.hintLabel.ifBlank { c.hintLabel },
                    hintDetail = existing.hintDetail.ifBlank { c.hintDetail },
                    priority = maxOf(existing.priority, c.priority),
                    prefixId = existing.prefixId.ifBlank { c.prefixId },
                    prefixMask = if (existing.prefixMask.isNotEmpty()) existing.prefixMask else c.prefixMask,
                    decodeKey = existing.decodeKey.ifBlank { c.decodeKey },
                )
            }
        }
        if (video.videoUrl.isNotBlank()) {
            addAnchor(
                RawCandidate(
                    id = "anchor_primary",
                    url = video.videoUrl,
                    prefixId = video.prefixId,
                    prefixMask = prefixMask,
                    priority = 50,
                ),
            )
        }
        explicitCandidates.forEach { explicit ->
            addAnchor(explicit)
            addCandidate(explicit)
        }

        // 2. Expand each distinct anchor URL with:
        //    - basedata f1=2 + strip X-snsvideoflag (unlocks true Original 1080p/HDR stream)
        //    - basedata f1=2 + clear f2 + strip X-snsvideoflag
        //    - strip X-snsvideoflag only
        //    - raw anchor URL
        //    - basedata specs (both raw-basedata and f1=2+clear_f2 variants)
        val expandedSpecsKeys = HashSet<String>()
        for (anchor in anchorMap.values) {
            val anchorUrl = anchor.url
            val parsed = anchorUrl.toHttpUrlOrNull()
            val currentFlag = parsed?.queryParameter("X-snsvideoflag").orEmpty()

            patchBasedata(anchorUrl, targetField1 = 2L, clearField2 = false, stripFlag = true)?.let { bd2Url ->
                addCandidate(
                    RawCandidate(
                        id = "original_bd2",
                        url = bd2Url,
                        hintLabel = "原画",
                        hintDetail = "原始画质",
                        kind = MediaKind.VIDEO,
                        priority = 120,
                        prefixId = anchor.prefixId,
                        prefixMask = anchor.prefixMask,
                        decodeKey = anchor.decodeKey,
                    ),
                )
            }

            patchBasedata(anchorUrl, targetField1 = 2L, clearField2 = true, stripFlag = true)?.let { bd2Cf2Url ->
                addCandidate(
                    RawCandidate(
                        id = "original_bd2_cf2",
                        url = bd2Cf2Url,
                        hintLabel = "原画",
                        hintDetail = "原始画质",
                        kind = MediaKind.VIDEO,
                        priority = 115,
                        prefixId = anchor.prefixId,
                        prefixMask = anchor.prefixMask,
                        decodeKey = anchor.decodeKey,
                    ),
                )
            }

            buildVariantUrl(anchorUrl, null)?.let { origUrl ->
                addCandidate(
                    RawCandidate(
                        id = "original",
                        url = origUrl,
                        hintLabel = "原画",
                        hintDetail = "原始流",
                        kind = MediaKind.VIDEO,
                        priority = 100,
                        prefixId = anchor.prefixId,
                        prefixMask = anchor.prefixMask,
                        decodeKey = anchor.decodeKey,
                    ),
                )
            }

            addCandidate(
                RawCandidate(
                    id = currentFlag.ifBlank { anchor.id },
                    url = anchorUrl,
                    hintLabel = if (currentFlag.isBlank()) "原画" else anchor.hintLabel,
                    hintDetail = anchor.hintDetail.ifBlank { specCodecHint(currentFlag) },
                    kind = if (isAudioFlag(currentFlag)) MediaKind.AUDIO else anchor.kind,
                    priority = if (currentFlag.isBlank()) 99 else maxOf(anchor.priority, 50),
                    prefixId = anchor.prefixId,
                    prefixMask = anchor.prefixMask,
                    decodeKey = anchor.decodeKey,
                ),
            )

            // Expand embedded specs once per distinct basedata/encfilekey to keep probe bounded
            val specKey = parsed?.queryParameter("encfilekey").orEmpty() + "|" + parsed?.queryParameter("basedata").orEmpty()
            if (expandedSpecsKeys.add(specKey)) {
                val specs = decodeBasedataSpecs(anchorUrl)
                val patchedBase = patchBasedata(anchorUrl, targetField1 = 2L, clearField2 = true, stripFlag = true)
                specs.forEach { flag ->
                    val audio = isAudioFlag(flag)
                    if (patchedBase != null) {
                        buildVariantUrl(patchedBase, flag)?.let { patchedSpecUrl ->
                            addCandidate(
                                RawCandidate(
                                    id = flag,
                                    url = patchedSpecUrl,
                                    hintLabel = if (audio) "纯音频" else "",
                                    hintDetail = if (audio) "原音质 M4A ($flag)" else specCodecHint(flag),
                                    kind = if (audio) MediaKind.AUDIO else MediaKind.VIDEO,
                                    priority = if (audio) 25 else 45,
                                    prefixId = anchor.prefixId,
                                    prefixMask = anchor.prefixMask,
                                    decodeKey = anchor.decodeKey,
                                ),
                            )
                        }
                    }
                    buildVariantUrl(anchorUrl, flag)?.let { variantUrl ->
                        addCandidate(
                            RawCandidate(
                                id = flag,
                                url = variantUrl,
                                hintLabel = if (audio) "纯音频" else "",
                                hintDetail = if (audio) "原音质 M4A ($flag)" else specCodecHint(flag),
                                kind = if (audio) MediaKind.AUDIO else MediaKind.VIDEO,
                                priority = if (audio) 20 else 40,
                                prefixId = anchor.prefixId,
                                prefixMask = anchor.prefixMask,
                                decodeKey = anchor.decodeKey,
                            ),
                        )
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            return@withContext video
        }

        // 3. Fast bounded parallel 64-byte probe across all candidates
        val probeClient = client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()

        val keystreamCache = ConcurrentHashMap<String, ByteArray>()
        val persistedMaskIds = ConcurrentHashMap<String, String>()

        val probed = withTimeoutOrNull(10_000L) {
            coroutineScope {
                candidates.values.map { candidate ->
                    async {
                        probeCandidate(
                            client = probeClient,
                            candidate = candidate,
                            defaultPrefixId = video.prefixId,
                            defaultPrefixMask = prefixMask,
                            masks = masks,
                            keystreamCache = keystreamCache,
                            persistedMaskIds = persistedMaskIds,
                        )
                    }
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
                prefixId = video.prefixId,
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
                    prefixId = video.prefixId,
                ),
                qualityLabel = fallbackOption.label,
            )
        }

        // 4. Deduplicate video options by exact byte size (keeping highest priority, e.g. original_bd2 over duplicates)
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
                item.candidate.hintDetail.isNotBlank() &&
                    item.candidate.hintDetail != "原始画质" &&
                    item.candidate.hintDetail != "原始流" -> item.candidate.hintDetail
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
                prefixId = item.resolvedPrefixId,
            )
        }

        // 5. Audio guard: only accept an xA* candidate as direct audio if strictly smaller than half the smallest video.
        //    (Live probe showed xA2 with basedata f1=2 returns the full 539.59 MB video stream!)
        val smallestVideo = finalVideoOptions.lastOrNull()
        val smallestVideoSize = smallestVideo?.sizeBytes ?: -1L
        val bestDirectAudio = verified
            .filter { item ->
                item.candidate.kind == MediaKind.AUDIO &&
                    item.sizeBytes > 0L &&
                    (smallestVideo == null || (smallestVideoSize > 0L && item.sizeBytes < smallestVideoSize / 2L))
            }
            .maxByOrNull { it.sizeBytes }

        val finalAudioOption = if (bestDirectAudio != null) {
            VideoOption(
                id = bestDirectAudio.candidate.id,
                label = "纯音频",
                detail = "原音质直下 M4A",
                url = bestDirectAudio.candidate.url,
                sizeBytes = bestDirectAudio.sizeBytes,
                kind = MediaKind.AUDIO,
                requiresAudioExtract = false,
                prefixId = bestDirectAudio.resolvedPrefixId,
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
                prefixId = smallestVideo.prefixId,
            )
        } else {
            null
        }

        val bestVideo = finalVideoOptions.firstOrNull()
        video.copy(
            videoUrl = bestVideo?.url ?: video.videoUrl,
            prefixId = bestVideo?.prefixId ?: video.prefixId,
            options = finalVideoOptions,
            audioOption = finalAudioOption,
            qualityLabel = bestVideo?.label ?: video.qualityLabel,
        )
    }

    private fun probeCandidate(
        client: OkHttpClient,
        candidate: RawCandidate,
        defaultPrefixId: String,
        defaultPrefixMask: ByteArray,
        masks: PrefixMaskStore?,
        keystreamCache: ConcurrentHashMap<String, ByteArray>,
        persistedMaskIds: ConcurrentHashMap<String, String>,
    ): ProbedCandidate? {
        val req = Request.Builder()
            .url(candidate.url)
            .header("Range", "bytes=0-63")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", ChannelsResolver.USER_AGENT)
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val totalSize = parseTotalLength(res.header("Content-Range"), res.body?.contentLength() ?: -1L)
                val source = res.body?.source() ?: return null
                val buf = ByteArray(64)
                var read = 0
                while (read < 64) {
                    val n = source.read(buf, read, 64 - read)
                    if (n < 0) break
                    read += n
                }
                if (read < 12) return null

                val hasExplicitMask = candidate.prefixMask.isNotEmpty()
                val baseMask = if (hasExplicitMask) candidate.prefixMask else defaultPrefixMask
                val basePrefixId = if (hasExplicitMask) candidate.prefixId else defaultPrefixId

                if (candidate.decodeKey.isNotBlank()) {
                    val keystream = keystreamCache.computeIfAbsent(candidate.decodeKey) { key ->
                        Isaac64Cipher.generateKeystream(key)
                    }
                    if (keystream.isNotEmpty() && isFtyp(xorPrefix(buf, read, keystream))) {
                        val maskId = persistedMaskIds.computeIfAbsent(candidate.decodeKey) {
                            masks?.putBytes(keystream).orEmpty()
                        }
                        return ProbedCandidate(candidate, totalSize, validHeader = true, resolvedPrefixId = maskId)
                    }
                    if (isFtyp(buf, read)) {
                        return ProbedCandidate(candidate, totalSize, validHeader = true, resolvedPrefixId = "")
                    }
                    return ProbedCandidate(candidate, totalSize, validHeader = false, resolvedPrefixId = "")
                }

                if (baseMask.isNotEmpty()) {
                    if (isFtyp(xorPrefix(buf, read, baseMask))) {
                        val ensuredId = if (basePrefixId.isNotBlank()) basePrefixId else masks?.putBytes(baseMask).orEmpty()
                        return ProbedCandidate(candidate, totalSize, validHeader = true, resolvedPrefixId = ensuredId)
                    }
                    if (isFtyp(buf, read)) {
                        return ProbedCandidate(candidate, totalSize, validHeader = true, resolvedPrefixId = "")
                    }
                    return ProbedCandidate(candidate, totalSize, validHeader = false, resolvedPrefixId = "")
                }

                val isMp4 = isFtyp(buf, read)
                ProbedCandidate(candidate = candidate, sizeBytes = totalSize, validHeader = isMp4, resolvedPrefixId = "")
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun xorPrefix(buf: ByteArray, length: Int, mask: ByteArray): ByteArray =
        ByteArray(length) { idx ->
            val maskByte = if (idx < mask.size) mask[idx].toInt() else 0
            (buf[idx].toInt() xor maskByte).toByte()
        }

    private fun isFtyp(buf: ByteArray, length: Int = buf.size): Boolean =
        length >= 8 &&
            buf[4] == 'f'.code.toByte() &&
            buf[5] == 't'.code.toByte() &&
            buf[6] == 'y'.code.toByte() &&
            buf[7] == 'p'.code.toByte()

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

    private fun patchProtobufTopLevel(
        data: ByteArray,
        targetField1: Long,
        clearField2: Boolean,
    ): ByteArray? {
        val out = ByteArrayOutputStream(data.size + 4)
        var pos = 0
        var sawField1 = false
        while (pos < data.size) {
            val fieldStart = pos
            val (tag, nextPos) = readVarint(data, pos, data.size) ?: return null
            pos = nextPos
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (wireType) {
                0 -> {
                    val (_, afterVal) = readVarint(data, pos, data.size) ?: return null
                    if (fieldNum == 1) {
                        sawField1 = true
                        writeVarint(out, tag)
                        writeVarint(out, targetField1)
                    } else {
                        out.write(data, fieldStart, afterVal - fieldStart)
                    }
                    pos = afterVal
                }
                1 -> {
                    if (pos + 8 > data.size) return null
                    pos += 8
                    out.write(data, fieldStart, pos - fieldStart)
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(data, pos, data.size) ?: return null
                    if (lenLong < 0L || lenLong > (data.size - afterLen).toLong()) return null
                    val len = lenLong.toInt()
                    pos = afterLen + len
                    if (!(clearField2 && fieldNum == 2)) {
                        out.write(data, fieldStart, pos - fieldStart)
                    }
                }
                5 -> {
                    if (pos + 4 > data.size) return null
                    pos += 4
                    out.write(data, fieldStart, pos - fieldStart)
                }
                else -> return null
            }
        }
        return if (!sawField1) {
            val withField1 = ByteArrayOutputStream(out.size() + 4)
            writeVarint(withField1, (1L shl 3) or 0L)
            writeVarint(withField1, targetField1)
            withField1.write(out.toByteArray())
            withField1.toByteArray()
        } else {
            out.toByteArray()
        }
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.write(b)
                return
            }
            out.write(b or 0x80)
        }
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
                    if (lenLong < 0L || lenLong > (end - afterLen).toLong()) return
                    val len = lenLong.toInt()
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
