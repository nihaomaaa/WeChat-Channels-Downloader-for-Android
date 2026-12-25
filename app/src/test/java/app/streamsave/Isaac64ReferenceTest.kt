package app.streamsave

import app.streamsave.parser.Isaac64Cipher
import app.streamsave.parser.LocalTencentResolver
import app.streamsave.parser.ResolvedVideoCache
import app.streamsave.parser.TencentCredentials
import app.streamsave.parser.TencentStreamSpecs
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
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64

class Isaac64ReferenceTest {

    /**
     * Reference vectors independently computed from `ltaoo/wx_channels_download`
     * (`pkg/scraper/wxchannels/decrypt.go` / `Hanson/WechatSphDecrypt`, golden ratio `0x9e3779b97f4a7c13`).
     */
    @Test
    fun isaac64MatchesWxChannelsReferenceVectorsBitForBit() {
        data class Vector(
            val decodeKey: String,
            val head16Hex: String,
            val refill2048Hex: String,
            val tail16Hex: String,
            val sha256Hex: String,
        )

        val vectors = listOf(
            Vector(
                decodeKey = "0",
                head16Hex = "9d39247e33776d412af7398005aaa5c7",
                refill2048Hex = "7f9b6af1ebf78baf58627e1a149bba21",
                tail16Hex = "722fcb1f26624c46d083427dd77ad6ef",
                sha256Hex = "e1662af3b7e59867c919ad19055fc8cecea2b154d37e1459b2f96d1da14cef1f",
            ),
            Vector(
                decodeKey = "1",
                head16Hex = "e19ed5d2ca98af2da7a18d07cab39b52",
                refill2048Hex = "4f248babbf324897419fb0ecfdd719e5",
                tail16Hex = "d358cd921e05028fcc20fdccf5cfab1c",
                sha256Hex = "39d98f5b25cc52f0996f7ef9e1022156cb029901be6a11ebbdd7469c6ffd5839",
            ),
            Vector(
                decodeKey = "18446744073709551615",
                head16Hex = "7c38fd3a2e7cd8ad64081892c82430f3",
                refill2048Hex = "5e47a600222f7310d8c88a61a443b22e",
                tail16Hex = "5b023a26f215003bee6bff4658586290",
                sha256Hex = "5afbffd76305e81467f97c6370fa07916e9b197611bf5c357a854eb92a6354a1",
            ),
            Vector(
                decodeKey = "9876543210987654321",
                head16Hex = "12b047ac5ec63eed67843bbc5aa41014",
                refill2048Hex = "89ba17589e15955d5b1ef9e16378c9b8",
                tail16Hex = "7362df0e17ec1240a939dd6c469dd569",
                sha256Hex = "cf6f4ab7c46f2ac81d74020e8abae0bb19344345f680dee9422805c6f1832f00",
            ),
        )

        for (v in vectors) {
            val ks = Isaac64Cipher.generateKeystream(v.decodeKey, Isaac64Cipher.DEFAULT_MASK_BYTES)
            assertEquals("key=${v.decodeKey} length", Isaac64Cipher.DEFAULT_MASK_BYTES, ks.size)
            assertEquals("key=${v.decodeKey} head16", v.head16Hex, ks.copyOfRange(0, 16).toHex())
            assertEquals("key=${v.decodeKey} refill@2048", v.refill2048Hex, ks.copyOfRange(2048, 2064).toHex())
            assertEquals(
                "key=${v.decodeKey} tail16",
                v.tail16Hex,
                ks.copyOfRange(ks.size - 16, ks.size).toHex(),
            )
            assertEquals("key=${v.decodeKey} sha256", v.sha256Hex, sha256Hex(ks))
        }
    }

    @Test
    fun patchBasedataHandlesTrickyProtobufEdgesWithoutCorruptingField8() {
        // Signature payload intentionally embeds raw bytes 08 03 (field 1=3) and 12 06 xWT113 (field 2)
        val trickySig = byteArrayOf(0x08, 0x03, 0x12, 0x06) +
            "xWT113".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0x08, 0x03) +
            ByteArray(34) { it.toByte() }

