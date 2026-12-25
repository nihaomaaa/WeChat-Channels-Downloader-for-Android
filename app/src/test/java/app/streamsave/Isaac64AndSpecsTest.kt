package app.streamsave

import app.streamsave.download.PrefixMaskStore
import app.streamsave.parser.Isaac64Cipher
import app.streamsave.parser.LocalTencentResolver
import app.streamsave.parser.MediaKind
import app.streamsave.parser.ResolvedVideoCache
import app.streamsave.parser.TencentCredentials
import app.streamsave.parser.TencentStreamSpecs
import app.streamsave.parser.VideoInfo
import app.streamsave.parser.VideoOption
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Base64

class Isaac64AndSpecsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun isaac64KeystreamIsDeterministicAndHandlesUnsigned64BitKeys() {
        val streamZero = Isaac64Cipher.generateKeystream("0", 64)
        val streamZeroRepeat = Isaac64Cipher.generateKeystream(0UL, 64)
        assertEquals(64, streamZero.size)
        assertArrayEquals(streamZero, streamZeroRepeat)
        assertEquals(
            "9d39247e33776d412af7398005aaa5c744db0150246235479c15f73e62a76ae2",
            streamZero.copyOfRange(0, 32).joinToString("") { "%02x".format(it) },
        )

        val maxKey = "18446744073709551615"
        assertEquals(ULong.MAX_VALUE, Isaac64Cipher.parseDecodeKey(maxKey))
        val streamMax = Isaac64Cipher.generateKeystream(maxKey, Isaac64Cipher.DEFAULT_MASK_BYTES)
        assertEquals(Isaac64Cipher.DEFAULT_MASK_BYTES, streamMax.size)
        assertFalse(streamZero.contentEquals(streamMax.copyOf(64)))

