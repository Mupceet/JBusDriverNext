package me.jbusdriver.modern.data.repository

import me.jbusdriver.modern.core.GSON
import me.jbusdriver.modern.core.fromJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateRepositoryTest {

    // region compareVersionNames

    @Test
    fun compareVersionNames_remoteDateNewer() {
        assertEquals(1, compareVersionNames("v1.20261011", "1.20260811"))
    }

    @Test
    fun compareVersionNames_sameVersionRegardlessOfVPrefix() {
        assertEquals(0, compareVersionNames("v1.20261011", "1.20261011"))
        assertEquals(0, compareVersionNames("1.20261011", "V1.20261011"))
    }

    @Test
    fun compareVersionNames_remoteOlder() {
        assertEquals(-1, compareVersionNames("1.20260731", "v1.20260811"))
    }

    @Test
    fun compareVersionNames_longerVersionWinsWhenEqualSoFar() {
        assertEquals(1, compareVersionNames("1.20261011.1", "1.20261011"))
        assertEquals(-1, compareVersionNames("1.20261011", "1.20261011.1"))
    }

    @Test
    fun compareVersionNames_unparseableTreatedAsNoUpdate() {
        assertEquals(0, compareVersionNames("beta", "1.20261011"))
        assertEquals(0, compareVersionNames("1.x", "1.20261011"))
    }

    // endregion

    // region 小时位命名（1.yyyyMMddHH，HH 补零）与日期位命名（1.yyyyMMdd）的过渡兼容
    //
    // 版本名后续将从「1.日期」切换为「1.日期+小时」（同日可多次发布）。
    // 已装旧版（日期命名 + 旧比较代码）的应用升级到小时命名版本时走的是线上旧代码，
    // 这里锁定分段数值比较对两种命名的过渡行为，切换命名后必须保持全部通过。

    @Test
    fun compareVersionNames_hourlyRemoteNewerThanDateOnlyCurrent() {
        // 次日小时命名 > 今日日期命名
        assertEquals(1, compareVersionNames("v1.2026110910", "1.20261108"))
        // 切换日：同日先发纯日期版、再发小时命名版
        assertEquals(1, compareVersionNames("v1.2026110918", "1.20261109"))
        // 零点发布（HH 补零为 00）仍大于前一日的日期命名
        assertEquals(1, compareVersionNames("v1.2026110900", "1.20261108"))
    }

    @Test
    fun compareVersionNames_sameDayLaterHourNewer() {
        assertEquals(1, compareVersionNames("v1.2026110916", "1.2026110910"))
        assertEquals(-1, compareVersionNames("v1.2026110910", "v1.2026110916"))
        assertEquals(0, compareVersionNames("v1.2026110916", "1.2026110916"))
    }

    @Test
    fun compareVersionNames_dateOnlyRemoteNotNewerThanHourlyCurrentSameDay() {
        // 已装小时命名版本后，同日的纯日期命名（更早的构建）不算更新
        assertEquals(-1, compareVersionNames("v1.20261109", "1.2026110909"))
    }

    // endregion

    // region releaseNotesMarkdown

    @Test
    fun releaseNotesMarkdown_nullOrBlankIsEmpty() {
        assertEquals("", releaseNotesMarkdown(null))
        assertEquals("", releaseNotesMarkdown("   "))
    }

    @Test
    fun releaseNotesMarkdown_placeholderBodyIsEmpty() {
        assertEquals("", releaseNotesMarkdown("Release v1.20260811"))
        assertEquals("", releaseNotesMarkdown("release v1.20260811\n"))
    }

    @Test
    fun releaseNotesMarkdown_stripsOnlyHeaderLineAndKeepsMarkdown() {
        val body = """
            Release v1.20261011

            ## 本次更新

            * **新功能**：支持 [更新链接](https://example.com)
            * 设置页新增检查更新入口

            - 修复列表刷新问题
            ----
        """.trimIndent()

        val expected = """
            ## 本次更新

            * **新功能**：支持 [更新链接](https://example.com)
            * 设置页新增检查更新入口

            - 修复列表刷新问题
            ----
        """.trimIndent()

        assertEquals(expected, releaseNotesMarkdown(body))
    }

    @Test
    fun releaseNotesMarkdown_squeezesConsecutiveBlankLines() {
        assertEquals(
            "# 更新日志\n\n老司机？快开车！",
            releaseNotesMarkdown("Release v1.20261011\n\n\n# 更新日志\n\n\n\n老司机？快开车！\n\n\n")
        )
    }

    // endregion

    // region selectReleaseApkAsset

    private fun asset(
        name: String,
        state: String = "uploaded",
        contentType: String = "application/vnd.android.package-archive",
        size: Long = 100L,
    ) = GithubAssetDto(
        id = 1L,
        name = name,
        state = state,
        contentType = contentType,
        size = size,
        browserDownloadUrl = "https://example.test/$name"
    )

    @Test
    fun selectReleaseApkAsset_matchesReleaseApkNamingRule() {
        val assets = listOf(
            asset(name = "jbus_debug_v1.20261011.apk"),
            asset(name = "jbus_release_v1.20261011.apk", size = 200L),
            asset(name = "jbus_release_v1.20261011.sig", contentType = "application/octet-stream"),
            asset(name = "jbus_release_v1.20261011.pending.apk", state = "start"),
        )

        val selected = selectReleaseApkAsset(assets)

        assertEquals("jbus_release_v1.20261011.apk", selected?.name)
        assertEquals(200L, selected?.size)
    }

    @Test
    fun selectReleaseApkAsset_nullWhenNoValidAsset() {
        assertNull(selectReleaseApkAsset(emptyList()))
        assertNull(selectReleaseApkAsset(null))
        assertNull(
            selectReleaseApkAsset(
                listOf(
                    asset(
                        name = "jbus_release_v1.20261011.apk",
                        contentType = "application/zip"
                    )
                )
            )
        )
    }

    // endregion

    // region release payload parsing

    @Test
    fun parseGitHubReleasePayload() {
        val payload = """
            {
              "tag_name": "v1.20260811",
              "name": "v1.20260811",
              "body": "Release v1.20260811",
              "assets": [
                {
                  "id": 12345,
                  "name": "jbus_release_v1.20260811.apk",
                  "state": "uploaded",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 5656883,
                  "browser_download_url": "https://github.com/Mupceet/JBusDriverNext/releases/download/v1.20260811/jbus_release_v1.20260811.apk"
                }
              ]
            }
        """.trimIndent()

        val release = GSON.fromJson<GithubReleaseDto>(payload)

        assertEquals("v1.20260811", release?.tagName)
        assertEquals(1, release?.assets?.size)
        val asset = release?.assets?.first()
        assertEquals("jbus_release_v1.20260811.apk", asset?.name)
        assertEquals("application/vnd.android.package-archive", asset?.contentType)
        assertEquals(5656883L, asset?.size)
        assertTrue(asset?.browserDownloadUrl.orEmpty().endsWith(".apk"))
    }

    // endregion
}