        fun makeUrl(bdBytes: ByteArray): String {
            val enc = Base64.getUrlEncoder().withoutPadding().encodeToString(bdBytes)
            return "https://finder.video.qq.com/251/20302/stodownload?encfilekey=k&token=t&basedata=$enc&sign=s&X-snsvideoflag=xWT113"
        }

        fun decodePatched(url: String): ByteArray {
            val parsed = url.toHttpUrl()
            assertNull(parsed.queryParameter("X-snsvideoflag"))
            assertEquals("s", parsed.queryParameter("sign"))
            val raw = parsed.queryParameter("basedata")!!
            val rem = raw.length % 4
            val padded = if (rem == 0) raw else raw + "=".repeat(4 - rem)
            return Base64.getUrlDecoder().decode(padded)
        }

        // 1. Multi-byte varint field 1 (e.g. 300) -> rewritten cleanly to 2
        val multiVarintIn = pbVarint(1, 300L) + pbBytes(2, "xWT113".toByteArray()) + pbBytes(8, trickySig) + pbVarint(9, 1798166294L)
        val multiVarintExp = pbVarint(1, 2L) + pbBytes(2, "xWT113".toByteArray()) + pbBytes(8, trickySig) + pbVarint(9, 1798166294L)
        assertArrayEquals(multiVarintExp, decodePatched(TencentStreamSpecs.patchBasedata(makeUrl(multiVarintIn), 2L, false, true)!!))

        // 2. Field 1 absent -> prepended as field 1 = 2, rest untouched
        val missingF1In = pbBytes(2, "xWT113".toByteArray()) + pbBytes(8, trickySig)
        val missingF1Exp = pbVarint(1, 2L) + missingF1In
        assertArrayEquals(missingF1Exp, decodePatched(TencentStreamSpecs.patchBasedata(makeUrl(missingF1In), 2L, false, true)!!))

        // 3. Field 1 non-first, preceded by long (>127 byte) field 2 and fixed32/fixed64 fields
        val longF2 = ("xWT" + "A".repeat(200)).toByteArray(Charsets.US_ASCII)
        val f5Fixed32 = pbFixed32(5, byteArrayOf(0x08, 0x03, 0x08, 0x03))
        val f6Fixed64 = pbFixed64(6, byteArrayOf(0x08, 0x03, 0x12, 0x03, 0x61, 0x62, 0x63, 0x00))
        val nonFirstIn = pbBytes(2, longF2) + f5Fixed32 + f6Fixed64 + pbBytes(8, trickySig) + pbVarint(1, 999L)
        val nonFirstKeepExp = pbBytes(2, longF2) + f5Fixed32 + f6Fixed64 + pbBytes(8, trickySig) + pbVarint(1, 2L)
        val nonFirstClearExp = f5Fixed32 + f6Fixed64 + pbBytes(8, trickySig) + pbVarint(1, 2L)
        assertArrayEquals(nonFirstKeepExp, decodePatched(TencentStreamSpecs.patchBasedata(makeUrl(nonFirstIn), 2L, false, true)!!))
        assertArrayEquals(nonFirstClearExp, decodePatched(TencentStreamSpecs.patchBasedata(makeUrl(nonFirstIn), 2L, true, true)!!))