        assertEquals(0, Isaac64Cipher.generateKeystream("not-a-number").size)
        assertEquals(0, Isaac64Cipher.generateKeystream("").size)
    }

    @Test
    fun prefixMaskStorePutBytesValidatesSizeAndHashesAtomically() {
        val store = PrefixMaskStore(File(tempFolder.root, "masks"))
        assertEquals("", store.putBytes(ByteArray(0)))
        assertTrue(store.exists(""))

        val data = Isaac64Cipher.generateKeystream("987654321", Isaac64Cipher.DEFAULT_MASK_BYTES)
        val id = store.putBytes(data)
        assertTrue(id.matches(Regex("[a-f0-9]{64}")))
        assertTrue(store.exists(id))
        assertArrayEquals(data, store.read(id))

        assertThrows(IOException::class.java) {
            store.putBytes(ByteArray(512 * 1024 + 1))
        }
    }

    @Test
    fun patchBasedataRewritesField1PreservingSignatureAndExpiry() {
        val sig = ByteArray(32) { (it * 7 + 3).toByte() }
        val basedataBytes = buildTestBasedata(
            field1 = 3L,
            field2 = "xWT113",
            specs = listOf("xWT113", "xA2"),
            sig = sig,
            expiry = 1798166294L,
            extraField10 = 263L,
        )
        val encodedBd = Base64.getUrlEncoder().withoutPadding().encodeToString(basedataBytes)
        val url = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=abc&token=tok&X-snsvideoflag=xWT113&basedata=$encodedBd&sign=sig123"

        val patchedKeepF2 = TencentStreamSpecs.patchBasedata(url, targetField1 = 2L, clearField2 = false, stripFlag = true)!!
        val parsedKeep = patchedKeepF2.toHttpUrl()
        assertNull(parsedKeep.queryParameter("X-snsvideoflag"))
        assertEquals("sig123", parsedKeep.queryParameter("sign"))
        val decodedKeep = Base64.getUrlDecoder().decode(padB64(parsedKeep.queryParameter("basedata")!!))
        val expectedKeep = buildTestBasedata(
            field1 = 2L,
            field2 = "xWT113",
            specs = listOf("xWT113", "xA2"),
            sig = sig,
            expiry = 1798166294L,
            extraField10 = 263L,
        )
        assertArrayEquals(expectedKeep, decodedKeep)

        val patchedClearF2 = TencentStreamSpecs.patchBasedata(url, targetField1 = 2L, clearField2 = true, stripFlag = true)!!
        val decodedClear = Base64.getUrlDecoder().decode(padB64(patchedClearF2.toHttpUrl().queryParameter("basedata")!!))
        val expectedClear = buildTestBasedata(
            field1 = 2L,
            field2 = null,
            specs = listOf("xWT113", "xA2"),
            sig = sig,
            expiry = 1798166294L,
            extraField10 = 263L,
        )
        assertArrayEquals(expectedClear, decodedClear)
        assertNull(TencentStreamSpecs.patchBasedata("https://example.invalid/video.mp4"))
    }

    @Test
    fun enrichUnlocks540MbOriginalAndRejectsFakeAudioXA2() = runBlocking {
        val sig = ByteArray(32) { 0x42 }
        val bdF13 = Base64.getUrlEncoder().withoutPadding().encodeToString(
            buildTestBasedata(field1 = 3L, field2 = "xWT113", specs = listOf("xWT113", "xWT158", "xA2"), sig = sig, expiry = 1798166294L),
        )
        val rawUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=k1&token=t1&X-snsvideoflag=xWT113&basedata=$bdF13&sign=s1"

        val bdF12 = TencentStreamSpecs.patchBasedata(rawUrl, targetField1 = 2L, clearField2 = false, stripFlag = true)!!
            .toHttpUrl().queryParameter("basedata")!!

        val mp4Header = byteArrayOf(
            0x00, 0x00, 0x00, 0x1c,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
            0x00, 0x00, 0x00, 0x01,
        ) + ByteArray(48)

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val u = chain.request().url
            val flag = u.queryParameter("X-snsvideoflag").orEmpty()
            val bd = u.queryParameter("basedata").orEmpty()
            val totalSize = when {
                flag.isEmpty() && bd == bdF12 -> 565_805_528L
                flag == "xA2" && bd != bdF13 -> 565_805_528L // xA2 returns full video!
                flag == "xWT158" -> 14_698_077L
                else -> 28_365_225L
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .header("Content-Range", "bytes 0-63/$totalSize")
                .body(mp4Header.toResponseBody("video/mp4".toMediaType()))
                .build()
        }).build()

        val enriched = TencentStreamSpecs.enrich(
            video = VideoInfo(sourceUrl = "https://weixin.qq.com/sph/ARyjADOr6H", title = "test", videoUrl = rawUrl),
            client = client,
        )
        assertEquals("原画", enriched.options.first().label)
        assertEquals(565_805_528L, enriched.options.first().sizeBytes)
        assertEquals(28_365_225L, enriched.options[1].sizeBytes)
        assertEquals(14_698_077L, enriched.options[2].sizeBytes)
        // xA2 (565 MB == video size) must be rejected; audio falls back to lossless extraction on smallest video!
        assertNotNull(enriched.audioOption)
        val audioOpt = enriched.audioOption!!
        assertTrue(audioOpt.requiresAudioExtract)
        assertEquals(14_698_077L, enriched.effectiveVideoOptions.last().sizeBytes)
        assertEquals(enriched.effectiveVideoOptions.last().url, audioOpt.url)
    }

    @Test
    fun enrichAcceptsGenuineSmallAudioAndDecryptsIsaac64Candidates() = runBlocking {
        val masks = PrefixMaskStore(File(tempFolder.root, "isaac-masks"))
        val decodeKey = "9876543210987654321"
        val keystream = Isaac64Cipher.generateKeystream(decodeKey)
        val plainHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x20,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        ) + ByteArray(52)
        val encryptedHeader = ByteArray(64) { i -> (plainHeader[i].toInt() xor keystream[i].toInt()).toByte() }

        val bd = Base64.getUrlEncoder().withoutPadding().encodeToString(
            buildTestBasedata(field1 = 3L, field2 = "xWT113", specs = listOf("xWT113", "xA0"), sig = ByteArray(8), expiry = 1798166294L),
        )
        val encryptedUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=enc1&token=t1&X-snsvideoflag=xWT113&basedata=$bd"
        val plainFallbackUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=plain1&token=t2"

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val u = chain.request().url
            val enc = u.queryParameter("encfilekey")
            val flag = u.queryParameter("X-snsvideoflag").orEmpty()
            val (size, body) = when {
                enc == "enc1" && flag == "xA0" -> 1_200_000L to encryptedHeader
                enc == "enc1" && flag.isEmpty() -> 120_000_000L to encryptedHeader
                enc == "enc1" -> 20_000_000L to encryptedHeader
                else -> 10_000_000L to plainHeader
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .header("Content-Range", "bytes 0-63/$size")
                .body(body.toResponseBody("video/mp4".toMediaType()))
                .build()
        }).build()

        val enriched = TencentStreamSpecs.enrich(
            video = VideoInfo(sourceUrl = "https://weixin.qq.com/sph/TEST", title = "enc", videoUrl = plainFallbackUrl),
            client = client,
            explicitCandidates = listOf(
                TencentStreamSpecs.RawCandidate(id = "enc_main", url = encryptedUrl, decodeKey = decodeKey, priority = 90),
                TencentStreamSpecs.RawCandidate(id = "plain_fallback", url = plainFallbackUrl, priority = 40),
            ),
            masks = masks,
        )

        val best = enriched.options.first()
        assertEquals(120_000_000L, best.sizeBytes)
        assertTrue(best.prefixId.isNotBlank())
        assertTrue(masks.exists(best.prefixId))
        assertEquals(best.prefixId, enriched.prefixId)

        val plainOpt = enriched.options.last()
        assertEquals(10_000_000L, plainOpt.sizeBytes)
        assertEquals("", plainOpt.prefixId)

        // Selecting the unencrypted option must clear prefixId (never inherit encrypted base prefixId!).
        val selectedPlain = enriched.selectOption(plainOpt)
        assertEquals("", selectedPlain.prefixId)

        // Genuine small audio (1.2 MB < 10 MB / 2) is kept as direct M4A download with its prefixId.
        assertNotNull(enriched.audioOption)
        val audioOpt = enriched.audioOption!!
        assertFalse(audioOpt.requiresAudioExtract)
        assertEquals(1_200_000L, audioOpt.sizeBytes)
        assertEquals(best.prefixId, audioOpt.prefixId)
    }

    @Test
    fun enrichRejectsDirectAudioWhenSmallestVideoHasUnknownSizeAndMergesDecodeKeyAcrossCandidates() = runBlocking {
        val masks = PrefixMaskStore(File(tempFolder.root, "merge-masks"))
        val decodeKey = "9876543210987654321"
        val keystream = Isaac64Cipher.generateKeystream(decodeKey)
        val plainHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x1c,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
        ) + ByteArray(52)
        val encryptedHeader = ByteArray(64) { i -> (plainHeader[i].toInt() xor keystream[i].toInt()).toByte() }

        val bd = Base64.getUrlEncoder().withoutPadding().encodeToString(
            buildTestBasedata(field1 = 3L, field2 = "xWT113", specs = listOf("xWT113", "xA2"), sig = ByteArray(8), expiry = 1798166294L),
        )
        val sharedUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=k1&token=t1&X-snsvideoflag=xWT113&basedata=$bd"

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val flag = chain.request().url.queryParameter("X-snsvideoflag").orEmpty()
            val unknownLengthBody = object : okhttp3.ResponseBody() {
                override fun contentType() = "video/mp4".toMediaType()
                override fun contentLength() = -1L
                override fun source() = okio.Buffer().write(encryptedHeader)
            }
            val builder = Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(unknownLengthBody)
            if (flag == "xA2") {
                builder.header("Content-Range", "bytes 0-63/565805528")
            }
            builder.build()
        }).build()

        // First candidate has higher priority (95) without decodeKey; second has lower priority (50) WITH decodeKey on same URL.
        val enriched = TencentStreamSpecs.enrich(
            video = VideoInfo(sourceUrl = "https://weixin.qq.com/sph/TEST_UNK", title = "unk", videoUrl = sharedUrl),
            client = client,
            explicitCandidates = listOf(
                TencentStreamSpecs.RawCandidate(id = "high_no_key", url = sharedUrl, priority = 95, decodeKey = ""),
                TencentStreamSpecs.RawCandidate(id = "low_with_key", url = sharedUrl, priority = 50, decodeKey = decodeKey),
            ),
            masks = masks,
        )

        assertTrue(enriched.options.isNotEmpty())
        assertTrue(enriched.prefixId.isNotBlank())
        assertTrue(enriched.effectiveVideoOptions.last().sizeBytes <= 0L)
        // Because smallestVideo.sizeBytes <= 0L, xA2 must NOT be accepted as direct audio!
        val audioOpt = enriched.audioOption!!
        assertTrue(audioOpt.requiresAudioExtract)
        assertEquals("extract_audio", audioOpt.id)
    }

    @Test
    fun malformedHugeVarintLengthIsRejectedSafely() {
        // Field 2 wireType=2 with varint length = 0x100000000 (4 GiB, wraps to 0 if cast to Int before bounds check!)
        val hugeLen = byteArrayOf(0x12, 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x10)
        val enc = Base64.getUrlEncoder().withoutPadding().encodeToString(hugeLen)
        val url = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=k&token=t&basedata=$enc"
        assertNull(TencentStreamSpecs.patchBasedata(url, 2L, false, true))
        assertTrue(TencentStreamSpecs.decodeBasedataSpecs(url).isEmpty())
    }

    @Test
    fun localResolverUsesFinderGetObjectUrlEnforcesCookieAllowlistAndValidatesCacheMasks() = runBlocking {
        val masks = PrefixMaskStore(File(tempFolder.root, "resolver-masks"))
        val cacheFile = File(tempFolder.root, "cache.json")
        val decodeKey = "1234567890123456"
        val keystream = Isaac64Cipher.generateKeystream(decodeKey)
        val plainHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x1c,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
        ) + ByteArray(52)
        val encryptedHeader = ByteArray(64) { i -> (plainHeader[i].toInt() xor keystream[i].toInt()).toByte() }

        val bd = Base64.getUrlEncoder().withoutPadding().encodeToString(
            buildTestBasedata(field1 = 3L, field2 = "xWT113", specs = listOf("xWT113"), sig = ByteArray(8), expiry = 1798166294L),
        )
        val finderUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=finder1&token=t1&X-snsvideoflag=xWT113&basedata=$bd"

        val cookieUrls = ArrayList<String>()
        val noCookieUrls = ArrayList<String>()
        var feedCalls = 0
        var parseCalls = 0

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val urlStr = req.url.toString()
            if (req.header("Cookie") != null) cookieUrls.add(urlStr) else noCookieUrls.add(urlStr)

            fun jsonResp(code: Int, body: String) = Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()

            when {
                urlStr == LocalTencentResolver.FEED -> {
                    feedCalls++
                    if (feedCalls == 1) {
                        // Anonymous preview: no videoUrl
                        jsonResp(201, """{"errCode":0,"data":{"authorInfo":{"nickname":"Author"},"feedInfo":{"description":"Title"}}}""")
                    } else {
                        // Simulate get_feed_info returning no videoUrl so findergetobjecturl fallback is exercised too
                        jsonResp(201, """{"errCode":0,"data":{"authorInfo":{"nickname":"Author"},"feedInfo":{"description":"Title"}}}""")
                    }
                }
                urlStr == LocalTencentResolver.PARSE -> {
                    parseCalls++
                    jsonResp(
                        200,
                        """{"code":0,"data":{"desc":"Title","author":"Author","playable_url":"https://channels.weixin.qq.com/finder-preview/pages/feed?token=gtok&eid=eid123"}}""",
                    )
                }
                urlStr == LocalTencentResolver.FINDER_GET_OBJECT_URL -> {
                    jsonResp(200, JSONObject().put("videoUrl", finderUrl).put("decodeKey", decodeKey).toString())
                }
                req.url.host == "finder.video.qq.com" -> {
                    val isOrig = req.url.queryParameter("X-snsvideoflag") == null &&
                        req.url.queryParameter("basedata") != bd
                    val total = if (isOrig) 550_000_000L else 27_000_000L
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(206).message("Partial")
                        .header("Content-Range", "bytes 0-63/$total")
                        .body(encryptedHeader.toResponseBody("video/mp4".toMediaType())).build()
                }
                else -> error("Unexpected URL: $urlStr")
            }
        }).build()

        val resolver = LocalTencentResolver(
            client = client,
            credentials = { TencentCredentials("hy_token=secret", "UA", 1L) },
            cache = ResolvedVideoCache(cacheFile),
            masks = masks,
        )

        val first = resolver.resolve("https://weixin.qq.com/sph/ARyjADOr6H")
        assertEquals(550_000_000L, first.options.first().sizeBytes)
        assertTrue(first.prefixId.isNotBlank())
        assertEquals(first.prefixId, first.options.first().prefixId)
        assertTrue(cookieUrls.all { it in LocalTencentResolver.ALLOWED_YUANBAO_COOKIE_URLS })
        assertTrue(noCookieUrls.none { it.contains("yuanbao.tencent.com") })
        assertTrue(noCookieUrls.any { it.contains("channels.weixin.qq.com") })
        assertTrue(noCookieUrls.any { it.contains("finder.video.qq.com") })
        assertEquals(1, parseCalls)

        // Second resolve hits v3 disk cache without hitting network
        val resolverReloaded = LocalTencentResolver(
            client = client,
            credentials = { TencentCredentials("hy_token=secret", "UA", 1L) },
            cache = ResolvedVideoCache(cacheFile),
            masks = masks,
        )
        val cached = resolverReloaded.resolve("https://weixin.qq.com/sph/ARyjADOr6H")
        assertEquals(first.prefixId, cached.options.first().prefixId)
        assertEquals(1, parseCalls)

        // Delete persisted mask file -> cache entry must be invalidated & re-resolved
        File(File(tempFolder.root, "resolver-masks"), "${first.prefixId}.bin").delete()
        val refreshed = resolverReloaded.resolve("https://weixin.qq.com/sph/ARyjADOr6H")
        assertEquals(2, parseCalls)
        assertTrue(masks.exists(refreshed.prefixId))
    }

    @Test
    fun resolvedVideoCachePersistsOptionPrefixId() {
        val cacheFile = File(tempFolder.root, "opts-cache.json")
        val cache = ResolvedVideoCache(cacheFile)
        cache.useScope("v3-test")
        val opt1 = VideoOption("orig", "原画", "H.265", "https://finder.video.qq.com/a.mp4", 500L, prefixId = "a".repeat(64))
        val opt2 = VideoOption("hd", "高清", "H.264", "https://finder.video.qq.com/b.mp4", 100L, prefixId = "")
        val audio = VideoOption("audio", "纯音频", "M4A", "https://finder.video.qq.com/a.m4a", 50L, kind = MediaKind.AUDIO, prefixId = "b".repeat(64))
        cache.put(
            VideoInfo(
                sourceUrl = "https://weixin.qq.com/sph/TEST123",
                title = "t",
                videoUrl = opt1.url,
                prefixId = opt1.prefixId,
                options = listOf(opt1, opt2),
                audioOption = audio,
            ),
        )

        val reloaded = ResolvedVideoCache(cacheFile).apply { useScope("v3-test") }.get("https://weixin.qq.com/sph/TEST123")!!
        assertEquals("a".repeat(64), reloaded.options[0].prefixId)
        assertEquals("", reloaded.options[1].prefixId)
        assertEquals("b".repeat(64), reloaded.audioOption!!.prefixId)
    }

    private fun padB64(raw: String): String {
        val rem = raw.length % 4
        return if (rem == 0) raw else raw + "=".repeat(4 - rem)
    }

    private fun buildTestBasedata(
        field1: Long,
        field2: String?,
        specs: List<String>,
        sig: ByteArray,
        expiry: Long,
        extraField10: Long? = null,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeVarint(v: Long) {
            var x = v
            while (true) {
                val b = (x and 0x7FL).toInt()
                x = x ushr 7
                if (x == 0L) { out.write(b); return }
                out.write(b or 0x80)
            }
        }
        fun writeBytes(fieldNum: Int, payload: ByteArray) {
            writeVarint(((fieldNum.toLong()) shl 3) or 2L)
            writeVarint(payload.size.toLong())
            out.write(payload)
        }
        writeVarint((1L shl 3) or 0L); writeVarint(field1)
        if (field2 != null) writeBytes(2, field2.toByteArray(Charsets.UTF_8))
        specs.forEach { sp ->
            val inner = ByteArrayOutputStream()
            val spBytes = sp.toByteArray(Charsets.UTF_8)
            inner.write((1 shl 3) or 2); inner.write(spBytes.size); inner.write(spBytes)
            inner.write((2 shl 3) or 0); inner.write(0)
            val wrap = ByteArrayOutputStream()
            val ib = inner.toByteArray()
            wrap.write((1 shl 3) or 2); wrap.write(ib.size); wrap.write(ib)
            writeBytes(4, wrap.toByteArray())
        }
        writeBytes(8, sig)
        writeVarint((9L shl 3) or 0L); writeVarint(expiry)
        if (extraField10 != null) {
            writeVarint((10L shl 3) or 0L); writeVarint(extraField10)
        }
        return out.toByteArray()
    }
}
