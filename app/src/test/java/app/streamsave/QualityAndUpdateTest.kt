package app.streamsave

import app.streamsave.parser.TencentStreamSpecs
import app.streamsave.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityAndUpdateTest {

    @Test
    fun decodesTencentBasedataProtobufSpecs() {
        val sampleUrl =
            "https://wxapp.tc.qq.com/251/20302/stodownload?encfilekey=abc&basedata=CAMSBnhXVDExMyJaCgoKBnhXVDExMxAACgoKBnhXVDExMhAACgoKBnhXVDExMRAACgoKBnhXVDE1OBAACgoKBnhXVDE1NxAACgoKBnhXVDE1NhAACgcKA3hBMBAACgcKA3hBMhAAOgQIAhACQjBa0NwpqppZ4K5v8xAcEpUKHjOsW3JirNg2Ug_V-XwS-HgbdNAHGZKE3iJqin4FE6xImaap2QZQMA&X-snsvideoflag=xWT111"
        val specs = TencentStreamSpecs.decodeBasedataSpecs(sampleUrl)
        assertTrue("Expected xWT111 in $specs", "xWT111" in specs)
        assertTrue("Expected xWT113 in $specs", "xWT113" in specs)
        assertTrue("Expected xWT156 in $specs", "xWT156" in specs)
        assertTrue("Expected xA0 in $specs", "xA0" in specs)
        assertTrue("Expected xA2 in $specs", "xA2" in specs)

        val original = TencentStreamSpecs.buildVariantUrl(sampleUrl, null)!!
        assertTrue(!original.contains("X-snsvideoflag="))
        val swapped = TencentStreamSpecs.buildVariantUrl(sampleUrl, "xWT156")!!
        assertTrue(swapped.contains("X-snsvideoflag=xWT156"))

        val patched = TencentStreamSpecs.patchBasedata(sampleUrl, targetField1 = 2L, clearField2 = false, stripFlag = true)!!
        assertTrue(!patched.contains("X-snsvideoflag="))
        val patchedSpecs = TencentStreamSpecs.decodeBasedataSpecs(patched)
        assertTrue("Expected xWT113 preserved in $patchedSpecs", "xWT113" in patchedSpecs)
        assertTrue("Expected xA2 preserved in $patchedSpecs", "xA2" in patchedSpecs)
    }

    @Test
    fun comparesReleaseVersionsCaseInsensitively() {
        assertTrue(UpdateChecker.compareVersions("V2.1", "v2.0") > 0)
        assertTrue(UpdateChecker.compareVersions("v2.1.1", "V2.1") > 0)
        assertEquals(0, UpdateChecker.compareVersions("v2.1", "V2.1"))
        assertEquals(0, UpdateChecker.compareVersions("2.1.0", "V2.1"))
        assertTrue(UpdateChecker.compareVersions("v2.0", "V2.1") < 0)
    }

    @Test
    fun wrapsGitHubDownloadWithChinaProxy() {
        val raw = "https://github.com/nihaomaaa/WeChat-Channels-Downloader-for-Android/releases/download/V2.1/app.apk"
        val proxied = UpdateChecker.wrapChinaProxy("https://gh-proxy.com/", raw)
        assertEquals("https://gh-proxy.com/$raw", proxied)
    }
}