        // 4. Malformed protobuf returns null without crashing
        assertNull(TencentStreamSpecs.patchBasedata(makeUrl(byteArrayOf(0x08)), 2L, false, true))
        assertNull(TencentStreamSpecs.patchBasedata(makeUrl(byteArrayOf(0x0b)), 2L, false, true))
    }

    @Test
    fun localResolverSurvivesAsymmetricFeedAndFinderFailures() = runBlocking {
        val mp4Header = byteArrayOf(
            0x00, 0x00, 0x00, 0x1c,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
        ) + ByteArray(52)
        val videoUrl = "https://finder.video.qq.com/251/20302/stodownload?encfilekey=k1&token=t1"

        fun runCase(failFeedAfterPreview: Boolean, failFinder: Boolean) {
            var feedCalls = 0
            val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val u = req.url.toString()
                fun resp(code: Int, body: String) = Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(code).message("M")
                    .body(body.toResponseBody("application/json".toMediaType())).build()
                when {
                    u == LocalTencentResolver.FEED -> {
                        feedCalls++
                        if (feedCalls == 1) {
                            resp(200, """{"errCode":0,"data":{"authorInfo":{"nickname":"A"},"feedInfo":{"description":"T"}}}""")
                        } else if (failFeedAfterPreview) {
                            resp(500, """{"errCode":500}""")
                        } else {
                            resp(200, JSONObject().put("errCode", 0).put("data", JSONObject()
                                .put("authorInfo", JSONObject().put("nickname", "A"))
                                .put("feedInfo", JSONObject().put("description", "T").put("videoUrl", videoUrl))).toString())
                        }
                    }
                    u == LocalTencentResolver.PARSE -> resp(
                        200,
                        """{"code":0,"data":{"desc":"T","author":"A","playable_url":"https://channels.weixin.qq.com/finder-preview/pages/feed?token=gt&eid=eid1"}}""",
                    )
                    u == LocalTencentResolver.FINDER_GET_OBJECT_URL -> {
                        if (failFinder) resp(500, """{"error":500}""")
                        else resp(200, JSONObject().put("videoUrl", videoUrl).toString())
                    }
                    req.url.host == "finder.video.qq.com" -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(206).message("Partial")
                        .header("Content-Range", "bytes 0-63/12345678")
                        .body(mp4Header.toResponseBody("video/mp4".toMediaType())).build()
                    else -> error("Unexpected URL $u")
                }
            }).build()

            val resolver = LocalTencentResolver(
                client = client,
                credentials = { TencentCredentials("hy_token=ok", "UA", 1L) },
                cache = ResolvedVideoCache(),
            )
            val resolved = runBlocking { resolver.resolve("https://weixin.qq.com/sph/ARyjADOr6H") }
            assertEquals(12345678L, resolved.options.first().sizeBytes)
        }

        // Case A: findergetobjecturl fails (500) while get_feed_info succeeds
        runCase(failFeedAfterPreview = false, failFinder = true)
        // Case B: get_feed_info fails (500) while findergetobjecturl succeeds
        runCase(failFeedAfterPreview = true, failFinder = false)
    }

    private fun pbVarint(fieldNum: Int, value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeV(v: Long) {
            var x = v
            while (true) {
                val b = (x and 0x7FL).toInt()
                x = x ushr 7
                if (x == 0L) { out.write(b); return }
                out.write(b or 0x80)
            }
        }
        writeV((fieldNum.toLong() shl 3) or 0L)
        writeV(value)
        return out.toByteArray()
    }

    private fun pbBytes(fieldNum: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeV(v: Long) {
            var x = v
            while (true) {
                val b = (x and 0x7FL).toInt()
                x = x ushr 7
                if (x == 0L) { out.write(b); return }
                out.write(b or 0x80)
            }
        }
        writeV((fieldNum.toLong() shl 3) or 2L)
        writeV(payload.size.toLong())
        out.write(payload)
        return out.toByteArray()
    }

    private fun pbFixed32(fieldNum: Int, raw4: ByteArray): ByteArray {
        require(raw4.size == 4)
        return byteArrayOf(((fieldNum shl 3) or 5).toByte()) + raw4
    }

    private fun pbFixed64(fieldNum: Int, raw8: ByteArray): ByteArray {
        require(raw8.size == 8)
        return byteArrayOf(((fieldNum shl 3) or 1).toByte()) + raw8
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
}
