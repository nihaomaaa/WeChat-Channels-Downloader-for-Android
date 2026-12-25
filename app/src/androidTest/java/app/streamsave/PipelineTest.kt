package app.streamsave

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.streamsave.data.*
import app.streamsave.download.*
import app.streamsave.parser.Isaac64Cipher
import app.streamsave.parser.VideoInfo
import app.streamsave.parser.VideoOption
import app.streamsave.parser.VideoResolver
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PipelineTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    @Test fun actualMp4DownloadsPublishesDecodesAndDeletes() = runBlocking {
        val server = MockWebServer(); server.start()
        val fixture = FixtureVideo.create(File(context.cacheDir, "generated-test.mp4"))
        val library = MediaLibrary(context)
        val history = HistoryStore(context)
        val expected = fixture.readBytes()
        val video = VideoInfo("instrumented-fixture", "测试专用 · 本机生成的视频", videoUrl = server.url("/actual.mp4").toString())
        val engine = DownloadEngine(context, history, object : VideoResolver { override suspend fun resolve(source: String) = video }, HttpTransfer(OkHttpClient()), library)
        val row = history.enqueue(video)
        try {
            server.enqueue(MockResponse().setHeader("Content-Type", "video/mp4").setHeader("ETag", "\"fixture-v1\"").setBody(Buffer().write(expected)))
            engine.run(row.id) {}
            val completed = history.get(row.id)!!
            assertEquals(completed.error, DownloadStatus.COMPLETE, completed.status)
            assertEquals(expected.size.toLong(), completed.bytes)
            assertTrue(library.exists(completed.uri))
            val uri = Uri.parse(completed.uri)
            assertArrayEquals(expected, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)!!.use {
                assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)); assertEquals("video/mp4", it.getString(1)); assertEquals("Download/", it.getString(2))
            }
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                assertNotNull(retriever.getFrameAtTime(200_000))
            }
            library.delete(completed.uri)
            assertFalse(library.exists(completed.uri))
        } finally {
            history.get(row.id)?.uri?.takeIf { it.isNotEmpty() }?.let(library::delete)
            history.delete(row.id); history.close(); fixture.delete(); server.shutdown()
        }
    }

    @Test fun htmlErrorCannotEnterGalleryAndDuplicateClickSharesTask(): Unit = runBlocking {
        val server = MockWebServer(); server.start()
        val history = HistoryStore(context)
        val library = MediaLibrary(context)
        val video = VideoInfo("bad-fixture", "非法响应测试", videoUrl = server.url("/error").toString())
        val first = history.enqueue(video)
        assertEquals(first.id, history.enqueue(video).id)
        try {
            server.enqueue(MockResponse().setBody("<html>Expired token, please sign in</html>"))
            val engine = DownloadEngine(context, history, object : VideoResolver { override suspend fun resolve(source: String) = video }, HttpTransfer(OkHttpClient()), library)
            engine.run(first.id) {}
            val failed = history.get(first.id)!!
            assertEquals(DownloadStatus.FAILED, failed.status)
            assertEquals("", failed.uri)
            assertTrue(failed.error.contains("MP4"))
            engine.partial(first.id).delete()
        } finally { history.delete(first.id); history.close(); server.shutdown() }
    }

    @Test fun upgradeDiscardsLegacyCredentialsAndKeepsTheme() {
        val raw = context.getSharedPreferences("preferences", 0)
        raw.edit().putString("cookie", "obsolete_encrypted_test_value").putInt("theme", 2).commit()
        val preferences = Preferences(context)
        assertFalse(raw.contains("cookie"))
        assertEquals(2, preferences.state.value.theme)
        assertEquals(DownloadDirectory.DEFAULT_LABEL, preferences.state.value.downloadDirLabel)
        preferences.downloadDirectory("content://com.android.externalstorage.documents/tree/primary%3AMovies%2FMyVideos", "Movies/MyVideos")
        assertTrue(preferences.state.value.hasCustomDownloadDir)
        assertEquals("Movies/MyVideos", preferences.state.value.downloadDirLabel)
        assertEquals("MyVideos", preferences.state.value.downloadShortLabel)
        preferences.resetDownloadDirectory()
        assertFalse(preferences.state.value.hasCustomDownloadDir)
        assertEquals(DownloadDirectory.DEFAULT_LABEL, preferences.state.value.downloadDirLabel)
        preferences.theme(0)
    }
    @Test fun privateServiceTokenIsEncryptedAndEndpointIsStrict() {
        val settings = app.streamsave.data.PrivateServiceSettings(context)
        val raw = context.getSharedPreferences("private_service", 0)
        val token = "test-only-access-token-1234567890abcdef"
        try {
            settings.save("https://resolver.example/", token)
            assertFalse(raw.all.toString().contains(token))
            assertEquals(token, settings.connection()!!.token)
            assertEquals("https://resolver.example", settings.connection()!!.endpoint)
            assertThrows(IllegalArgumentException::class.java) { settings.save("http://resolver.example", token) }
            assertThrows(IllegalArgumentException::class.java) { settings.save("https://different.example", "") }
        } finally { settings.clear() }
        assertNull(settings.connection())
    }

    @Test fun isaac64EncryptedMp4ResumesMidPrefixAndBeyondAndInspectsDetailed() = runBlocking {
        val server = MockWebServer()
        val fixture = FixtureVideo.create(File(context.cacheDir, "isaac64-resume-test.mp4"))
        // Pad with a valid ISO-BMFF free box so total length exceeds 131,072 bytes.
        DataOutputStream(FileOutputStream(fixture, true)).use { out ->
            val payloadSize = 192 * 1024
            out.writeInt(payloadSize + 8)
            out.writeBytes("free")
            out.write(ByteArray(payloadSize) { ((it * 31 + 7) % 251).toByte() })
        }
        val plainBytes = fixture.readBytes()
        assertTrue(plainBytes.size > Isaac64Cipher.DEFAULT_MASK_BYTES + 32_768)

        val keystream = Isaac64Cipher.generateKeystream("9876543210987654321")
        assertEquals(Isaac64Cipher.DEFAULT_MASK_BYTES, keystream.size)
        val maskStore = PrefixMaskStore(File(context.filesDir, "media-prefixes"))
        val prefixId = maskStore.putBytes(keystream)
        val maskFile = File(context.filesDir, "media-prefixes/$prefixId.bin")

        val encryptedBytes = plainBytes.copyOf()
        for (i in 0 until Isaac64Cipher.DEFAULT_MASK_BYTES) {
            encryptedBytes[i] = (encryptedBytes[i].toInt() xor keystream[i].toInt()).toByte()
        }

        val midPrefixOffset = 71_000
        val postPrefixOffset = 150_000
        val requestedRanges = ArrayList<String?>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.getHeader("Range")
                requestedRanges.add(range)
                return when (range) {
                    null -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "video/mp4")
                        .setHeader("ETag", "\"isaac64-v1\"")
                        .setBody(Buffer().write(encryptedBytes, 0, midPrefixOffset))
                        .setHeader("Content-Length", encryptedBytes.size.toLong())
                        .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
                    "bytes=$midPrefixOffset-" -> {
                        assertEquals("\"isaac64-v1\"", request.getHeader("If-Range"))
                        val sliceLen = postPrefixOffset - midPrefixOffset
                        MockResponse()
                            .setResponseCode(206)
                            .setHeader("Content-Type", "video/mp4")
                            .setHeader("ETag", "\"isaac64-v1\"")
                            .setHeader("Content-Range", "bytes $midPrefixOffset-${encryptedBytes.size - 1}/${encryptedBytes.size}")
                            .setBody(Buffer().write(encryptedBytes, midPrefixOffset, sliceLen))
                            .setHeader("Content-Length", (encryptedBytes.size - midPrefixOffset).toLong())
                            .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
                    }
                    "bytes=$postPrefixOffset-" -> {
                        assertEquals("\"isaac64-v1\"", request.getHeader("If-Range"))
                        val sliceLen = encryptedBytes.size - postPrefixOffset
                        MockResponse()
                            .setResponseCode(206)
                            .setHeader("Content-Type", "video/mp4")
                            .setHeader("ETag", "\"isaac64-v1\"")
                            .setHeader("Content-Range", "bytes $postPrefixOffset-${encryptedBytes.size - 1}/${encryptedBytes.size}")
                            .setHeader("Content-Length", sliceLen.toLong())
                            .setBody(Buffer().write(encryptedBytes, postPrefixOffset, sliceLen))
                    }
                    else -> MockResponse().setResponseCode(416)
                }
            }
        }
        server.start()

        val library = MediaLibrary(context)
        val history = HistoryStore(context)
        val video = VideoInfo(
            sourceUrl = "https://weixin.qq.com/sph/ISAAC64TEST",
            title = "ISAAC64 断点续传测试",
            videoUrl = server.url("/encrypted.mp4").toString(),
            prefixId = prefixId,
            qualityLabel = "原画",
        )
        val engine = DownloadEngine(
            context,
            history,
            object : VideoResolver { override suspend fun resolve(source: String) = video },
            HttpTransfer(OkHttpClient()),
            library,
        )
        val row = history.enqueue(video)
        try {
            // Attempt 1: stops inside the 131,072-byte prefix at 71,000 bytes
            engine.run(row.id) {}
            val afterFirst = history.get(row.id)!!
            assertEquals(DownloadStatus.FAILED, afterFirst.status)
            assertEquals(midPrefixOffset.toLong(), engine.partial(row.id).length())
            assertEquals("\"isaac64-v1\"", afterFirst.etag)

            // Attempt 2: resumes inside prefix at 71,000 -> crosses 131,072 -> stops at 150,000
            engine.run(row.id) {}
            val afterSecond = history.get(row.id)!!
            assertEquals(DownloadStatus.FAILED, afterSecond.status)
            assertEquals(postPrefixOffset.toLong(), engine.partial(row.id).length())

            // Attempt 3: resumes past prefix at 150,000 -> completes & publishes to MediaStore
            engine.run(row.id) {}
            val completed = history.get(row.id)!!
            assertEquals(completed.error, DownloadStatus.COMPLETE, completed.status)
            assertEquals(plainBytes.size.toLong(), completed.bytes)
            assertEquals(listOf(null, "bytes=$midPrefixOffset-", "bytes=$postPrefixOffset-"), requestedRanges)
            assertTrue(library.exists(completed.uri))

            val uri = Uri.parse(completed.uri)
            assertArrayEquals(plainBytes, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })

            val fileDetailed = library.inspectDetailed(fixture)
            val uriDetailed = library.inspectDetailed(uri)
            assertEquals(fileDetailed, uriDetailed)
            assertEquals(320, uriDetailed.width)
            assertEquals(240, uriDetailed.height)
            assertEquals("video/avc", uriDetailed.videoMime)
            assertTrue(uriDetailed.durationMs > 0)
            assertFalse(uriDetailed.hasAudio)
            assertEquals("", uriDetailed.audioMime)

            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                assertNotNull(retriever.getFrameAtTime(200_000))
            }
        } finally {
            history.get(row.id)?.uri?.takeIf { it.isNotEmpty() }?.let(library::delete)
            engine.partial(row.id).delete()
            history.delete(row.id)
            history.close()
            fixture.delete()
            maskFile.delete()
            server.shutdown()
        }
    }

    @Test fun expiredUrlReResolutionUpdatesPrefixIdWithoutLeaking() = runBlocking {
        val server = MockWebServer()
        val fixture = FixtureVideo.create(File(context.cacheDir, "expired-reresolve-test.mp4"))
        val expected = fixture.readBytes()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "video/mp4")
                .setHeader("ETag", "\"hd-plain-v1\"")
                .setBody(Buffer().write(expected)),
        )
        server.start()

        val maskStore = PrefixMaskStore(File(context.filesDir, "media-prefixes"))
        val oldMaskId = maskStore.putBytes(Isaac64Cipher.generateKeystream("111111"))
        val freshEncryptedMaskId = maskStore.putBytes(Isaac64Cipher.generateKeystream("222222"))
        val oldMaskFile = File(context.filesDir, "media-prefixes/$oldMaskId.bin")
        val freshMaskFile = File(context.filesDir, "media-prefixes/$freshEncryptedMaskId.bin")

        val library = MediaLibrary(context)
        val history = HistoryStore(context)
        val staleVideo = VideoInfo(
            sourceUrl = "https://weixin.qq.com/sph/EXPIREDTEST",
            title = "过期重解析不泄漏掩码测试",
            videoUrl = server.url("/stale-encrypted.mp4").toString(),
            prefixId = oldMaskId,
            qualityLabel = "高清",
        )
        val row = history.enqueue(staleVideo)
        // Mark row as expired (> 15 minutes old) and write stale partial bytes
        history.update(row.id) { it.copy(created = System.currentTimeMillis() - 20 * 60_000L, etag = "\"stale\"") }
        val engine = DownloadEngine(
            context,
            history,
            object : VideoResolver {
                override suspend fun resolve(source: String): VideoInfo {
                    val optOrig = VideoOption(
                        id = "orig",
                        label = "原画",
                        url = server.url("/fresh-encrypted.mp4").toString(),
                        sizeBytes = 500_000_000L,
                        prefixId = freshEncryptedMaskId,
                    )
                    val optHd = VideoOption(
                        id = "hd",
                        label = "高清",
                        url = server.url("/plain-hd.mp4").toString(),
                        sizeBytes = expected.size.toLong(),
                        prefixId = "",
                    )
                    return VideoInfo(
                        sourceUrl = source,
                        title = "过期重解析不泄漏掩码测试",
                        videoUrl = optOrig.url,
                        prefixId = freshEncryptedMaskId,
                        options = listOf(optOrig, optHd),
                        qualityLabel = "原画",
                    )
                }
            },
            HttpTransfer(OkHttpClient()),
            library,
        )
        engine.partial(row.id).writeBytes(byteArrayOf(1, 2, 3, 4))
        try {
            engine.run(row.id) {}
            val completed = history.get(row.id)!!
            assertEquals(completed.error, DownloadStatus.COMPLETE, completed.status)
            assertEquals("", completed.video.prefixId)
            assertEquals("高清", completed.video.qualityLabel)
            assertEquals(expected.size.toLong(), completed.bytes)
            assertArrayEquals(expected, context.contentResolver.openInputStream(Uri.parse(completed.uri))!!.use { it.readBytes() })
        } finally {
            history.get(row.id)?.uri?.takeIf { it.isNotEmpty() }?.let(library::delete)
            engine.partial(row.id).delete()
            history.delete(row.id)
            history.close()
            fixture.delete()
            oldMaskFile.delete()
            freshMaskFile.delete()
            server.shutdown()
        }
    }
}

