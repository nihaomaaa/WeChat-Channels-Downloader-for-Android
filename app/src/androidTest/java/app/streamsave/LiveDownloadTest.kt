package app.streamsave

import android.Manifest
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.streamsave.data.DownloadStatus
import app.streamsave.parser.ResolverProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

/** Opt-in real network test; no prerecorded response or hardcoded media address.
 * Invoked with instrumentation argument live=true. Keeps the downloaded videos for visual QA. */
class LiveDownloadTest {
    @get:Rule
    val permission: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }

    private data class SampleSpec(
        val url: String,
        val minBytes: Long,
        val timeoutMs: Long,
        val requireHdrHevc: Boolean,
        val savePreviewFrame: Boolean = false,
    )

    @Test
    fun resolveActualShareDownloadAndDecodeFromMediaStore(): Unit = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("live") == "true")
        val app = ApplicationProvider.getApplicationContext<StreamSaveApp>()
        val graph = app.graph
        val evidence = File(app.getExternalFilesDir(null), "verification").apply { mkdirs() }

        val samples = listOf(
            SampleSpec(
                url = "https://weixin.qq.com/sph/ARyjADOr6H",
                minBytes = 500_000_000L,
                timeoutMs = 900_000L,
                requireHdrHevc = true,
                savePreviewFrame = true,
            ),
            SampleSpec(
                url = "https://weixin.qq.com/sph/ABGuGHqZkl",
                minBytes = 80_000_000L,
                timeoutMs = 600_000L,
                requireHdrHevc = false,
            ),
            SampleSpec(
                url = "https://weixin.qq.com/sph/AzGrUgqzFv",
                minBytes = 35_000_000L,
                timeoutMs = 600_000L,
                requireHdrHevc = false,
            ),
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            delay(1000)
            graph.resolver.select(ResolverProvider.YUANBAO)

            val sampleResults = JSONArray()
            for (spec in samples) {
                val resolved = graph.resolver.resolve(spec.url)
                assertTrue("Expected downloadable video for ${spec.url}: ${resolved.notice}", resolved.downloadable)
                assertTrue("Expected non-blank title for ${spec.url}", resolved.title.isNotBlank())

                val videoOptions = resolved.effectiveVideoOptions
                assertTrue("Expected video options for ${spec.url}", videoOptions.isNotEmpty())
                val selectedOption = videoOptions.first()
                assertEquals("Expected 原画 as default option for ${spec.url}", "原画", selectedOption.label)
                assertTrue(
                    "Expected 原画 sizeBytes > ${spec.minBytes} for ${spec.url}, got ${selectedOption.sizeBytes}",
                    selectedOption.sizeBytes > spec.minBytes,
                )
                if (spec.requireHdrHevc) {
                    val audioOpt = resolved.effectiveAudioOption
                    assertNotNull("Expected audio option for ${spec.url}", audioOpt)
                    assertEquals("extract_audio", audioOpt!!.id)
                }

                val target = resolved.selectOption(selectedOption)
                val row = graph.scheduler.enqueue(target)
                withTimeout(spec.timeoutMs) {
                    while (graph.history.get(row.id)?.active == true) delay(400)
                }

                val saved = graph.history.get(row.id)!!
                assertEquals("${spec.url} download failed: ${saved.error}", DownloadStatus.COMPLETE, saved.status)
                assertTrue("Expected saved.bytes > ${spec.minBytes} for ${spec.url}, got ${saved.bytes}", saved.bytes > spec.minBytes)
                assertEquals("Expected saved.bytes == saved.total for ${spec.url}", saved.total, saved.bytes)
                assertTrue("Expected MediaStore entry to exist for ${spec.url}", graph.library.exists(saved.uri))

                val uri = Uri.parse(saved.uri)
                var isPending = -1
                var displayName = ""
                var relativePath = ""
                var mediaStoreSize = -1L
                app.contentResolver.query(
                    uri,
                    arrayOf(
                        MediaStore.MediaColumns.IS_PENDING,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        MediaStore.MediaColumns.SIZE,
                    ),
                    null,
                    null,
                    null,
                )!!.use { cursor ->
                    assertTrue("MediaStore row missing for $uri", cursor.moveToFirst())
                    isPending = cursor.getInt(0)
                    displayName = cursor.getString(1).orEmpty()
                    relativePath = cursor.getString(2).orEmpty()
                    mediaStoreSize = cursor.getLong(3)
                }
                assertEquals("Expected IS_PENDING == 0 for ${spec.url}", 0, isPending)

                val detailed = graph.library.inspectDetailed(uri)
                assertEquals("Expected 1080p short side for ${spec.url}, got ${detailed.width}x${detailed.height}", 1080, minOf(detailed.width, detailed.height))
                assertTrue("Expected audio track for ${spec.url}", detailed.hasAudio)
                assertTrue("Expected positive durationMs for ${spec.url}", detailed.durationMs > 0L)

                if (spec.requireHdrHevc) {
                    assertTrue(
                        "Expected HEVC or Dolby Vision MIME for ${spec.url}, got ${detailed.videoMime}",
                        detailed.videoMime in setOf("video/hevc", "video/dolby-vision"),
                    )
                    assertEquals("Expected BT.2020 colorStandard for ${spec.url}", MediaFormat.COLOR_STANDARD_BT2020, detailed.colorStandard)
                    assertTrue(
                        "Expected HLG or PQ colorTransfer for ${spec.url}, got ${detailed.colorTransfer}",
                        detailed.colorTransfer in setOf(MediaFormat.COLOR_TRANSFER_HLG, MediaFormat.COLOR_TRANSFER_ST2084),
                    )
                }

                var decodedStart = false
                var decodedMiddle = false
                var decodedEnd = false
                var videoSamplesVerified = false
                var audioDecoded = false
                var retrieverDuration = ""
                var frameDecoder = "MediaMetadataRetriever"
                val (fStart, fMid, fEnd) = MediaMetadataRetriever().use { decoder ->
                    decoder.setDataSource(app, uri)
                    retrieverDuration = decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION).orEmpty()
                    val durationMs = retrieverDuration.toLongOrNull()?.takeIf { it > 0L } ?: detailed.durationMs
                    val durationUs = durationMs * 1000L
                    val startUs = minOf(1_000_000L, durationUs / 10L)
                    val middleUs = durationUs / 2L
                    val endUs = (durationUs * 9L) / 10L

                    val rStart = decoder.getFrameAtTime(startUs)
                    val rMid = decoder.getFrameAtTime(middleUs)
                    val rEnd = decoder.getFrameAtTime(endUs)
                    if (rStart != null && rMid != null && rEnd != null) {
                        Triple(rStart, rMid, rEnd)
                    } else {
                        rStart?.recycle()
                        rMid?.recycle()
                        rEnd?.recycle()
                        if (detailed.videoMime == "video/dolby-vision") {
                            frameDecoder = "MediaCodec(video/hevc)"
                            decodeHevcFramesViaMediaCodec(app, uri, listOf(startUs, middleUs, endUs))
                        } else {
                            Triple(null, null, null)
                        }
                    }
                }

                if (fStart != null && fMid != null && fEnd != null) {
                    assertTrue(fStart.width > 0 && fStart.height > 0)
                    assertTrue(fMid.width > 0 && fMid.height > 0)
                    assertTrue(fEnd.width > 0 && fEnd.height > 0)
                    decodedStart = true
                    decodedMiddle = true
                    decodedEnd = true
                    val previewFile = File(evidence, "actual-video-frame.jpg")
                    if (spec.savePreviewFrame || !previewFile.exists()) {
                        previewFile.outputStream().use {
                            fStart.compress(Bitmap.CompressFormat.JPEG, 90, it)
                        }
                    }
                    fStart.recycle()
                    fMid.recycle()
                    fEnd.recycle()
                } else {
                    fStart?.recycle()
                    fMid?.recycle()
                    fEnd?.recycle()
                    // Only allow fallback to container+audio verification when the device lacks
                    // a Dolby Vision / 10-bit HEVC Main10 decoder (such as AOSP emulators).
                    val hasMain10OrDv = hasDolbyOrHevcMain10Decoder()
                    assertFalse(
                        "Expected decodable frames for ${spec.url} (hasMain10OrDv=$hasMain10OrDv, mime=${detailed.videoMime})",
                        detailed.videoMime != "video/dolby-vision" || hasMain10OrDv,
                    )
                    frameDecoder = "MediaExtractor+AudioMediaCodec(no-Main10-DV-decoder-on-device)"
                    val durationMs = retrieverDuration.toLongOrNull()?.takeIf { it > 0L } ?: detailed.durationMs
                    val durationUs = durationMs * 1000L
                    val targets = listOf(0L, durationUs / 2L, (durationUs * 9L) / 10L)
                    videoSamplesVerified = verifyVideoSamplesAtTargets(app, uri, targets)
                    audioDecoded = verifyAudioDecodesAtTargets(app, uri, targets)
                    assertTrue("Expected readable video samples at start/middle/90% for ${spec.url}", videoSamplesVerified)
                    assertTrue("Expected decodable audio samples at start/middle/90% for ${spec.url}", audioDecoded)
                }

                val optionsArray = JSONArray()
                videoOptions.forEach { opt ->
                    optionsArray.put(
                        JSONObject()
                            .put("id", opt.id)
                            .put("label", opt.label)
                            .put("detail", opt.detail)
                            .put("sizeBytes", opt.sizeBytes),
                    )
                }

                sampleResults.put(
                    JSONObject()
                        .put("sourceUrl", spec.url)
                        .put("title", saved.video.title)
                        .put("author", saved.video.author)
                        .put("selectedQuality", selectedOption.label)
                        .put("expectedOptionBytes", selectedOption.sizeBytes)
                        .put("audioOptionId", resolved.effectiveAudioOption?.id.orEmpty())
                        .put("bytes", saved.bytes)
                        .put("total", saved.total)
                        .put("mediaStoreSize", mediaStoreSize)
                        .put("isPending", isPending)
                        .put("displayName", displayName)
                        .put("relativePath", relativePath)
                        .put("mediaUri", saved.uri)
                        .put("status", saved.status.name)
                        .put("durationMs", detailed.durationMs)
                        .put("retrieverDurationMs", retrieverDuration)
                        .put("width", detailed.width)
                        .put("height", detailed.height)
                        .put("videoMime", detailed.videoMime)
                        .put("colorStandard", detailed.colorStandard)
                        .put("colorTransfer", detailed.colorTransfer)
                        .put("colorRange", detailed.colorRange)
                        .put("hasAudio", detailed.hasAudio)
                        .put("audioMime", detailed.audioMime)
                        .put("decodedFrames", JSONObject()
                            .put("decoder", frameDecoder)
                            .put("start", decodedStart)
                            .put("middle", decodedMiddle)
                            .put("ninetyPercent", decodedEnd)
                            .put("videoSamplesVerified", videoSamplesVerified)
                            .put("audioSamplesDecoded", audioDecoded))
                        .put("options", optionsArray),
                )
            }

            val primary = sampleResults.getJSONObject(0)
            val anyFrameDecoded = (0 until sampleResults.length()).any { idx ->
                sampleResults.getJSONObject(idx).getJSONObject("decodedFrames").getBoolean("start")
            }
            File(evidence, "live-download.json").writeText(
                JSONObject()
                    .put("checkedAt", System.currentTimeMillis())
                    .put("resolver", ResolverProvider.YUANBAO.name)
                    .put("androidSdk", Build.VERSION.SDK_INT)
                    .put("title", primary.getString("title"))
                    .put("author", primary.getString("author"))
                    .put("bytes", primary.getLong("bytes"))
                    .put("durationMs", primary.getLong("durationMs").toString())
                    .put("status", primary.getString("status"))
                    .put("mediaUri", primary.getString("mediaUri"))
                    .put("decodedFrame", anyFrameDecoded)
                    .put("sampleCount", sampleResults.length())
                    .put("samples", sampleResults)
                    .toString(2),
            )
        } finally {
            scenario.close()
        }
    }

    private fun decodeHevcFramesViaMediaCodec(
        app: StreamSaveApp,
        uri: Uri,
        targetsUs: List<Long>,
    ): Triple<Bitmap?, Bitmap?, Bitmap?> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(app, uri, null)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    trackIndex = i
                    trackFormat = f
                    break
                }
            }
            val srcFormat = trackFormat ?: return Triple(null, null, null)
            val width = srcFormat.getInteger(MediaFormat.KEY_WIDTH)
            val height = srcFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val hevcFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, width, height)
            for (csdKey in listOf("csd-0", "csd-1", "csd-2")) {
                if (srcFormat.containsKey(csdKey)) {
                    hevcFormat.setByteBuffer(csdKey, srcFormat.getByteBuffer(csdKey)!!.duplicate())
                }
            }
            if (srcFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                hevcFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, srcFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
            }

            extractor.selectTrack(trackIndex)
            // Try c2.goldfish.hevc.decoder with Surface (ImageReader) first, then ByteBuffer mode
            try {
                ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 2).use { reader ->
                    val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_HEVC)
                    try {
                        codec.configure(hevcFormat, reader.surface, null, 0)
                        codec.start()
                        val bitmaps = targetsUs.map { targetUs ->
                            codec.flush()
                            extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                            decodeSingleSurfaceFrame(extractor, codec, reader)
                        }
                        if (bitmaps.all { it != null }) {
                            return Triple(bitmaps[0], bitmaps[1], bitmaps[2])
                        }
                        bitmaps.forEach { it?.recycle() }
                    } finally {
                        try { codec.stop() } catch (_: Exception) {}
                        try { codec.release() } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("LiveDownloadTest", "Surface HEVC decode failed: ${e.message}")
            }
            return Triple(null, null, null)
        } finally {
            extractor.release()
        }
    }

    private fun decodeSingleSurfaceFrame(
        extractor: MediaExtractor,
        codec: MediaCodec,
        reader: ImageReader,
    ): Bitmap? {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        val deadline = System.nanoTime() + 3_000_000_000L
        while (System.nanoTime() < deadline) {
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 10_000)
            if (outIdx >= 0) {
                val render = info.size > 0
                codec.releaseOutputBuffer(outIdx, render)
                if (render) {
                    val img = reader.acquireLatestImage()
                    if (img != null) {
                        return yuvImageToBitmap(img).also { img.close() }
                    }
                }
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
        return null
    }

    private fun hasDolbyOrHevcMain10Decoder(): Boolean {
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        for (info in codecs) {
            if (info.isEncoder) continue
            for (type in info.supportedTypes) {
                if (type.equals("video/dolby-vision", ignoreCase = true)) return true
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                    val caps = info.getCapabilitiesForType(type)
                    if (caps.profileLevels.any {
                            it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                                it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                                it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                        }
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun verifyVideoSamplesAtTargets(app: StreamSaveApp, uri: Uri, targetsUs: List<Long>): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(app, uri, null)
            var trackIndex = -1
            for (i in 0 until extractor.trackCount) {
                if (extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    trackIndex = i
                    break
                }
            }
            if (trackIndex < 0) return false
            extractor.selectTrack(trackIndex)
            val buf = ByteBuffer.allocate(2 * 1024 * 1024)
            targetsUs.all { targetUs ->
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val size = extractor.readSampleData(buf, 0)
                buf.clear()
                size > 0 && extractor.sampleTime >= 0L
            }
        } finally {
            extractor.release()
        }
    }

    private fun verifyAudioDecodesAtTargets(app: StreamSaveApp, uri: Uri, targetsUs: List<Long>): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(app, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val audioFormat = format ?: return false
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return false
            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            targetsUs.all { targetUs ->
                codec.flush()
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var decoded = false
                var inputDone = false
                val deadline = System.nanoTime() + 5_000_000_000L
                while (!decoded && System.nanoTime() < deadline) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sz = extractor.readSampleData(inBuf, 0)
                            if (sz < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx >= 0) {
                        if (info.size > 0) decoded = true
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
                decoded
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }

    private fun yuvImageToBitmap(image: android.media.Image): Bitmap {
        val w = image.width
        val h = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf: ByteBuffer = yPlane.buffer
        val uBuf: ByteBuffer = uPlane.buffer
        val vBuf: ByteBuffer = vPlane.buffer
        val isP010 = Build.VERSION.SDK_INT >= 31 && image.format == ImageFormat.YCBCR_P010
        val pixels = IntArray(w * h)

        fun readSample8(buf: ByteBuffer, offset: Int): Int =
            if (isP010) {
                // P010 stores 10-bit sample in top bits of little-endian 16-bit word
                buf.get(offset + 1).toInt() and 0xFF
            } else {
                buf.get(offset).toInt() and 0xFF
            }

        for (row in 0 until h) {
            val yRowBase = row * yPlane.rowStride
            val uvRow = row / 2
            val uRowBase = uvRow * uPlane.rowStride
            val vRowBase = uvRow * vPlane.rowStride
            for (col in 0 until w) {
                val y = readSample8(yBuf, yRowBase + col * yPlane.pixelStride)
                val uvCol = col / 2
                val u = readSample8(uBuf, uRowBase + uvCol * uPlane.pixelStride) - 128
                val v = readSample8(vBuf, vRowBase + uvCol * vPlane.pixelStride) - 128

                val c = (y - 16).coerceAtLeast(0)
                val r = ((298 * c + 409 * v + 128) shr 8).coerceIn(0, 255)
                val g = ((298 * c - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
                val b = ((298 * c + 516 * u + 128) shr 8).coerceIn(0, 255)
                pixels[row * w + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
